# CampMesh Cloud Setup — Firebase + LiveKit

This guide is for Firebase project `campmesh-ef853` and the CampMesh 1.5.4 source.

## Firebase web configuration

The public Firebase web-app configuration has been inserted into:
`app/src/main/assets/firebase-config.js`.
These web config values identify the app; they are not a Firebase Admin service-account key.

In Firebase Console, verify:
1. Authentication → Sign-in method → enable Email/Password.
2. Firestore Database → create the database.
3. Firestore Rules → publish the contents of `firebase/firestore.rules`.
4. Project settings → Your apps → confirm the Web app config matches `firebase-config.js`.

Important: the current Firestore rules prevent users from creating their own group invitations. An administrator/backend process must create invitation documents for the intended member UID before that user can join. Do not weaken the rules to `allow read, write: if true`.

## Find the correct LiveKit URL

In LiveKit Cloud, open the CampMesh project → Project Settings (or the project overview/settings page) → copy **Project URL**. It should begin with `wss://`.

Do NOT use the SIP URL. SIP is for telephony integrations; CampMesh's LiveKit room client needs the WebSocket Project URL.

The LiveKit Project URL is configured on the token server as `LIVEKIT_URL`.
The API key is configured on the token server as `LIVEKIT_API_KEY`.
The API secret is configured on the token server as `LIVEKIT_API_SECRET` and must remain private.

## Firebase Admin service account (server only)

1. Firebase Console → Project settings → Service accounts.
2. Choose Generate new private key and download the JSON.
3. Do not upload it to GitHub, put it in the Android app, or send it in chat.
4. Add its contents as a private secret in the hosting provider, or mount it as a secret file and set `GOOGLE_APPLICATION_CREDENTIALS` to that file path.

## Deploy the token API

The `server/` folder is a Node.js 20+ Express service. Deploy it as a persistent Node web service or Docker service on a host that supports environment variables and outbound access to Firebase and LiveKit.
Set these environment variables in the host's private settings:
- `PORT` (host-provided port, commonly 8080)
- `FIREBASE_PROJECT_ID=campmesh-ef853`
- `GOOGLE_APPLICATION_CREDENTIALS` (path to the private service-account JSON file, if using a mounted file)
- `LIVEKIT_URL` (the `wss://` Project URL, not SIP)
- `LIVEKIT_API_KEY` (the LiveKit API key)
- `LIVEKIT_API_SECRET` (private LiveKit API secret)

Deploy from the `server/` directory. The service health check is `GET /health`.
After deployment, copy its HTTPS base URL, for example `https://campmesh-voice.example.com`, and set:
`window.CAMPMESH_CONFIG.livekitTokenUrl = 'https://YOUR_HOST/api/livekit/token'`
in `app/src/main/assets/firebase-config.js`.

Do not set the token URL to the LiveKit Project URL. They are two different endpoints:
- LiveKit Project URL: `wss://...` — media room connection.
- CampMesh token API URL: `https://.../api/livekit/token` — authenticates Firebase users and issues short-lived LiveKit room tokens.

## Required before public release

- Confirm the deployed Firestore rules with the Firebase Rules simulator.
- Configure Firebase authorized domains if using browser-based OAuth redirects.
- Add an admin-controlled group invitation workflow; do not let clients self-issue invitations.
- Verify token API membership checks and rate limiting.
- Confirm the host uses HTTPS and has no public access to secrets or service-account files.
- Test sign-up, sign-in, group membership, direct messages and multi-device LiveKit audio with two or more real devices.
- Review Firebase billing limits and LiveKit plan limits before inviting a large group.

## Current status

Firebase web configuration is filled in. Firebase console products/rules still need to be enabled/published by the project owner. LiveKit Project URL is still missing. The token API is not deployed, so group live talk will not connect until those steps are completed.
