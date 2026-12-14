# CampMesh 1.4.0 build status

## Source changes
- Added selectable Android gateway upstream: existing Wi-Fi or cellular.
- Added source selector to the Android Internet Sharing screen.
- Updated Android and Windows package versions to 1.4.0.
- Retained both Android and Electron desktop projects and existing GitHub Actions workflows.

## Not verified in this workspace
- Full Android Gradle build / APK assembly (Android SDK and Gradle are not installed in this workspace).
- Windows portable EXE build (must run on GitHub Actions Windows runner).
- Real-device Wi-Fi and cellular gateway operation.
- Physical multi-hop mesh performance.

## Not implemented
- Windows VPN adapter/tunnel client.
- Windows-to-Android gateway transport/pairing. The existing mesh uses Google Nearby Connections on Android and does not expose a Windows peer transport.
- Guaranteed support for more than 10 phones. The current Android gateway has a 12-TCP-stream cap, which is not a phone-count guarantee. Capacity requires testing and redesign of relay traffic/backpressure.

## Security caution
The current ECDH handshake does not authenticate a peer against a trusted device identity. Treat the experimental internet tunnel as a test feature; do not use it for sensitive traffic until authenticated pairing and security review are implemented.
