# GrocerGo PostgreSQL backend

The Android 1.1-server build uses `https://grocer.caohoangphuc.id.vn`.
PostgreSQL is self-hosted on `hosting`; only the HTTP API is exposed through a
dedicated Cloudflare tunnel. The database has no published host port.

## Authentication and demo scope

SMS is explicitly in **demo mode**: OTP `123456` is shown in the Android app.
This does not prove ownership of a phone number. Use test identities and test
orders until a real OTP provider is implemented. Wallet top-ups and the initial
500,000 VND credit are simulated; no money is charged.

Demo accounts: customer `0900000000`, administrator `0900000001`, seller
`0900000002`, drivers `0900000007` and `0900000008`. Additional sellers/drivers
can register and require administrator approval. Customer registration is immediate.
Sessions use random bearer tokens, store only token hashes on the server, expire
after seven days and are revoked at logout. Photos require an authenticated
owner or a participant who can view the related order.

## Persistence and concurrency

`domain_state` stores authoritative shared business documents in JSONB;
`account_state` isolates personal carts, delivery addresses and preferences.
`order_records` is a queryable per-order projection. `api_sessions`,
`command_receipts`, `media` and `audit_events` persist sessions, idempotency
receipts, image bytes and operation metadata.

The API compiles the **same Java domain classes** as Android using generated
headless adapters (`prepare.py`). The server accepts a whitelist of commands,
not arbitrary client state. Price calculations, role checks, wallet checks and
order transitions run on the server. Commands and their idempotency receipts
commit together under a PostgreSQL row lock. A repeated request UUID cannot
apply the same top-up or checkout twice. Batches either commit entirely or
roll back. Admin updates and cart-index edits detect stale client state.

Android writes run off the UI thread. The app keeps a read cache, coalesces text
edits, retains unconfirmed requests for retry and polls safe screens every four
seconds. Old pre-server local state is archived on-device rather than imported
as trusted server data. Image bytes are resized by Android and validated and
stored by the API. No image URLs are anonymously readable.

This implementation targets the small classroom/group workload. The global
transaction lock prioritizes correctness over throughput. Large deployments
should split domain documents into more granular transactional entities and add
pagination. Image storage is limited to 200 images / 256 MiB per account in this
demo. Server orphan retention is conservative; Android does not delete shared photos.

## Build and deploy

Requires Java 21, Maven, Python 3, Docker Compose, and the Android SDK for APK builds.
Generate a random `DB_PASSWORD` in `backend/.env`, mode 0600; never commit it.

```sh
python3 backend/build.py build --stage test
cd backend
API_JAR=./runtime/test.jar API_PORT=18088 PUBLIC_URL=http://127.0.0.1:18088 \
  docker compose -p grocergo-test -f compose.yml up -d
python3 tests/integration.py
python3 tests/persistence.py
```

After tests pass, atomically copy `runtime/test.jar` to `runtime/prod.jar`, then
recreate the production API container. Keep running artifacts separate from
Maven's mutable build outputs. The test and production projects use separate
PostgreSQL volumes; never restore test data over production.

```sh
cp runtime/test.jar runtime/.prod-next.jar
mv runtime/.prod-next.jar runtime/prod.jar
docker compose -p grocergo -f compose.yml up -d --force-recreate api
curl -f https://grocer.caohoangphuc.id.vn/health
```

The dedicated `grocergo-tunnel.service` uses `cloudflared.yml`. It does not alter
the server's existing Cloudflare tunnel. Compose services restart automatically.
`grocergo-backup.timer` runs daily at 02:30, and `backup.py backup` writes a
verified PostgreSQL custom-format dump, retaining the latest 14 local backups.
Backups contain user data; the directory is private and ignored by Git. These
local backups are not an off-site disaster-recovery copy.

To restore, stop API writes, create a separate PostgreSQL database and run
`pg_restore` into that database first; verify its contents before switching.
The persistence test exercises this procedure in a disposable database.

## Validation

`tests/integration.py` runs 11 real HTTP/PostgreSQL scenarios: invalid/missing
authentication, registration and logout, pending partners, roles and input
limits, idempotency, private data/photos, stale carts/admin configuration,
transaction rollback, cancellation, full fulfillment/refund/review, two-driver
claim races, insufficient funds and concurrent checkout.
`tests/persistence.py` checks API restart, PostgreSQL restart and backup restore
with data checksums. `tests/android_ui.py` is an adb helper for the dedicated
test emulator. Android's existing 20 unit tests run with `testDebugUnitTest`.

Health returns only service status. Application API requests use `/v1/auth`,
`/v1/state`, `/v1/commands`, `/v1/logout` and authenticated `/v1/media` endpoints.
