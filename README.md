# HOSTER

<p align="center">
  <strong>HOSTER — Your Android Static Website Server</strong>
  <br />
  Host your websites directly from your Android device.
  <br /><br />
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android" />
  <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
</p>

---

## Overview

**HOSTER** is a native Android application that turns your device into a local HTTP server for hosting static websites.

Select a folder containing your website files, start the server, and access your website through a browser. Other devices connected to the same Wi-Fi network can access it too.

Built with Kotlin and Jetpack Compose, HOSTER features an Obsidian-inspired interface with purple Liquid Glass styling.

## Features

- **Local website hosting** — Serve HTML, CSS, JavaScript, images and fonts.
- **Folder-based hosting** — Select an existing website directory without copying its contents.
- **Network access** — Access your hosted website from other devices on the same Wi-Fi network.
- **Foreground service** — Keep the server running with a persistent notification and Stop action.
- **Persistent folder selection** — Your selected website folder is remembered across restarts.
- **Resource monitoring** — View available system statistics.
- **Modern interface** — Obsidian-inspired design with purple translucent gradients and reflective borders.

## Requirements

| Requirement | Details |
|---|---|
| Platform | Android |
| Minimum Android | Android 10 (API 29) |
| Target SDK | 35 |
| Language | Kotlin |
| UI Framework | Jetpack Compose |
| Package ID | `com.lord.hoster` |

## Installation

1. Open the project's **Releases** section on GitHub.
2. Download the latest HOSTER APK.
3. Install it on your Android device.
4. Allow installation from your chosen file manager if Android requests permission.

## Build from Source

### Prerequisites

- Android Studio (Ladybug or newer).
- JDK 17.
- Android SDK.
- Gradle wrapper files included in the repository.

### Steps

1. Clone or download this repository.
2. Open the `HOSTER` project folder in Android Studio.
3. Allow Gradle synchronization to finish.
4. Build the debug APK using Android Studio or the command line.

**Windows:**

```powershell
.\gradlew.bat assembleDebug
```

**Linux / macOS:**

```bash
./gradlew assembleDebug
```

The generated APK will be located at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## How to Use

1. Open HOSTER.
2. Go to **FILES** and select your website folder.
3. Return to **HOME**.
4. Tap **START SERVER**.
5. Open the displayed local address in your browser.

To access the website from another device, connect both devices to the same Wi-Fi network and use the Network address displayed on the HOME screen.

You can also tap an `.html` file from FILES to open it.

**Note:** Changing the selected folder while the server is running stops the server to prevent it from serving files from the previous directory.

## Technical Details

### HTTP Server

- HTTP/1.1
- GET and HEAD methods.
- One request per connection (`Connection: close`).
- Request headers limited to 8 KB.
- Maximum 4 concurrent requests.
- Up to 12 additional waiting requests.
- Excess connections receive HTTP 503.
- Oversized request headers receive HTTP 431.

### File Handling

- Files are served directly from the selected directory.
- Hidden files and directories (names starting with `.`) are not served.
- Directories without an index file return HTTP 404.
- Automatic directory listings are not generated.

### Background Operation

Hosting runs through an Android foreground service with a notification and Stop action.

For more reliable background operation, consider setting HOSTER's battery usage to **Unrestricted** in Android Settings.

Android 13 and newer require notification permission for the service notification to be visible. The server can still run without this permission.

## Limitations & Security

HOSTER is designed for local static website hosting, not production-grade public web hosting.

- No HTTPS support.
- No authentication.
- No HTTP range requests.
- No directory listings.
- Only GET and HEAD requests are supported.
- Android battery management and manufacturer-specific restrictions may stop background services.

**Security:** HOSTER has no built-in authentication. Use it only on trusted networks and avoid exposing sensitive files.

## System Statistics

- GPU utilization is not exposed to Android apps and is displayed as `N/A`.
- CPU load is read from `/proc/stat`. Some Android builds restrict access to this file, in which case the value is displayed as `N/A`.

## Interface

The interface uses translucent gradients and reflective borders to create its Liquid Glass-inspired appearance. It does not use real-time backdrop blur.

---

<p align="center">
  <strong>HOSTER</strong>
  <br />
  Built with Kotlin. Designed for Android.
  <br /><br />
  <strong>-LORD P</strong>
</p>
