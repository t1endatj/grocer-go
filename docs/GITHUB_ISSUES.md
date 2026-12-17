# GitHub issue implementation and verification

Based on `develop` at `b97c74e2ae7ab26f94b38fac7fb6dee9bc910f46`.
The original PostgreSQL / Material 3 checkout remains separate. This branch is
`codex/resolve-github-issues`. No issue has been closed automatically.

## Scope and remaining external setup

The user explicitly chose self-hosted PostgreSQL and demo SMS. Firebase-specific
wording in older issues #1, #5 and #19 is implemented using PostgreSQL transactions,
server authentication and four-second polling. OTP is still a demo, not a live SMS
provider. The native Java Views UI retains the existing theme and dependencies.

**#43 remains partial:** wallet holds, charges, refunds, receipts and duplicate-request
protection are implemented and tested. Top-ups are explicitly virtual test funds.
No bank/QR provider, merchant account, signed webhook or real-money verification is
configured. A real payment integration must be completed before describing this as
a funded wallet. The app explains this on the wallet screen and confirmation dialog.

Brand, package size, stock quantities and product images can be entered by merchants.
The application does not invent brands, nutrition numbers or product packaging to
fill missing merchant data. Stock quantities are currently merchant-maintained;
checkout does not reserve or decrement a complete inventory ledger.

## Issue map

“Implemented” describes code on this branch. Publication and GitHub issue closure
are separate: they require a successful push and review of the remaining setup.

| Issue | Implementation | Verification / limit |
| --- | --- | --- |
| #69 | Product facts grouped into basic, storage and preparation sections | Product screen capture; empty fields omitted |
| #68 | One admin logout action with confirmation | Dashboard capture and assertions |
| #67 | Compact tracking header, collapsible chronological events, delivery card, conditional driver dial action, review and complaint actions | Captures; actual saved transition times; missing legacy times are labelled |
| #66 | Removed duplicate admin login control | Instrumentation assertion |
| #65 | Dashboard metrics, six tools, recent orders and list expansion | Capture and tool assertions |
| #64 | Scrollable order summary dialog | Order information uses stored order data |
| #63 | Product sections, contrast, compact actions and left-aligned long copy | Captures; unverified nutrition values hidden |
| #62 | Pending/paid payouts, details, confirmation and persisted payment receipts | Payout idempotency unit regression |
| #61 | Threshold bottom sheet, season switch, tabs, generated price/photo alerts, evidence and review notes | Price/season/unit comparability unit tests; image fingerprint and review API regression |
| #60 | Grouped rules, changed-only save, fee preview, confirmation and discard handling | UI input validation; invalid bounds and time ordering rejected by API |
| #59 | White product cards, dark prices and add controls | Captures |
| #58 | Reverse geocoding of selected pins, guarded address autofill | Android geocoder with server fallback; manual address remains available |
| #57 | Fresh vegetable banner asset | Transparent generated asset inspected and included |
| #56 | Onboarding image/copy/dots with bottom CTA | Three onboarding captures |
| #55 | Fish sold by kg, whole fish size and optional large-fish portions; preparation choices | Unit and API tests; measured final weight still settles the estimate |
| #54 | Rounded primary/secondary controls and consistent touch targets | Captures and Android lint |
| #53 | Today/tomorrow price and availability, previous price and update time | Date boundary and daily-offer isolation tests |
| #52 | White photo/card surfaces | Captures; existing JPEG backgrounds remain part of source images |
| #51 | Shop background and floating selected navigation pill | Captures |
| #50 | Coverage uses active area coordinates, correct fresh/dry radius and eligible shops | Three delivery coverage regressions |
| #49 | Grouped area form, time pickers, status switch, full-screen pin map, radii, search, zoom and current-location control | Form bounds enforced on server; manual pinning works without location permission; GPS accuracy depends on device |
| #47 | Editable customer name, email, birthday, gender and avatar; unchanged/invalid save disabled | UI save/validation and API persistence/isolation tests |
| #46 | Dedicated profile screen and fixed save area | Full-screen capture |
| #45 | Brand/package metadata and order snapshots; merchant image upload | Unit snapshot and API ownership/publication tests; merchant must supply authentic content |
| #44 | Consistent photo category tiles, selection filters and horizontal container | Category captures; additional categories use fixed widths when count exceeds four |
| #43 | Wallet ledger, hold/release/charge/refund and virtual top-up receipts | **Partial: external bank/QR integration absent** |
| #42 | Full seller profile, logo and cover, verification badge and actual review count | Profile round-trip, upload ownership and public image tests |
| #41 | Per-driver online state, daily earnings, route estimate, trip actions, pull refresh, loading/network feedback, profile logout | UI toggle checks and API isolation; estimate is not live navigation traffic |
| #40 | Compact inventory images, stock thresholds, availability switch, edit action, search and filters | UI search regression; daily inventory API tests; stock is manually maintained |
| #19 | At most one active trip per driver and atomic competing claims | Concurrent real HTTP/PostgreSQL test; PostgreSQL replaces Firestore by user choice |
| #10 | Actual-weight settlement, released hold, final charge, refund and payout protections | Full fulfillment API and ledger unit regressions |
| #5 | Server-backed order states and authorized scale/handover/complaint media | Full fulfillment and private-media API tests; four-second polling |
| #1 | Four roles, registration/approval, server sessions and protected commands | Auth/role/API tests; PostgreSQL and demo SMS as requested |

## Verification and artifacts

Android: `assembleDebug testDebugUnitTest lintDebug` on the server. Current result:
35 unit tests, zero failures/errors; lint has zero errors and 154 warnings.
Warnings remain tracked by the generated lint report and are not a clean-warning claim.

Backend: 11 integration tests plus 11 issue regressions against the disposable
`grocergo-test` stack at `127.0.0.1:18088`. No test targets production.
The persistence test restarts the test API and PostgreSQL, restores a custom-format
backup into a disposable database, and compares row counts and state checksums.

UI: a separate instrumentation APK exercises the actual app on an isolated emulator.
It checks profile validation/save, online/offline, inventory search and rules input,
and captures all 38 Page routes including long-page scrolls. Screenshot data is
explicitly local fixtures, not evidence of live customers or live merchant payments.
The instrumentation APK is not included in the application.

Server artifacts: `/home/phuc/builds/grocergo/issues-20261218/`.
The standard configuration produced 57 images; the compact configuration (360 ×
640 dp, font scale 130%) produced 90 images. Both covered all 38 routes and passed
the interaction assertions. The checked-in runner was also executed successfully.
Run `ANDROID_HOME=<sdk> sh tools/ui/capture.sh <output-directory> emulator-5588`
after building; use only a disposable emulator. `--help` lists usage.

## Runtime and rollout

The test API uses a separate compose project, database and `.env`; secrets and build
outputs are ignored by Git. Numbered migrations run once under a PostgreSQL advisory
lock. Migration 002 expands media categories; 003 adds a content fingerprint for
comparing uploaded scale images. Existing scale uploads are fingerprinted lazily.

This branch removes only the known built-in unpaid order #1000 from server history.
A genuinely empty history is preserved across save/reload. Existing paid orders
are preserved. The original production API and checkpoint remain unchanged.

The new APK needs this branch's API before profile/media/daily-offer commands can
be used online. Do not distribute it as a production-ready replacement while the
old production API is still running.

Reverse geocoding uses Android Geocoder first, then the server's Nominatim proxy.
Requests have a custom User-Agent, a shared minimum 1.1-second interval, caching,
and per-IP limits. There is no per-keystroke autocomplete. Configure
`NOMINATIM_URL` for a different/self-hosted provider. Public service policy:
https://operations.osmfoundation.org/policies/nominatim/
OSM tile attribution stays visible; tile requests use HTTP caching and a custom
User-Agent. Policy: https://operations.osmfoundation.org/policies/tiles/
