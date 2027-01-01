# Debug keystore — not for release

`zminer-debug.keystore` signs **debug APKs only**.

It is committed so local builds and GitHub Actions produce debug APKs with the same certificate. Android then updates a debug install in place instead of failing with "App not installed".

This key is public. Anyone can sign a debug APK with it. **Do not use it for release builds, GitHub Releases, or F-Droid.**

Release signing stays separate and reads `ZMINER_KEYSTORE`, `ZMINER_KEYSTORE_PASSWORD`, `ZMINER_KEY_ALIAS`, and `ZMINER_KEY_PASSWORD`. Never commit a release keystore.

Debug keystore credentials, for local `assembleDebug` only:

- store file: `keystore/zminer-debug.keystore`
- store password: `zminer-debug`
- key alias: `zminer-debug`
- key password: `zminer-debug`
