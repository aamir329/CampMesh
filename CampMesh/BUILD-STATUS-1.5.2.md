# CampMesh 1.5.2 security review and build status

## Desktop application
- Hardened Electron navigation: only the bundled local app page is allowed inside the window.
- New windows/popups are denied; safe external HTTPS, mailto, tel and sms links are handed to the operating system.
- Kept context isolation, sandboxing, disabled Node integration, and web security enabled.
- Permission requests are restricted to the app page and its declared needs.

## Android WebView bridge
- Replaced the legacy `addJavascriptInterface` bridge with AndroidX WebKit `addWebMessageListener`.
- Moved bundled assets to `WebViewAssetLoader` on the fixed appassets origin.
- Bridge messages are accepted only from the main frame and the exact bundled app origin.
- Disabled file/content access and file-URL cross-origin access; blocked unexpected navigation.
- WebView microphone permission remains audio-only; geolocation prompts are restricted to the bundled app origin.

## Security review findings and remaining limitations
- The Windows Electron app is a desktop shell, not a Windows VPN client. Windows TUN/Wintun, privileged routing service, and phone-to-laptop USB/LAN transport are not included.
- Android gateway/mesh crypto and relay remain experimental and require real-device security review and load tests. The existing ECDH exchange is not authenticated to a verified device identity; do not use this for sensitive traffic.
- Firebase client config and LiveKit endpoint remain placeholders. The new invitation rules must be deployed, and trusted invite records must be issued for users; LiveKit server authorization still needs deployment and multi-account tests.
- The shared HTML app uses dynamic HTML templates. User-controlled values must continue to be escaped before insertion; this static review is not a full XSS audit.
- Static inspection found and fixed a group self-enrolment access-control weakness by requiring trusted invitations. Rules have not yet been exercised in the Firebase Emulator Suite.
- Dependencies need automated vulnerability scanning and lockfile pinning before a production release.
- No signed installer, code signing, Android release APK, or Windows EXE was produced here.

## Validation performed
- JavaScript syntax checks, JSON parsing, Android manifest XML parsing, and ZIP integrity checks.
- Static inspection of Electron window settings and Android WebView bridge/navigation restrictions.
- No native Android Gradle build or Windows packaging run in this environment; use the GitHub Actions workflows and inspect their actual results before treating either binary as build-verified.
