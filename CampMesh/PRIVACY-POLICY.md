# CampMesh — Privacy Notice

**Version:** 1.5.4  
**Effective date:** 13 December 2026  
**Product credit:** Built by Afolabi Aamir aka PrinceDev, CEO & Founder, Nexa Innovation Company — **QUANTUM LEAP**.

## 1. Scope
This notice describes data handling visible in the CampMesh 1.5.4 source package. Actual processing depends on which features are used and whether the CampMesh operator has configured Firebase, LiveKit and other services. A distributor may provide additional notices for their deployment.

## 2. Information processed
- **Location:** the app can request location for prayer/Qibla calculations. If a user explicitly shares group location, coordinates, accuracy and an update time can be written to the configured Firebase Cloud Firestore group. A last-known location is also cached locally.
- **Microphone and audio:** microphone access is used when the user starts voice-related features. Voice notes may be stored in the configured Firestore group. Live group audio is transmitted through the configured LiveKit service.
- **Account and group information:** when Firebase is configured and used, authentication identifiers, group membership and group-related content may be processed by the configured Firebase project.
- **Messages:** private and group messages may be stored in Firestore when cloud chat is used. Nearby messages may be transmitted between connected devices.
- **Device-local information:** settings, saved notes, expenses, game records and other feature data may be kept in app/browser storage.
- **Network data:** internet-sharing and nearby connection features necessarily exchange network information with participating devices. Do not treat experimental gateway functionality as a hardened commercial VPN.

## 3. Why information is used
Information is used to provide the feature the user selects: calculate local information, discover/connect nearby devices, enable group communication, share a location when requested, or provide voice and other app functions.

## 4. Service providers and recipients
Cloud features use the Firebase project and LiveKit endpoint configured by the CampMesh operator. Those providers process information under their own service terms and privacy documentation. Nearby information is shared with devices participating in the relevant CampMesh connection or group. The source package does not identify a single central CampMesh data controller or provide a public privacy contact. The person or organisation distributing the build should identify the responsible operator to users.

## 5. Storage and retention
Some information remains in local app/browser storage until cleared or the app is removed. Cloud records may remain in the operator's Firebase project according to its configuration and retention practices. Uninstalling the app or clearing local storage does not automatically delete cloud records. This source does not implement a complete self-service account/data deletion workflow. Contact the build operator to request deletion of cloud information.

## 6. User choices and controls
Users can deny or revoke location, microphone and nearby-device permissions in device settings. Do not enable group location sharing unless you intend to share your location with the group. Sign out on shared devices. Do not place passwords, payment details, identity documents or other highly sensitive information in messages or Camp Brain notes.

## 7. Security limitations
The source includes security controls, but this project has not undergone an independent security audit. Do not assume every peer-to-peer, cloud or gateway path provides end-to-end encryption or protection against all attacks. The experimental Windows phone-internet tunnel is not marked production-ready in this release.

## 8. Children and shared environments
CampMesh may be used in schools, camps and other shared environments. A school, camp or organiser should obtain any required parent/guardian permissions, explain location/audio features, supervise use where appropriate and provide a contact for privacy questions.

## 9. Changes and contact
This notice may be updated as features and backend services change. The source package does not contain a verified public privacy email or support URL. Users should contact the organisation or individual that supplied their installation and ask who operates its Firebase/LiveKit services and handles privacy requests.

## 10. Important note
This is a product privacy notice based on the current source code, not legal advice and not a certification of compliance with any particular privacy law. Before public distribution, the CampMesh operator should complete a legal/privacy review, identify the data controller, publish contact details, set retention periods and verify Firebase security rules and service-provider settings.
