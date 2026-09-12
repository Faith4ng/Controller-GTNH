# triton-probe (E2)

Standalone Java probe: drive a Triton / Steam Controller (2026) over raw HID and
report what actually comes back. No Minecraft involved — this exists to answer
`docs/EXPERIMENTS.md` E2 and to grow into the mod's `TritonProtocol` + backend layer.

## Build

```bash
./build.sh              # builds both baselines, produces triton-probe.jar
./build.sh run          # --selftest, no hardware required
./build.sh list         # enumerate 28DE:* devices
./build.sh probe --seconds=15 --imu --print=state
```

Windows (this is where E2 gets answered -- WSL cannot see the USB device):

```powershell
.\build.ps1 run
.\build.ps1 list
.\build.ps1 probe -Seconds 20 -Raw
.\build.ps1 probe -Transport hid4java -Seconds 20   # cross-check
```

`build.sh` downloads `hid4java-0.8.0.jar` + `jna-5.19.1.jar` into `lib/` (both MIT;
URLs pinned in the script).

Two compile passes:

| pass | target | what |
|---|---|---|
| A | `--release 8` | `Triton`, `Frame`, `Transport`, `Hid4JavaTransport`, `Probe` — the vanilla 1.7.10 baseline |
| B | `--release 22` | `panama.WindowsHidTransport`, `panama.LinuxHidTransport` |

`Probe` reaches pass B only through `Class.forName`, which is why pass A links without
the FFM classes. On the current machine pass A compiles fine with JDK 25's `javac`.

## What each transport is

- `panama` — FFM API, **zero third-party libraries and zero bundled native binaries**:
  - Windows: `setupapi.dll` (interface enumeration) + `hid.dll` (`HidD_SetFeature`) +
    `kernel32` (`CreateFileW`/`ReadFile`/`WriteFile`)
  - Linux: `libc` (`open`/`read`/`write`) + `ioctl(HIDIOCSFEATURE)` on `/dev/hidraw*`,
    enumeration via `/sys/class/hidraw/*/device/uevent`
- `hid4java` — the Java 8 fallback, and the cross-check for panama: run the same
  scenario through both and diff the output.

## Verifying status of this code

| piece | status |
|---|---|
| `Triton` protocol constants + parser | **`--selftest` passes** (29 assertions). Constants transcribed from SDL3 upstream on 2026-09-13: `ID_SET_SETTINGS_VALUES=0x87`, `SETTING_LIZARD_MODE=9`, `SETTING_IMU_MODE=48`, `GYRO_MODE_RAW=0x18`, feature report id `0x01`/64 bytes, rumble report id `0x80`/10 bytes, `0x42` payload 45 bytes |
| `panama.LinuxHidTransport` | constructs and runs on JDK 25 (libc symbols bound, `/sys` enumeration works); reports "no device" — **hardware path not yet exercised** |
| `panama.WindowsHidTransport` | **compiles; never executed** (no Windows run yet). x64-only. The struct sizes most likely to bite are `SP_DEVICE_INTERFACE_DATA.cbSize` (32 on x64) and `SP_DEVICE_INTERFACE_DETAIL_DATA.cbSize` (8 on x64) |
| `Hid4JavaTransport` | compiles; untested against hardware |

## Run on Windows (this is where E2 actually gets answered)

WSL cannot see the USB device, and PowerShell is unreliable on `\\wsl.localhost` paths, so
run from a real Windows directory. The tree is copied to `C:\Temp\triton-probe` by:

```bash
mkdir -p /mnt/c/Temp/triton-probe && cp -r src build.ps1 README.md /mnt/c/Temp/triton-probe/
```

```powershell
cd <repo>\experiments\triton-probe
java --enable-native-access=ALL-UNNAMED -jar triton-probe.jar --list
java --enable-native-access=ALL-UNNAMED -jar triton-probe.jar --seconds=20 --print=state --raw
java --enable-native-access=ALL-UNNAMED -jar triton-probe.jar --seconds=20 --imu
java --enable-native-access=ALL-UNNAMED -jar triton-probe.jar --rumble=40000 --seconds=3
# cross-check with the Java 8 transport:
java --enable-native-access=ALL-UNNAMED -jar triton-probe.jar --transport=hid4java --seconds=20
```

Before running: **close Steam completely** (tray -> Exit, not just close the window). The E2
baseline is "Steam not running"; whether it can coexist is E1.

Flags: `--raw` dumps only the first 20 reports (`--raw-limit=N` to change) -- at ~250Hz a
full raw dump would bury everything else.

## What E2 needs to tell us

1. Does `lizard-off` take effect, and does the 3 s heartbeat hold it off (watchdog is ~8 s)?
   → the probe prints `LIZARD MODE IS OFF -- raw state reports flowing` when `0x42` frames arrive.
2. Actual report rate (this settles the 60 Hz vs 248/266 Hz contradiction).
3. Report-id byte handling per OS. Windows strips the id when a top-level collection has a
   single input report id; Triton's vendor collection has several (`0x42/43/45/46/47/79`), so
   the id is expected to be present — the `report-id bytes:` line counts
   `present / stripped / stray-leading / unknown` instead of assuming.
4. Trigger semantics: SDL's `raw*2-32768` mapping implies **raw 0 = released** (not centred).
   Confirm by pulling slowly.
5. Whether `--imu` starts producing accel/gyro rows.
6. Whether the haptics output report moves the LRA motors, and whether it needs the 40 ms resend.

## Not for the mod, deliberately

The jar is packaged as a Multi-Release JAR (`root` = release 8,
`META-INF/versions/22` = FFM). That is fine for `java -jar`, but **the mod must not ship
this way** — 1.7.10's `LaunchClassLoader` ignores `META-INF/versions/` (evidence in
`docs/DECISIONS.md` D5-revised). The shipping form for the mod is a nested jar loaded by a
private classloader, see `docs/ARCHITECTURE.md` §4.
