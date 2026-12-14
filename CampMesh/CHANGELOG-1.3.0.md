# CampMesh 1.3.0 — Internet sharing foundation

## Added

- Android VPN client service using the Hev SOCKS5 tun2socks engine.
- A local SOCKS5 endpoint on the receiving phone, with TCP CONNECT and UDP ASSOCIATE support.
- A cellular-network gateway that opens outbound TCP/UDP sockets through the SIM phone's cellular network.
- Live tunnel frames over the existing Nearby Connections mesh, with device-name addressing, duplicate suppression and an eight-hop relay TTL.
- Gateway announce/off messages so a gateway can be discovered through connected CampMesh relay peers.
- Ephemeral ECDH-derived AES-GCM encryption for tunnel payloads, plus a first-use gateway approval prompt for each client.
- Separate UI controls for Android hotspot sharing and hotspot-off CampMesh gateway sharing.
- Android hotspot settings shortcut; Android itself remains responsible for enabling/disabling system tethering.

## How the two modes work

### Android hotspot mode

The gateway phone enables Android's own hotspot from system settings. Android performs the mobile-data tethering and NAT. CampMesh can generate a Wi-Fi QR code for the hotspot credentials.

### CampMesh VPN gateway mode (hotspot off)

The SIM phone enables mobile data and taps **Start SIM Internet Gateway**. A client selects the announced gateway and taps **Connect to Selected Gateway (VPN)**. Android displays its VPN consent dialog. The client VPN sends TCP and UDP traffic to a local SOCKS5 proxy; that proxy forwards traffic over the Nearby Connections mesh to the gateway, which opens the real internet sockets using the cellular network.

## Important testing notes

- This is an initial implementation and has not yet been built as a full Android APK or tested on physical Android devices in this environment.
- It requires Android Google Play services / Nearby Connections, an active SIM data plan on the gateway, and Android VPN consent on each client.
- Keep CampMesh open on the gateway while sharing; battery optimization may stop the app's mesh connection.
- Mesh forwarding currently floods tunnel frames through connected peers with an eight-hop TTL. This is functional routing scaffolding, not an optimized route table; throughput will depend heavily on the number and quality of relay links.
- Carrier policies, OEM power management, radio coexistence and Android version differences can affect throughput and availability.
- The ECDH exchange is not yet authenticated against a verified device identity; an active relay could attempt impersonation. Do not use this first test build for sensitive traffic until real-device testing and security review are complete.
