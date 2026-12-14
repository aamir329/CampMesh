# CampMesh 1.5.3 — build and implementation status

## Included in this source update
- Updated Android version to 1.5.3 (versionCode 9).
- Updated Windows desktop package version to 1.5.3.
- Added the requested in-app and project documentation credit:
  - Built by Afolabi Aamir aka PrinceDev
  - CEO & Founder, Nexa Innovation Company
  - Quantum Leap
- Preserved the existing Android gateway, Android VPN service, desktop shell, Firebase rules, and GitHub build workflow.

## Important: Windows phone-internet VPN is NOT complete in this build
The supplied project does not contain a Windows Wintun adapter integration, a Windows tunnel supervisor, or an authenticated Windows-to-Android gateway listener. The current Android `InternetShareController` transports gateway traffic through CampMesh Nearby Connections between Android peers; it does not expose the required authenticated SOCKS5 endpoint to a Windows laptop.

The selected architecture for the next implementation stage is:
1. Wi-Fi LAN pairing as the normal phone-to-laptop connection.
2. Android hotspot as a fallback network path.
3. USB/ADB as an optional advanced transport.
4. Windows tun2socks/Wintun engine connected to a phone-side authenticated SOCKS5 gateway.
5. Explicit phone approval, authenticated device identity, rate/session limits, DNS handling, fail-closed behavior, and route rollback.

The open-source Hev SOCKS5 Tunnel project documents Windows support, Wintun runtime requirements, and a Windows build process. It is a candidate tunnel engine, not an integration already included here. See https://github.com/heiher/hev-socks5-tunnel and its MIT license. Wintun must be supplied with the correct architecture and its own license/redistribution requirements respected.

## Validation
- Source ZIP integrity and source edits were checked.
- No Android APK or Windows EXE was built in this environment.
- No real-device Wi-Fi/hotspot/USB tunnel test was run.
- Do not describe the Windows VPN feature as working until end-to-end traffic, DNS behavior, disconnect recovery, and route restoration have passed tests on actual hardware.
