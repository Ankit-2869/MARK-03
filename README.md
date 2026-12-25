# MARK-03 · Phase 1 face tracking

An old Android phone draws two cyan eyes and follows a face with its front camera. The eyes follow small shifts. With turns enabled, a face near either edge can also trigger a brief turn of the two-wheel base.

**Release scope** — This is a tracking-only adaptation of the MARK-03 Android project and a matching ESP32 sketch. The December 12 material illustrates detection, mirrored gaze and expressions. No release tag identifies the exact APK or firmware in the video. These files build the tracking edition only. The two browser examples are separate from the APK.

```text
Phone front camera -> CameraX -> ML Kit face detection
                                      |
                               center X + count
                                      |
                            local WebView JavaScript
                             /                    \
                     animated eyes          Kotlin FaceBridge
                                                   |
                                      Bluetooth Classic SPP
                                        L1 or R1 + line feed
                                                   |
                                          ESP32 -> L298N
                                                  /     \
                                            motor A    motor B
```

## Try it without hardware

Download the source and open these local files in a modern browser. The pages use no external scripts, camera or microphone.

- [Robot face](app/src/main/assets/index.html) blinks on its own. To simulate a face in the browser console, run `window.onAndroidFace(80, 1)`, then `window.onAndroidFace(420, 1)`. The eyes move in opposite directions between the two inputs. Run `window.onAndroidFace(0, 0)` to center them. A regular browser has no Android motor bridge.
- [Arcade](examples/arcade.html) uses taps for Star Defender and pointer movement or dragging for Palm Pong. The paddle game runs for 45 seconds or until either side scores seven. Its hand-position callback accepts simulated coordinates. The example contains no live hand recognition.
- [Focus](examples/focus.html) alternates 25 minutes of focus with five-minute breaks. Check **Run timer**. Uncheck **Face present** to simulate absence. The next one-second tick after more than 1.5 seconds of inactivity pauses the countdown. Checking the box again resumes it unless manually paused.

The examples preserve logic from the wider project. Their inclusion in the December 12 build is unverified.

### Run the checks

Run all commands from the repository root. The tests use Node.js built-ins only. The tested version was Node.js 24.22.1.

```sh
node tests/tracking.cjs
node tests/examples.cjs
```

The first command exercises the actual [WebView script](app/src/main/assets/index.html) with a simulated clock, display and Bluetooth bridge. It also checks the sketch's pin definitions, command parser and timed stop calls. The second exercises the examples' controls with a simulated document and synthetic inputs. These checks do not measure motor behavior or validate camera detection.

## Hardware and signal map

| Quantity | Component | What is known |
| --- | --- | --- |
| 1 | Android phone with front camera | The builder reports an Honor 7A running Android 8, mounted in landscape. The app requires Android 8.0 (API 26) or later and targets Android 14 (API 34). Bluetooth Classic is needed for turns only. |
| 1 | Original ESP32 development board | Requires [Bluetooth Classic Serial Port Profile (SPP)](https://docs.espressif.com/projects/arduino-esp32/en/latest/api/bluetooth.html). BLE-only boards cannot run this link. The exact board variant is unknown. |
| 1 | L298N dual H-bridge module | Controls the two motor channels. |
| 2 each | Motors and wheels | Motor ratings, gearing and wheel diameter are unknown. |
| 1 set | Chassis, phone mount, wiring and power supplies | Dimensions, battery specifications and final power distribution are unverified. |

The [firmware](firmware/Mark03/Mark03.ino) defines the six signals below. The build notes associate A with the left motor and B with the right. The physical connections and polarity have not been verified.

| L298N signal | ESP32 GPIO | Sketch function |
| --- | ---: | --- |
| ENA | 25 | PWM channel 0 |
| IN1 | 26 | Motor A direction |
| IN2 | 27 | Motor A direction |
| ENB | 32 | PWM channel 1 |
| IN3 | 14 | Motor B direction |
| IN4 | 12 | Motor B direction, also MTDI |

**Check GPIO12 before connecting the driver.** On the original ESP32, GPIO12 (MTDI) is a boot strapping pin. If external circuitry holds it high at reset, it can select 1.8 V for the flash supply instead of the default 3.3 V. This can prevent a board with 3.3 V flash from booting or flashing. Check your board and driver documentation against [Espressif's boot-mode guide](https://docs.espressif.com/projects/esptool/en/latest/esp32/advanced-topics/boot-mode-selection.html). If you reassign IN4, change both the wiring and sketch and update the pin test.

**Keep motor power disconnected while wiring.** The signal map is incomplete as a power schematic. Verify supply voltage and current, motor ratings, driver jumpers, common signal ground and wheel polarity for your parts. Both channels use the same direction pattern for each turn. Motor mounting and polarity determine the physical result. Raise the wheels for the first test and keep a physical motor-power disconnect within reach.

## Build the Android tracking app

Use a JDK 21 installation and a standalone Gradle 8.13 distribution. Put `gradle` on PATH and set `JAVA_HOME` to the JDK root and `ANDROID_HOME` to the Android SDK root. Install Android SDK Platform 34 and Build Tools 35.0.0 using Android Studio's SDK Manager. If you use the SDK command-line tools instead, put `sdkmanager` on PATH and run the first command below. The repository omits the Gradle wrapper binary and machine-specific configuration.

```sh
sdkmanager "platforms;android-34" "build-tools;35.0.0"
gradle --version
gradle --no-daemon --max-workers=2 :app:assembleDebug
```

The first build needs access to Google Maven, Maven Central and the Gradle plugin portal. With all dependencies cached, the following command builds offline.

```sh
gradle --no-daemon --offline --max-workers=2 :app:assembleDebug
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. Its application ID is `com.example.mark_03.tracking`. The launcher is `com.example.mark_03.MainActivity`.

The [Android build file](app/build.gradle.kts) pins Android Gradle Plugin 8.13.2, Kotlin 2.0.21, AndroidX Core KTX 1.10.1, Activity 1.8.0, CameraX Camera2 and Lifecycle 1.3.0, and ML Kit face detection 16.1.6. Direct dependency versions are fixed. A byte-identical signed APK is not guaranteed.

## Compile the ESP32 sketch

Use Arduino CLI 1.3.1 on PATH. If the ESP32 core is missing, install the version below using [Espressif's board index](https://docs.espressif.com/projects/arduino-esp32/en/latest/installing.html). Setup requires network access. Keep version 2.0.17 because the sketch uses the bundled BluetoothSerial library and [LEDC functions removed in core 3.x](https://docs.espressif.com/projects/arduino-esp32/en/latest/migration_guides/2.x_to_3.0.html).

```sh
arduino-cli core update-index --additional-urls https://espressif.github.io/arduino-esp32/package_esp32_index.json
arduino-cli core install esp32:esp32@2.0.17 --additional-urls https://espressif.github.io/arduino-esp32/package_esp32_index.json
arduino-cli compile --fqbn esp32:esp32:esp32 --jobs 2 firmware/Mark03
```

The compile command uses the generic ESP32 target and does not upload firmware. Confirm the board variant, port and upload settings for your hardware before flashing.

## Pair and test on the bench

1. With motor power off, load the sketch on a compatible board and enable Bluetooth on the phone. Pair your own board in Android settings. The sketch advertises `MARK-03`. Verify the device before pairing because a display name alone does not establish identity.
2. Install and open **MARK-03 Tracking**. Allow the camera. The app enables the **Enable turns** button after a successful analysis frame, even if the frame has no face. Check gaze by moving a single face across the field of view.
3. Secure the base with wheels raised before applying motor power. Tap **Enable turns**. On Android 12 or later, grant [Nearby devices access](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions) when prompted and tap again once the button is enabled. **Cancel** closes a pending connection. **Disable turns** indicates a connected socket.
4. Move one face near each edge. Check direction and the stop after each pulse. Move back to the center and confirm the base settles. Cut motor power if behavior differs from expectations.

If the button stays disabled, check Camera permission in Android settings and reopen the app. For connection failures, check Bluetooth is on, exactly one paired device is named `MARK-03`, and no other serial client holds the connection. The app uses RFCOMM with the standard serial service UUID. It does no discovery. If you rename the device, change the name in both the sketch and the [paired-device filter](app/src/main/java/com/example/mark_03/MainActivity.kt).

**Disable turns is not an emergency stop.** It disconnects the phone. A command already transmitted or buffered can still execute. There is no acknowledgement, position feedback or separate stop command.

## How tracking works

The app scales the first detected face's horizontal center to 0–500 using the rotated frame width and forwards updates at least 40 ms apart. The WebView mirrors the gaze around 250. With zero or multiple faces it centers the eyes and requests no turn. The center band lets the eyes respond to small shifts without repeatedly moving the base.

| One face at horizontal position | Bluetooth text | Sketch action |
| --- | --- | --- |
| 0 through 80 | `L1\n` | `turnLeft()` |
| Above 80 and below 420 | None | No new turn |
| 420 through 500 | `R1\n` | `turnRight()` |

Each line ends with one LF byte. The turn check runs only after more than 200 ms since the last eligible check, including checks inside the center band. A face that stays near an edge can trigger repeated pulses. The bridge accepts only these two commands and drops overlapping writes.

Both PWM channels use 1 kHz and 8-bit resolution. Starting from stopped direction pins, the sketch writes duty 170, waits 40 ms, sets direction, then writes duty 120 for 150 ms. It ends by clearing the direction pins and PWM. These are code timings. Physical turn angle and speed remain unmeasured.

## Camera, privacy and offline use

- Camera access is requested on first use. The app rechecks permission on resume. Pausing the activity unbinds analysis and disconnects Bluetooth. Returning can restart the camera if permission remains granted. Turns require a fresh connection. **Disable turns** alone leaves gaze tracking active. Android manages permission grants.
- CameraX and ML Kit process frames in memory. The activity releases each frame after processing. The local page receives the horizontal coordinate and face count. This code contains no recording, image export, identity matching or face-history storage. The Bluetooth payload consists only of turn commands, which can indirectly reveal movement.
- The debug APK includes the detector model. The [manifest](app/src/main/AndroidManifest.xml) removes Internet and network-state access, requests no microphone permission and disables backup. The WebView blocks network loads. [Google's ML Kit notice](https://developers.google.com/ml-kit/terms) describes on-device input processing and SDK metrics. The app is designed for offline tracking after installation. Runtime traffic and system-level telemetry have not been measured.

## Verification and rights

| Check | Observed result |
| --- | --- |
| Offline Android debug build, Gradle 8.13 and JBR 21.0.8 | Passed. Two native libraries were packaged without stripping debug symbols. |
| APK inspection | Launcher and SDK levels matched. Camera, legacy Bluetooth, Bluetooth Connect and an internal receiver permission were present. No Internet or microphone permission. The packaged HTML matched the source and passed the tracking test. |
| Arduino CLI 1.3.1 and ESP32 core 2.0.17 | Earlier compile of the unchanged sketch passed with 1,093,653 bytes of program storage and 39,852 bytes of global variables. |
| Node.js tests | Tracking and both browser examples passed simulated checks. |

No phone launch, live camera, Bluetooth pairing, firmware upload or motor test was performed for this edition. The build has a separate application ID and simplified startup and connection handling. The original fixed device address, continuous calibration routines, voice and media integrations, integrated games and private configuration are omitted. The original app's settings-gear shutdown gesture is absent from this edition.

**No project-wide reuse license has been selected.** This repository contains source and documentation only. It grants no additional reuse rights. The build resolves third-party dependencies separately, including the detector model. AndroidX uses [Apache 2.0](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt). The [ESP32 Arduino core 2.0.17](https://github.com/espressif/arduino-esp32/blob/2.0.17/package.json) declares LGPL-2.1-or-later. The [ML Kit terms](https://developers.google.com/ml-kit/terms) apply to the detector. Review all applicable dependency terms and notices before distributing binaries.
