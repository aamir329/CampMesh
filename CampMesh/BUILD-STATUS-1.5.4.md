# CampMesh 1.5.4 — First-Launch Experience and Release Status

## Completed in source
- First-launch Welcome / How to use / Privacy / Safety & Rules centre in the shared Android/desktop web UI.
- Required acknowledgement on first launch, remembered per app version, with a footer action to reopen the guide.
- Standalone user guide, privacy notice and acceptable-use policy.
- Version metadata updated to Android versionCode 10 / versionName 1.5.4 and Windows package 1.5.4.
- ZIP archive integrity and static source checks performed.

## Honest feature status
- The Android source has an experimental peer internet gateway and Android VPN service.
- The complete Windows Wintun tunnel connected to an authenticated Android gateway is not implemented in this package.
- Wi-Fi laptop pairing, Android hotspot automatic fallback and optional USB/ADB laptop transport are not verified end-to-end.
- Firebase and LiveKit client configuration remain placeholders until the operator configures their own project and server.

## Validation not performed
- No APK or EXE was compiled in this environment.
- No Android phone or Windows computer was available for real-device testing.
- No end-to-end VPN traffic, DNS leak, route rollback, hotspot failover, USB failover, penetration or load test was performed.

## Before public release
1. Configure Firebase and LiveKit using the deployment guides; keep service-account and LiveKit secrets server-side.
2. Complete the authenticated Windows-to-Android gateway and Wintun integration.
3. Build signed Android and Windows release artifacts in CI.
4. Test on multiple Android/Windows devices, including loss of Wi-Fi, hotspot, USB, upstream internet and app process.
5. Conduct an independent privacy/security review and publish operator contact and data-retention details.
