# $ZKAS MINER

![ $ZKAS MINER logo](assets/zkas-miner-logo.png)

One-tap Android miner for the [ZKas Pool](https://mining-pool.zkas.info/#randomx) RandomX mode. Paste a payout address, tap Start, and the phone CPU mines `rx/0`. A `zkas:` address is paid in shielded ZKAS. A Monero address starting with `4` or `8` is paid in XMR.

This replaces the long Termux setup people use today (install packages, clone XMRig, patch donate, compile, wake-lock, then run a long command line).

$ZKAS MINER is **not** on Google Play. Play bans on-device mining. Install a signed APK from [GitHub Releases](https://github.com/B3RNT1/ZMINER/releases) and verify it. The GitHub repository stays `B3RNT1/ZMINER`, and the Android application id stays `info.zkas.zminer`, so an installed build can update in place.

## Fees

Two fees apply. Both are disclosed in the app.

| Fee | Amount | Who takes it | How it works |
| --- | --- | --- | --- |
| App developer fee | **0.5%, always on** | $ZKAS MINER | Every 200 minutes of mining time, the app mines **1 minute** to `FEE_ADDRESS` on the same pool, then switches back to your address. Same idea as XMRig donate, written in plain code. There is no off switch. |
| Pool fee | **1%** | ZKas Pool | Taken by the pool when it splits a found block. Separate from the app fee. |

The fee address lives in one constant:

```kotlin
// app/src/main/java/info/zkas/zminer/FeeConfig.kt
const val FEE_ADDRESS =
    "zkas:p92lqwlnwc3ney0g29h04822frvcs2nx66c0kpmlqznfxyn8g22pn2x8pgxnxcnkpcnvdwqkj609497"
```

If `FEE_ADDRESS` ever fails the same checksum check as a user payout address, the fee minute pauses. The app never mines the fee slice to an invalid address.

On first launch you must tick a box accepting the fees, then agree on the Release of Liability and Assumption of Risk screen, before mining. The main screen always shows `App fee: 0.5%, always on` and says when the fee slice is running. About repeats the fees and the liability text. If the liability text changes, the app asks you to agree again.

## Release of Liability and Assumption of Risk

The full text is in [LIABILITY.md](LIABILITY.md).

Mining runs your CPU at full load for long periods. It makes phones hot, drains the battery, and can wear out or swell the battery or damage the device over time. There are no automatic temperature cutoffs. Watch the temperature readouts, use fewer threads, remove the case, and add airflow.

Do not mine on a phone you depend on, and never leave a hot or swelling phone charging unattended. You use $ZKAS MINER at your own risk. It is provided as is with no warranty, as stated in GPL-3.0. The developer is not responsible for damage to devices or property, or for lost earnings or data. Mining may void your phone warranty.

Pool payouts depend on the pool finding blocks and are not guaranteed. Check your local laws and taxes.

By tapping I Agree, you voluntarily assume all risks of using $ZKAS MINER and release, waive and discharge the developer and contributors from any and all claims, liability or damages arising from its use, including damage to your device, battery, property, lost earnings or data, to the fullest extent permitted by law.

XMRig is built from upstream source with **XMRig's own donate level set to 0**. The 0.5% above is the only app fee.

## What the app does

- One main screen: payout address, optional rig name, big Start/Stop.
- Live hashrate, accepted shares, CPU temperature, battery temperature, and pool balance/stats for the address. Hashrate and accepted shares come from XMRig's local HTTP API, with the miner log as a fallback if that poll fails. The main screen also shows the last miner output lines so a failed pool connection is visible. Temperature is shown for information only; mining does not pause for temperature.
- CPU temperature is the average of readable CPU core thermal zones (`cpu-0-0-usr`, `cpu0`, `mtktscpu`, and similar). If a device exposes no named CPU cores, the app averages readable `cpu`, `soc`, or `tsens` zones, and if those are missing it uses the hottest remaining readable zone. The sensor name is shown under the readout. The Thermal zones screen lists every visible `/sys/class/thermal/thermal_zone*` entry with its type, raw value, and Celsius conversion so it can be compared with apps such as DevCheck. GPU, modem, PMIC, and battery zones stay listed there and are not preferred over cpu, soc, or tsens zones. `HardwarePropertiesManager` is queried only as a fallback; ordinary apps usually cannot read it because it needs the privileged `DEVICE_POWER` permission.
- Foreground service, persistent notification, and a wake lock so mining continues with the screen off.
- Safety: thread count (default half the CPU threads), auto-pause below a battery level when not charging, optional mine-only-while-charging and only-on-Wi-Fi.
- Pool: `xmr.zkas.info:3333`, user = address or `address.rigname`, password `x`.
- Stats JSON: `https://mining-pool.zkas.info/xmr/api/miner?address=…` (and `/mode3/api/miner` for ZKAS balances).

Payouts are Mondays from $3. **Small pools find blocks rarely, so payouts come in lumps.** Work between blocks is not lost; it counts until a block pays it.

## Network

The app talks only to:

- the pool stratum at `xmr.zkas.info:3333`
- the pool stats API at `mining-pool.zkas.info`

No trackers, no analytics, no other network calls. XMRig's local HTTP API stays on `127.0.0.1`.

## Get the APK

1. Download the latest APK from [Releases](https://github.com/B3RNT1/ZMINER/releases).
2. Verify it (see below).
3. On the phone, allow installs from the browser or file manager you used, then open the APK.

Google Play Protect will warn on sideloaded APKs. That is expected for an app that is not on Google Play. Choose to install anyway after you have verified the APK.

A debug APK is also produced by CI on every pull request. Debug builds are signed with the committed debug-only keystore in `keystore/`, so a newer debug APK updates an existing debug install in place. Release APKs use a separate release key. Switching between debug and release builds requires uninstalling the installed build first, because those APKs are signed with different keys. An older CI debug APK signed with a one-off key must also be uninstalled once before the stable debug key can take over.

## Build from source

Needs JDK 17+, Android SDK 35, NDK `27.2.12479018`, and CMake.

```bash
export ANDROID_HOME="$HOME/Android/Sdk"   # or your SDK path
./scripts/setup-android-sdk.sh            # optional helper if the SDK is missing
./scripts/build-xmrig-android.sh          # builds libxmrig.so for arm64-v8a and armeabi-v7a
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. Debug builds use the committed keystore `keystore/zminer-debug.keystore`. That key is public and marked debug-only. It is not a release key.

Release signing reads these environment variables when they are set:

- `ZMINER_KEYSTORE`
- `ZMINER_KEYSTORE_PASSWORD`
- `ZMINER_KEY_ALIAS`
- `ZMINER_KEY_PASSWORD`

```bash
./gradlew assembleRelease
```

Never commit a release keystore. Do not sign a release APK with the debug keystore.

### What the native build does

`scripts/build-xmrig-android.sh`:

1. Fetches libuv `v1.53.0` and XMRig `v6.27.0`.
2. Sets `kDefaultDonateLevel` and `kMinimumDonateLevel` to `0` in `src/donate.h`.
3. Cross-compiles with the NDK for `arm64-v8a` and `armeabi-v7a`.
4. Installs each binary as `app/src/main/jniLibs/<abi>/libxmrig.so` so Android can execute it from `nativeLibraryDir`.

## Verify an APK

Transparency is the point. A closed fee-skimming miner APK burned people; this project is meant to be checked.

1. Read `FeeConfig.kt` and `FeeScheduler.kt`. Confirm the fee is 1 minute every 200 minutes and that `FEE_ADDRESS` is the published address.
2. Confirm `scripts/build-xmrig-android.sh` sets XMRig donate to 0.
3. Rebuild from the same git tag on a clean machine with the pinned NDK.
4. Compare:
   - `sha256sum` of the release APK
   - `apksigner verify --print-certs` (certificate fingerprint). Debug CI APKs should match the committed debug certificate SHA-256 `CD:17:B2:F7:7B:88:2C:3D:A0:BF:C5:7A:15:E5:C2:5B:FF:8B:08:C5:7C:61:7A:87:F5:ED:24:60:01:BD:86:B8`. Release APKs must not use that debug certificate.
   - the packaged `libxmrig.so` hashes for each ABI

```bash
./scripts/verify-apk.sh path/to/ZMINER.apk
```

Bit-for-bit APK reproducibility depends on the same JDK, SDK, NDK, and Gradle versions. CI pins those versions. If two independent rebuilds match, the published APK matches the source.

## F-Droid

The app is meant to be F-Droid friendly:

- GPL-3.0, same as XMRig
- no proprietary libraries
- no trackers or analytics
- network limited to the pool and its stats API
- native miner built from upstream source in the tree's build script

F-Droid metadata lives under `fastlane/metadata/android/`.

## Unit tests

```bash
./gradlew testDebugUnitTest
```

They cover:

- fee scheduler timing, including that the fee is exactly 0.5%
- `zkas:` and Monero address validation
- that mining does not pause for CPU or battery temperature
- the default phone thread count
- XMRig hashrate and accepted-share parsing from the HTTP summary and miner log
- that accepted shares stay counted across XMRig restarts
- CPU thermal-zone selection, millidegree conversion, and averaging of CPU core zones
- that only the current liability-release version counts as accepted

## License

GPL-3.0-or-later. XMRig is GPL-3.0; this app bundles an XMRig binary built from that source.

## Honest limits

- Phone mining is slow next to a desktop. RandomX wants a lot of RAM; low-RAM phones fall back to XMRig light mode.
- The pool is small, so blocks (and payouts) arrive in lumps.
- Android may still kill background work if battery optimization is aggressive. The persistent notification and wake lock are there to keep mining alive; disable battery optimization for $ZKAS MINER if the phone still stops it.
