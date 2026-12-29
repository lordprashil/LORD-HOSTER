# HOSTER

Native Android app (Kotlin + Jetpack Compose) that serves a folder of static website files
(HTML, CSS, JS, images, fonts) over a local HTTP server. Package `com.lord.hoster`.
Minimum Android 10 (API 29). Target SDK 35. Obsidian + purple Liquid Glass UI.

## Gradle wrapper JAR (required before the first build)

`gradlew` and `gradlew.bat` are included, but `gradle/wrapper/gradle-wrapper.jar` is NOT included
in this archive. The scripts print an error until the JAR is added. Use one of these:

1. Copy it from any Android Studio project (Gradle 8.10.x). Path: `<project>/gradle/wrapper/gradle-wrapper.jar`.
   Place it at `HOSTER/gradle/wrapper/gradle-wrapper.jar`.
2. Or, with Gradle 8.10.x installed on your PC, run in the HOSTER folder:
   `gradle wrapper --gradle-version 8.10.2`

## Build the debug APK

1. Install Android Studio (Ladybug or newer). It bundles JDK 17 and the Android SDK components.
2. Add the wrapper JAR as described above.
3. File > Open > select the `HOSTER` folder. Wait for Gradle sync to finish.
4. Build > Build Bundle(s) / APK(s) > Build APK(s).
5. Output: `app/build/outputs/apk/debug/app-debug.apk`.
6. Copy the APK to the tablet and install it. Allow installs from your file manager.

Command line alternative (JDK 17 on JAVA_HOME, Android SDK configured in `local.properties`):
`./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`).

## Use

- FILES: choose the website folder. It is read in place and never copied. The choice persists across restarts.
- HOME: tap START SERVER. Then open `http://localhost:8080/` or tap an `.html` file in FILES.
- Other devices on the same Wi-Fi can use the Network address shown on HOME.
- Changing the folder while the server runs stops the server, because it would otherwise serve the old folder.

## Behaviour and limits

- Hosting runs in a foreground service with a notification and a Stop action.
  Android can still stop background work (battery optimization, aggressive OEM power management).
  Set HOSTER to Unrestricted in Android Settings > Apps for the most reliable hosting.
- Android 13+ needs notification permission for the service notification to be visible. The server still runs without it.
- The HTTP server is HTTP/1.1, GET and HEAD only, with one request per connection (`Connection: close`).
  It has no HTTPS, no authentication, and no range requests. Use it on trusted networks only.
- Request heads are capped at 8 KB (431 when exceeded). At most 4 requests run at once and 12 wait; further connections get 503.
- Names starting with `.` are never served. Directories without an index file return 404. Directory listings are never generated.
- GPU utilization is not exposed to Android apps, so it is shown as N/A.
- CPU load is read from `/proc/stat`. Some Android builds block that file, and the card then shows N/A.
- The glass effect uses translucent gradients and reflective borders. It is not a real backdrop blur.
