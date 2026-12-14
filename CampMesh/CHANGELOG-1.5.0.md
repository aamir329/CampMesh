# CampMesh 1.5.0 — source update

## Added
- Four original offline arcade mini-games: Camp Dash (endless runner), Air Patrol (plane dodger), Camp Racer (traffic dodger), and Goal Rush (soccer shooting).
- Keyboard and touch controls for the new games.
- A combined GitHub Actions workflow to build the Android debug APK and Windows desktop package in one workflow run.

## Carried forward
- Android internet gateway source selection for Wi-Fi or cellular upstream.
- Existing Android VPN client/gateway prototype, chat, group tools, and LiveKit token service scaffold.

## Not completed in this release
- A Windows VPN/TUN adapter client and Windows-to-Android transport. The Windows package remains the Electron desktop app and does not route the laptop's system traffic through the phone.
- Production Firebase/LiveKit deployment and real-device network validation.
- Large-scale capacity certification.
