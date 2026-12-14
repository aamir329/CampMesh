# CampMesh 1.5.0 build status

## Source updates in this package
- Added four original offline games: Camp Dash, Air Patrol, Camp Racer, Goal Rush. They run inside the shared HTML app used by Android and Electron desktop.
- Added a combined GitHub Actions workflow for Android APK and Windows desktop artifact builds.
- Bumped Android and desktop app versions to 1.5.0.
- Retained Wi-Fi/cellular upstream selector in Android gateway source.

## Important outstanding engineering work
- Windows VPN is NOT implemented. The current Windows app is Electron and has no Windows TUN/Wintun adapter, privileged routing service, or Windows-to-Android transport. A real implementation needs a Windows tunnel component plus a supported transport (for example USB tethering, Bluetooth PAN, or same-LAN connection) and device testing. Do not claim hotspot-off Windows internet sharing works.
- Android VPN gateway and mesh forwarding remain experimental and have not been tested on a campsite-scale network.
- Current gateway stream limits do not establish a supported phone count. More than 10 phones is an unverified target, not a guarantee.
- Firebase configuration is still placeholder data in app/src/main/assets/firebase-config.js.
- LiveKit needs a deployed token API, Firebase Admin service account on the server, public LiveKit URL, TLS, DNS, and firewall configuration.

## Validation performed
- JavaScript syntax validation for the shared app and desktop/server JavaScript.
- JSON parse validation for package manifests and configuration files.
- Android manifest XML parse validation.
- ZIP archive integrity validation.

## Not validated here
- Full Android Gradle build/APK assembly.
- Windows .exe packaging. These are delegated to the included GitHub Actions workflow.
- Real Android VPN, Wi-Fi upstream sharing, Bluetooth/USB transport, or multi-device load tests.
