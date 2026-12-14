const express = require('express');
const cors = require('cors');
const helmet = require('helmet');
const rateLimit = require('express-rate-limit');
const admin = require('firebase-admin');
const { AccessToken } = require('livekit-server-sdk');

const required = ['FIREBASE_PROJECT_ID', 'LIVEKIT_API_KEY', 'LIVEKIT_API_SECRET', 'LIVEKIT_URL'];
for (const key of required) if (!process.env[key]) throw new Error(`Missing required environment variable: ${key}`);

if (!admin.apps.length) {
  // Use a service-account JSON file via GOOGLE_APPLICATION_CREDENTIALS.
  // Never commit that file or copy it into the Android app.
  admin.initializeApp({ credential: admin.credential.applicationDefault(), projectId: process.env.FIREBASE_PROJECT_ID });
}
const db = admin.firestore();
const app = express();
app.disable('x-powered-by');
app.use(helmet());
app.use(cors({ origin: true, methods: ['GET', 'POST'], allowedHeaders: ['Authorization', 'Content-Type'] }));
app.use(express.json({ limit: '16kb' }));
app.use('/api/', rateLimit({ windowMs: 60_000, limit: 30, standardHeaders: 'draft-7', legacyHeaders: false }));

async function requireFirebaseUser(req, res, next) {
  try {
    const header = req.headers.authorization || '';
    const match = header.match(/^Bearer\s+(.+)$/i);
    if (!match) return res.status(401).json({ error: 'Sign-in token required.' });
    req.user = await admin.auth().verifyIdToken(match[1], true);
    next();
  } catch (_) {
    return res.status(401).json({ error: 'Your sign-in has expired. Sign in again.' });
  }
}

app.get('/health', (_req, res) => res.json({ ok: true, service: 'campmesh-voice-token' }));
app.post('/api/livekit/token', requireFirebaseUser, async (req, res) => {
  try {
    const groupCode = String(req.body.groupCode || '').trim().toUpperCase();
    const displayName = String(req.body.displayName || 'Camper').trim().slice(0, 48) || 'Camper';
    if (!/^[A-Z0-9-]{3,24}$/.test(groupCode)) return res.status(400).json({ error: 'Invalid group code.' });

    // A valid Firebase account is not enough: the caller must already be a member.
    const member = await db.doc(`groups/${groupCode}/members/${req.user.uid}`).get();
    if (!member.exists) return res.status(403).json({ error: 'Join this CampMesh group before starting live talk.' });

    const roomName = `camp-${groupCode.toLowerCase()}`;
    const token = new AccessToken(process.env.LIVEKIT_API_KEY, process.env.LIVEKIT_API_SECRET, {
      identity: req.user.uid,
      name: displayName,
      ttl: '15m'
    });
    token.addGrant({ roomJoin: true, room: roomName, canPublish: true, canSubscribe: true, canPublishData: false });
    const jwt = await token.toJwt();
    res.set('Cache-Control', 'no-store');
    return res.json({ serverUrl: process.env.LIVEKIT_URL, token: jwt, roomName });
  } catch (error) {
    console.error('LiveKit token error:', error.message);
    return res.status(500).json({ error: 'Could not create a live-talk session.' });
  }
});

const port = Number(process.env.PORT || 8080);
app.listen(port, '0.0.0.0', () => console.log(`CampMesh voice token service listening on ${port}`));
