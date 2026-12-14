# CampMesh LiveKit voice service

This replaces the old all-to-all WebRTC mesh with a LiveKit SFU. Each phone publishes one microphone track to the SFU; the SFU distributes audio to the other participants. This is substantially more scalable than a full mesh and provides TURN relay support when configured with a public hostname and TLS certificate.

## Required infrastructure

- A Linux VPS with a public IPv4 address and UDP ports available.
- A DNS hostname such as `voice.example.com` pointing to the VPS.
- A valid TLS certificate for the LiveKit TURN hostname. Install it in `certs/` and configure LiveKit to use the certificate/key paths supported by your LiveKit server release. If your chosen LiveKit release requires a separate TURN proxy, deploy coturn and set its credentials/URLs in the client token response instead.
- A Firebase service-account JSON for the token API. Keep it on the server only.
- LiveKit API key and a long random secret.

## Configure and deploy

1. Copy `.env.example` to `.env` and fill in every value. `LIVEKIT_URL` must be the public `wss://` URL reachable by phones.
2. Put the Firebase Admin service-account JSON at `firebase-service-account.json` (or adjust the Compose secret path). Never commit it.
3. Render `livekit.yaml.template` into `livekit.yaml`, replacing `${LIVEKIT_API_KEY}`, `${LIVEKIT_API_SECRET}` and `${LIVEKIT_DOMAIN}` with the same values used by `.env`. Do not commit the rendered secret-bearing file.
4. Install a reverse proxy for the token API at `https://YOUR_API_HOST`, forwarding `/api/livekit/token` to port 8080. Use HTTPS. Configure a separate reverse proxy for `wss://voice.example.com` to forward WebSocket traffic to LiveKit port 7880. The TURN certificate/key paths in `livekit.yaml` must exist in `certs/fullchain.pem` and `certs/privkey.pem`.
5. Run `docker compose up -d --build`.
6. Set `window.CAMPMESH_CONFIG.livekitTokenUrl` in the app's `firebase-config.js` to the public HTTPS token endpoint.
7. Rebuild the Android and Windows apps and test with two devices on different networks.

The token API verifies the Firebase ID token and checks that the user is already a member of the requested Firestore group before issuing a short-lived room token. Do not expose the LiveKit API secret to clients.

## Firewall

Open TCP 7880/7881, UDP 3478, TCP 5349, and the UDP media range 50000-60000. Adjust the media range consistently in your VPS firewall and LiveKit configuration. Use a real TLS certificate for secure WebSocket/TURN TLS. The TLS certificate must match the TURN domain; the LiveKit WSS hostname also needs a trusted certificate at the reverse proxy.

## Security

- Restrict who can create Firebase groups and join codes in production; the current app's join-by-code flow is not organizer approval.
- Add monitoring, backups, quotas, abuse reporting and rate limits before a public deployment.
- Keep `.env`, `firebase-service-account.json`, rendered `livekit.yaml`, private keys and certificates out of Git.
