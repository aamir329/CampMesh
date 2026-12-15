// CampMesh Firebase WEB app configuration. These values identify the public Firebase app.
// Firebase web config values are not service-account credentials.
window.FIREBASE_CONFIG = {
  apiKey: 'AIzaSyA41H3I54ixHObpJaq1wIRUIwiK5toDBcc',
  authDomain: 'campmesh-ef853.firebaseapp.com',
  projectId: 'campmesh-ef853',
  storageBucket: 'campmesh-ef853.firebasestorage.app',
  messagingSenderId: '624582217001',
  appId: '1:624582217001:web:d270f48ae0ee14d0bd3b38'
};

// Set this only after deploying the CampMesh LiveKit token API over HTTPS.
// The LiveKit Project URL (wss://...) is a different value and is configured
// on the token server as LIVEKIT_URL, not in this client-side object.
window.CAMPMESH_CONFIG = {
  livekitTokenUrl: 'https://campmesh-voice-server.onrender.com/api/livekit/token'
};
