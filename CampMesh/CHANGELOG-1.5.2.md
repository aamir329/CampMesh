# CampMesh 1.5.2

- Security hardening for Electron navigation, popup handling, permissions and renderer isolation.
- Android WebView now uses AndroidX WebKit origin-restricted message bridge and WebViewAssetLoader rather than legacy JavaScript interface exposure.
- Restricted WebView navigation, local file access and media permission handling.
- Added explicit security review and outstanding-risk status.

- Firestore group membership now requires a trusted, unexpired invitation tied to the authenticated Firebase UID.
- Added invitation setup instructions and stricter member, direct-message and voice-note field validation.
- GitHub build now runs a high/critical npm audit gate and fails if build artifacts are missing.
- Updated the desktop runtime to a currently supported Electron release.
