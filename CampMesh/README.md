## User documentation

- `USER-GUIDE.md` — getting started and troubleshooting.
- `PRIVACY-POLICY.md` — source-based privacy notice.
- `ACCEPTABLE-USE-POLICY.md` — community and network-sharing rules.
- The app displays a first-launch guide and privacy centre; reopen it using **Guide & Privacy** in the footer.

# CampMesh

CampMesh is a campsite companion with an Android app and a Windows desktop app.
Both use the same web tools page; Android also includes native nearby chat and
push-to-talk features.

## Included features

- Prayer times, Qibla, adhkar, SOS, games, Quran tools, camp help and Moments.
- Android nearby group chat using Google Nearby Connections.
- Android store-and-forward relay cache: group messages are retained on the phone and forwarded to connected campers, with an eight-hop relay limit. The cache keeps the latest 150 messages.
- Android nearby private messages: select one connected camper and send a direct message that is not relayed to other devices.
- Android offline voice navigation: on Android 12+ devices with an installed on-device speech recognition service, spoken commands open app sections or ask Camp Brain questions. Speech is processed on-device; no transcript is uploaded.
- Firebase sign-in, group membership, location sharing and voice notes.
- One-to-one private messages inside a Firebase group.
- Internet group voice talk using a LiveKit SFU (deployment required).
- Camp Brain: local, extractive search over notes you teach it. Voice commands can submit questions to this local notes search. It is not a generative AI model.
- Android internet sharing: system hotspot QR mode plus an initial hotspot-off VPN gateway using a cellular socket, SOCKS5/tun2socks and nearby mesh transport.
- Windows desktop app built with Electron.

## Important limitations

- **Internet sharing is an initial implementation and needs real-device testing.** Android hotspot mode relies on the system hotspot/tethering service. Hotspot-off CampMesh VPN mode uses the Hev tun2socks engine and Nearby mesh TCP/UDP forwarding. It is not yet field-tested or optimized for high throughput.
- The Android offline Nearby chat, private direct messages and push-to-talk are native Android features. The Windows app shares the web tools, but does not include Nearby Connections or Android on-device voice recognition.
- Offline voice commands require Android 12+ and an on-device recognition service with an offline language model installed. If the device does not provide one, the app reports that limitation rather than silently sending speech to an online service.
- Internet group talk now uses LiveKit SFU client integration. The included `server/`
  folder provides the authenticated token API and self-hosted LiveKit/TURN deployment
  template. It is not operational until you deploy it on a public VPS and configure DNS,
  TLS, firewall ports, LiveKit secrets and Firebase Admin credentials.
- Firebase-backed sign-in, private chat, location sharing, voice notes and
  internet talk require your own Firebase project configuration.

## Configure Firebase

1. Create a Firebase project and register a Web app.
2. Enable the sign-in providers you want to use (Email/Password and Anonymous
   are supported by the current UI).
3. Copy all six web app configuration values into
   `app/src/main/assets/firebase-config.js`. Also set `window.CAMPMESH_CONFIG.livekitTokenUrl`
   to your deployed HTTPS token API endpoint.
4. Publish `firebase/firestore.rules` to your Firestore database.
5. Use a group code of 3–24 letters, numbers or hyphens. Treat it like an
   invitation password: anyone who knows the code and can sign in can join.
   This build does not yet provide organizer approval or expiring invitations.

Do not publish private service-account credentials or server keys in this app.
The Firebase web configuration is intended to be included in a client app;
protect the database with the Firestore rules and Firebase Authentication.

## Build Android APK

The GitHub Actions workflow is `.github/workflows/build-apk.yml`.

1. Push this folder to a GitHub repository.
2. Open the **Actions** tab and run **CampMesh protected builds (Android + Windows)**.
3. Download the `CampMesh-debug-apk` artifact from the completed workflow.

The local Android build requires Android SDK, Java 17 and Gradle 8.7:

    gradle assembleDebug

The APK is written to `app/build/outputs/apk/debug/`.

## Build Windows desktop app

The GitHub Actions workflow is `.github/workflows/build-desktop.yml`.

Local Windows build requirements: Node.js 20.

    cd laptop
    npm install
    npm run start

To package the Windows portable executable:

    npm run dist

The desktop build is written to `laptop/dist/`.


## Live group talk (SFU + TURN)

See `server/README.md`. The app now uses LiveKit rather than a full peer-to-peer mesh.
A working public voice room requires a deployed LiveKit server, reachable UDP media ports,
TURN/TLS configuration, and the authenticated token API. No API secrets belong in the app.

## Mobile data sharing / VPN (initial implementation)

CampMesh 1.3.0 adds two Android sharing paths:

- **Android hotspot mode:** use the Android Hotspot Settings shortcut, enable the system
  hotspot, then generate a Wi-Fi QR code. Android's own tethering stack shares the SIM
  connection. CampMesh does not silently toggle system hotspot settings.
- **CampMesh VPN Gateway mode (hotspot off):** the SIM phone starts a cellular gateway;
  other CampMesh phones discover it through the Nearby Connections mesh, request Android
  VPN consent, and send TCP/UDP traffic through a local SOCKS5/tun2socks client and the
  peer tunnel. The gateway owner approves each new client. Tunnel payloads use ephemeral
  ECDH-derived AES-GCM encryption and are mesh-forwarded with an eight-hop TTL.

This is an initial implementation, not a certified or field-tested networking product.
It has not been compiled or tested on physical phones in this environment. Test with two
Android phones first, keep CampMesh open on the gateway, confirm mobile data is active,
and check that Android grants VPN permission on the client. Mesh flooding is bandwidth
intensive; throughput and stability need campsite-scale testing. The ECDH key exchange is
not yet authenticated with a verified device identity, so active relay impersonation is
not fully prevented. Do not use this first build for sensitive traffic until it has passed
security and device testing.

## Windows laptop and SIM data

The Windows Electron app does not currently contain a CampMesh VPN/tunnel client. To use a phone's SIM internet on the laptop, enable the phone's normal Android Wi-Fi Hotspot or USB tethering and connect the laptop. The hotspot-off CampMesh VPN gateway currently targets Android client phones only; it does not automatically route laptop traffic.


## Version 1.4.0 status

The Android gateway now lets the user select an existing Wi-Fi network or cellular data as its upstream internet connection. This Wi-Fi path is source-implemented but still needs physical-device validation. The Electron desktop app can be built online through `.github/workflows/build-desktop.yml`; a Windows VPN client and Windows-to-Android transport are not implemented yet. Do not treat a 20–30 phone target as verified capacity. See `BUILD-STATUS-1.4.0.md`.


## CampMesh 1.5.0 additions

This source update includes four original offline mini-games: Camp Dash (endless runner), Air Patrol (plane dodger), Camp Racer (car dodger), and Goal Rush (soccer). They are available in the Games navigation. Run the **Build CampMesh Android and Windows** workflow in GitHub Actions to build both artifacts in one run.

**Windows VPN status:** the Windows desktop app is not yet a Windows VPN client. The laptop cannot use the phone gateway with its hotspot off through this build. Windows TUN adapter and phone-to-laptop transport work remain outstanding and must be implemented and tested separately.


## 1.5.2 security and failure-protection update

- Electron desktop runtime updated from unsupported Electron 31 to supported Electron 45.7.0; electron-builder updated to 26.18.1. Electron's support policy covers the latest three stable major versions.
- Desktop renderer keeps context isolation, sandboxing, disabled Node integration, web security, popup blocking, and local-page-only navigation.
- Android WebView uses a fixed appassets origin and origin-restricted WebMessage bridge instead of the legacy JavaScript interface.
- Content Security Policy blocks frames and plugins and limits script sources to the bundled app and the Firebase/LiveKit SDK CDNs used by this app.
- The combined GitHub workflow builds both artifacts and runs `npm audit --audit-level=high`; a failed build, missing artifact, or high/critical dependency advisory fails the workflow rather than being reported as success.
- Separate duplicate build workflows were removed so a push does not launch three competing build runs.

Security status: this is a static hardening pass, not a complete penetration test. The Windows VPN/TUN service and USB/LAN gateway transport remain unimplemented. Android mesh identity authentication, real-device gateway testing, Firebase rules validation, and a full XSS review remain required before production use. No APK or EXE has been built or run in this environment.


For the 1.5.2 group-access protection, deploy `firebase/firestore.rules` and follow `FIREBASE-SECURITY-SETUP.md` to invite each user by Firebase UID. Without an active invitation, group joining is intentionally denied.


## Creator credit

**Built by Afolabi Aamir aka PrinceDev**  
CEO & Founder, **Nexa Innovation Company**  
**Quantum Leap**

CampMesh is an ongoing project. The creator credit does not imply that every planned feature is complete or independently security-certified.
