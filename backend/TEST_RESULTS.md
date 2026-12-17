# Verification — 17 December 2026

Release: Android 1.1-server (versionCode 2), API https://grocer.caohoangphuc.id.vn.

- Android: `assembleDebug testDebugUnitTest` passed; 20 unit tests, no failures.
- API: 11 integration scenarios passed against a separate PostgreSQL test stack. Coverage includes authentication, role enforcement, private data/media, idempotent commands, conflicting edits, atomic batch rollback, insufficient balance, concurrent checkout and driver claim, delivery, complaints and refunds.
- Persistence: API restart, PostgreSQL restart, custom-format dump/restore and restored data checksum comparison passed.
- Android API 35 emulator: installed APK, logged in using public HTTPS, topped up the demo wallet, saved a cart and note, and confirmed persistence after force-stop/relaunch.
- Network interruption: disabled emulator network, confirmed a persisted pending command and retry dialog, restored network and retried. Wallet increased exactly once by 200,000 VND and pending command cleared.
- Final APK update installed successfully; application launched with no AndroidRuntime crash. APK signature verified and public download SHA-256 checked.
- Production health check, tunnel service and daily backup timer verified; manual database backup created and its archive checked.

Limits: Android checks used an emulator, not a physical phone. OTP is fixed at 123456 for demonstration; SMS and wallet top-ups do not send real messages or move real money. Restart and destructive restore tests used the separate test database. Backups currently remain on the same server.
