## User documentation

- `USER-GUIDE.md` — getting started and troubleshooting.
- `PRIVACY-POLICY.md` — source-based privacy notice.
- `ACCEPTABLE-USE-POLICY.md` — community and network-sharing rules.
- The app displays a first-launch guide and privacy centre; reopen it using **Guide & Privacy** in the footer.

# CampMesh 1.5.2 — Start Here

This ZIP contains the CampMesh 1.4.0 project source folder for both platforms:

- `app/` — Android application (Kotlin + shared web assets)
- `laptop/` — Windows desktop application (Electron)
- `.github/workflows/` — GitHub Actions workflows for APK and Windows builds
- `server/` — LiveKit token API and deployment templates (Firebase/LiveKit setup still required)
- `firebase/` — Firestore rules

## Important: will SIM data work on the laptop?

**Yes, the laptop can use the SIM phone's internet through ordinary Android tethering:**

1. On the SIM phone, turn on Mobile Data.
2. Enable Android Wi-Fi Hotspot, or connect the phone to the laptop with USB and enable Android USB tethering.
3. Connect the laptop to that hotspot (or use the USB tether connection).
4. The laptop's normal internet connection will then use the phone's SIM data. This is Android's built-in tethering, not the CampMesh VPN tunnel.

**The CampMesh hotspot-OFF VPN gateway is currently Android-phone-to-Android-phone only.** It creates an Android `VpnService` on the receiving phone. The Windows Electron app does not yet include a Windows VPN/tunnel client or a Windows-to-Android gateway transport, so it will not receive hotspot-OFF CampMesh gateway internet directly. Do not expect the Windows app to get internet merely by opening CampMesh on the laptop.

## Build the Android app with GitHub (using your phone)

1. Download and extract `CampMesh-1.5.2-Security-Hardened-Source.zip`.
2. In GitHub, create a new repository, for example `CampMesh`.
3. Upload the **contents of the `CampMesh` folder**, including `.github`, `app`, `laptop`, `server`, `firebase`, and the root Gradle/README files. Do not upload only the ZIP file into the repository; extract it first.
4. Commit the files to the repository's main branch.
5. Open the repository's **Actions** tab. If GitHub asks, enable Actions.
6. Select **CampMesh protected builds (Android + Windows)**, choose **Run workflow**, and run it on the main branch. A push to the repository also triggers the workflow.
7. When the workflow finishes successfully, open that run, scroll to **Artifacts**, and download `CampMesh-debug-apk`.
8. Extract the downloaded artifact ZIP and install the APK on your Android phone. If Android blocks installation, allow your browser/file manager to install unknown apps for this one installation.
9. For VPN sharing tests, install the same APK on two Android phones and follow `VPN-TESTING.md`.

The APK workflow builds a **debug APK**. It is suitable for testing, not a Play Store release.

## Build the Windows app online (no CMD needed)

The repository already includes `.github/workflows/build-desktop.yml`. After uploading the extracted project contents to a GitHub repository:

1. Open the repository on GitHub and select **Actions**.
2. Select **CampMesh protected builds (Android + Windows)**.
3. Choose **Run workflow** (or push a commit to trigger it).
4. Wait for the Windows runner to finish.
5. Open the successful run and download the `CampMesh-windows` artifact. It contains the portable Windows `.exe`.

The workflow uses a GitHub-hosted Windows machine. You do not need CMD on your own laptop. This builds the current Electron desktop app; it does not add Windows VPN functionality.

## Run the Windows app using Command Prompt

On the Windows laptop:

1. Install Node.js 20 LTS from the official Node.js website. Restart Command Prompt after installation.
2. Extract the same project ZIP to a simple path, for example `C:\CampMesh`.
3. Open Command Prompt and run:

```bat
cd /d C:\CampMesh\laptop
npm install
npm run start
```

This starts the CampMesh desktop app. To create a portable Windows `.exe`, run:

```bat
npm run dist
```

The portable `.exe` is created under `C:\CampMesh\laptop\dist\`.

## Windows internet connection

To give the laptop internet from the SIM phone, use Android Wi-Fi Hotspot or USB tethering as described above. The Windows app's `npm install` command needs internet access to download Electron dependencies. Once dependencies are installed, `npm run start` opens the desktop app locally.

## 1.4.0 additions and what is not finished / tested

- Android gateway now has a source selector for existing Wi-Fi or SIM mobile data. The Wi-Fi selection is an early implementation and is not yet validated on physical phones.
- The hotspot-OFF VPN gateway is an early Android networking implementation. It has not been validated on real phones or under load; treat it as experimental.
- The ECDH exchange in this version is not authenticated against a verified device identity. Do not use it for sensitive traffic.
- No Windows VPN client or Windows-to-Android gateway transport is included yet.
- Firebase web configuration is still a placeholder until you configure your own Firebase project.
- LiveKit group voice requires a deployed server and configured token endpoint.
- The Android GitHub workflow and Windows CMD instructions are provided, but you must run them in your GitHub account / Windows laptop. A successful build is only confirmed when the workflow or local build completes without errors.

More than 10 phones is a design target, not a verified capacity. The current 12-TCP-stream cap is not a phone-count limit or guarantee.

See `README.md`, `VPN-TESTING.md`, `BUILD-STATUS-1.4.0.md`, and `CHANGELOG-1.4.0.md` for more detail.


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


## Version 1.5.3 creator credit and Windows VPN status

This update displays the requested creator credit: **Built by Afolabi Aamir aka PrinceDev — CEO & Founder, Nexa Innovation Company — Quantum Leap.**

This is a source update, not a completed Windows VPN release. Wi-Fi pairing, Android hotspot fallback, the Windows Wintun tunnel, and the authenticated phone-to-laptop SOCKS5 gateway still need implementation and real-device validation. The existing desktop app is not yet able to route Windows system traffic through the phone with the hotspot off. See `BUILD-STATUS-1.5.3.md`.


## Cloud services setup

See `CLOUD-SETUP-FIREBASE-LIVEKIT.md` for the Firebase configuration already filled in and the remaining LiveKit/token-server deployment steps.
