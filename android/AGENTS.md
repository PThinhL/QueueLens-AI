# QueueLens emulator testing

- Keep the Android debug API URL at `https://10.0.2.2:3443/api/` for Gallery, MobileNet and Scanner tests. Verify the generated debug BuildConfig before installing or running a rebuilt APK. Never install an HTTP debug APK.
- Use only `queuelens_scan_test` for the emulator backend. The shared backend's default database can differ. If starting a local test server, use process-scoped `DB_NAME=queuelens_scan_test` and `PORT=3443` in `../backend` with the configured TLS certificate and key. Verify the active database before live tests. Leave production records untouched.
- Leave authentication code unchanged unless a separate bug is confirmed.
