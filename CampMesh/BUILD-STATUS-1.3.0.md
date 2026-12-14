# CampMesh 1.3.0 build status

## Source changes included

- Android hotspot-settings shortcut and QR helper.
- Hotspot-off cellular gateway using Android `ConnectivityManager` cellular network binding.
- Android client `VpnService` with Hev SOCKS5 tun2socks integration.
- Local SOCKS5 TCP CONNECT and UDP ASSOCIATE endpoint.
- Nearby Connections mesh forwarding for gateway announcements and live tunnel frames, up to eight hops.
- ECDH-derived AES-GCM encryption for tunnel payloads and first-use gateway owner approval.
- Private/local destination filtering.

## Checks performed in this workspace

- Android manifest XML parsed successfully.
- Laptop and server package JSON parsed successfully.
- Existing JavaScript files passed `node --check`.
- `MeshChat.kt`, the VPN service and internet-sharing controller passed Kotlin compilation against lightweight API stubs.
- ECDH/AES-GCM interoperability was exercised between two independent JVM key pairs.

## Not performed

- A full Android Gradle build / APK assembly. This workspace does not have the Android SDK or Gradle executable installed.
- Installation or runtime testing on physical Android phones.
- Throughput, roaming, multi-hop load, battery, carrier compatibility or security certification.
- Windows installer rebuild; the Windows app source was left unchanged.

## Security and operational caveats

- The ECDH key exchange is not yet authenticated against a verified device identity. A malicious active relay could attempt impersonation; do not use this test build for sensitive traffic.
- Tunnel frames are flooded through the mesh with a TTL, not routed through an optimized path table. Large transfers or many clients may perform poorly.
- The gateway phone must have working mobile data and keep CampMesh open. Its screen stays awake while gateway mode is active; charging is recommended.
- The CampMesh app process is excluded from the client VPN to prevent a tunnel loop. Test with Chrome or another app outside CampMesh.
- Android hotspot mode relies on the user enabling the system hotspot in Android settings. CampMesh cannot silently toggle tethering on ordinary third-party app privileges.
- Firebase and LiveKit configuration/deployment were not changed.
