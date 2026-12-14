# CampMesh 1.2.0 — source changes

## Added / improved

- Nearby group messages now use a structured message format and an eight-hop relay limit to reduce uncontrolled forwarding loops.
- The on-device relay cache now retains up to 150 group messages and sends cached messages to newly connected nearby phones.
- Added one-to-one offline private messages to a selected connected camper. Private packets are sent to that one Nearby endpoint and are not included in group relay forwarding.
- Added an Android voice-command bridge using Android's on-device speech recognizer. Commands are processed locally and can open CampMesh sections or submit a question to the local Camp Brain notes search.
- Added voice commands for Prayer, Qibla, Adhkar, SOS, Quran, Camp Brain, Expenses, Camp Help, Moments, games, nearby chat and Wi-Fi QR tools.
- The voice feature refuses to use an online recognizer when an on-device recognizer is unavailable. It requires Android 12+ and an installed offline recognition service/language pack.
- Bounded the incoming push-to-talk audio queue so playback lag cannot grow without limit.
- Restricted WebView navigation so external websites open outside the app instead of receiving the native JavaScript bridge.
- Updated app version metadata to 1.2.0.

## Intentionally left for later

- Firebase project credentials and Firestore deployment were not changed.
- LiveKit token API deployment, public DNS, TLS, TURN and server secrets were not configured or launched.
- No APK or Windows installer was built, launched or device-tested in this pass.
- Phone-to-phone SIM-data/VPN gateway forwarding is not implemented. The existing Wi-Fi QR page remains a helper for a hotspot that the user enables in Android settings.
- Windows keeps the shared CampMesh tools page; Android-only Nearby Connections and on-device Android speech features are not available in the Windows app.

This is a source-code update, not a claim that deployment or device testing has been completed.
