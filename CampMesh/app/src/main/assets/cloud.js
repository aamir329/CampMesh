/*
 * CampMesh cloud: sign-in, group location (server and last known), voice notes,
 * and group live talk over the internet. Built on Firebase Auth and Cloud Firestore.
 * Firestore keeps a local copy on the device, so the group tab still shows the last known data offline.
 */
(function () {
  const BASE = 'https://www.gstatic.com/firebasejs/10.12.2/';
  const LIBS = ['firebase-app-compat.js', 'firebase-auth-compat.js', 'firebase-firestore-compat.js'];
  let ready = null, auth = null, db = null, unsubs = [], authUnsub = null, recorder = null, chunks = [];
  let live = null, locTimer = null;
  const RTC = { iceServers: [{ urls: 'stun:stun.l.google.com:19302' }] };
  const LIVE_ROOM = 'main';

  const $ = id => document.getElementById(id);
  const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const serverTime = () => firebase.firestore.FieldValue.serverTimestamp();

  function loadScript(src) {
    return new Promise((res, rej) => {
      const s = document.createElement('script');
      s.src = src; s.onload = res;
      s.onerror = () => rej(new Error('Could not load Firebase. Check the internet connection.'));
      document.head.appendChild(s);
    });
  }

  function init() {
    if (ready) return ready;
    ready = (async () => {
      const cfg = window.FIREBASE_CONFIG;
      if (!cfg || cfg.apiKey === 'PASTE_API_KEY') throw new Error('Firebase is not set up yet. Add your keys to firebase-config.js.');
      for (const f of LIBS) await loadScript(BASE + f);
      if (!firebase.apps.length) firebase.initializeApp(cfg);
      auth = firebase.auth();
      db = firebase.firestore();
      try { await db.enablePersistence({ synchronizeTabs: true }); } catch (e) { /* already enabled in another tab */ }
      return true;
    })();
    ready.catch(() => { ready = null; });
    return ready;
  }

  // ---------- sign-in ----------
  const signUpEmail = async (email, pass) => { await init(); return auth.createUserWithEmailAndPassword(email, pass); };
  const signInEmail = async (email, pass) => { await init(); return auth.signInWithEmailAndPassword(email, pass); };
  const signInAnon = async () => { await init(); return auth.signInAnonymously(); };
  const signInGoogle = async () => { await init(); return auth.signInWithPopup(new firebase.auth.GoogleAuthProvider()); };
  const signOut = async () => { await init(); return auth.signOut(); };

  // ---------- group ----------
  const groupCode = () => localStorage.getItem('cm-group') || '';
  const groupDoc = () => db.collection('groups').doc(groupCode());
  const myName = () => localStorage.getItem('cm-name') || 'Camper';

  async function joinGroup(code) {
    await init();
    const normalized = String(code || '').trim().toUpperCase();
    if (!/^[A-Z0-9-]{3,24}$/.test(normalized)) throw new Error('Group codes must be 3–24 letters, numbers or hyphens.');
    localStorage.setItem('cm-group', normalized);
    // Firestore subcollections can exist without a parent document. Avoid
    // writing the group root before membership has been established.
    await groupDoc().collection('members').doc(auth.currentUser.uid)
      .set({ name: myName(), joined: serverTime() }, { merge: true });
  }

  // ---------- location: sent to the server when online; last known is kept on the device ----------
  const getPos = () => new Promise((res, rej) =>
    navigator.geolocation.getCurrentPosition(p => res(p.coords), rej, { enableHighAccuracy: true, timeout: 15000 }));

  async function shareLocation() {
    await init();
    const c = await getPos();
    const loc = { lat: c.latitude, lng: c.longitude, acc: Math.round(c.accuracy) };
    localStorage.setItem('cm-lastloc', JSON.stringify({ ...loc, seen: Date.now() }));
    // Not awaited: when offline, Firestore queues the write and sends it when the connection returns.
    groupDoc().collection('members').doc(auth.currentUser.uid)
      .set({ name: myName(), loc, updated: serverTime() }, { merge: true });
    return loc;
  }

  function watchMembers(render) {
    return groupDoc().collection('members').onSnapshot(snap => {
      render(snap.docs.map(d => ({ uid: d.id, ...d.data() })));
    }, () => render([]));
  }

  // ---------- private one-to-one messages ----------
  // A thread is shared only by its two participants. Message documents are
  // stored under that thread and ordered by server timestamp.
  const directThreadId = (a, b) => [a, b].sort().join('__');
  const directThread = (a, b) => groupDoc().collection('direct').doc(directThreadId(a, b));

  async function openDirectThread(toUid) {
    await init();
    if (!auth.currentUser) throw new Error('Sign in first.');
    if (!groupCode()) throw new Error('Join a group first.');
    if (!toUid || toUid === auth.currentUser.uid) throw new Error('Choose another group member.');
    const me = auth.currentUser.uid;
    const ref = directThread(me, toUid);
    await ref.set({ participants: [me, toUid].sort(), updated: serverTime() }, { merge: true });
    return ref;
  }

  async function sendDirectMessage(toUid, text) {
    const body = String(text || '').trim();
    if (!body) throw new Error('Type a message first.');
    const ref = await openDirectThread(toUid);
    const me = auth.currentUser.uid;
    await ref.collection('messages').add({
      from: me, to: toUid, text: body, ts: serverTime()
    });
  }

  function watchDirectMessages(otherUid, render) {
    if (!auth || !auth.currentUser || !otherUid) return () => {};
    const ref = directThread(auth.currentUser.uid, otherUid);
    return ref.collection('messages').orderBy('ts', 'desc').limit(100).onSnapshot(
      snap => render(snap.docs.map(d => ({ id: d.id, ...d.data() })).reverse()),
      () => render([])
    );
  }

  // ---------- voice notes (short audio stored in the group, up to about 30 seconds) ----------
  async function startVoice() {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    chunks = [];
    const type = MediaRecorder.isTypeSupported('audio/webm;codecs=opus') ? 'audio/webm;codecs=opus' : '';
    recorder = new MediaRecorder(stream, type ? { mimeType: type } : {});
    recorder.ondataavailable = e => { if (e.data.size) chunks.push(e.data); };
    recorder.start();
  }

  function stopVoice() {
    return new Promise(res => {
      recorder.onstop = () => {
        recorder.stream.getTracks().forEach(t => t.stop());
        res(new Blob(chunks, { type: recorder.mimeType || 'audio/webm' }));
      };
      recorder.stop();
    });
  }

  async function sendVoice(blob) {
    await init();
    if (blob.size > 700 * 1024) throw new Error('Voice note is too long. Keep it under about 30 seconds.');
    const data = await new Promise((res, rej) => {
      const fr = new FileReader();
      fr.onload = () => res(fr.result);
      fr.onerror = () => rej(fr.error);
      fr.readAsDataURL(blob);
    });
    await groupDoc().collection('voice').add({ from: auth.currentUser.uid, name: myName(), data, ts: serverTime() });
  }

  function watchVoice(render) {
    return groupDoc().collection('voice').orderBy('ts', 'desc').limit(30).onSnapshot(snap => {
      render(snap.docs.map(d => d.data()));
    }, () => render([]));
  }

  // ---------- group live talk through a LiveKit SFU ----------
  // The SFU forwards media so each participant sends one upstream audio track,
  // rather than maintaining a full mesh of peer-to-peer connections.
  let livekitSdkPromise = null;
  const LIVEKIT_SDK = 'https://cdn.jsdelivr.net/npm/livekit-client@2.9.6/dist/livekit-client.umd.min.js';
  const LIVEKIT_TOKEN_URL = (window.CAMPMESH_CONFIG && window.CAMPMESH_CONFIG.livekitTokenUrl) || 'https://YOUR_API_HOST/api/livekit/token';

  function loadLiveKitSdk() {
    if (window.LivekitClient) return Promise.resolve(window.LivekitClient);
    if (!livekitSdkPromise) livekitSdkPromise = new Promise((resolve, reject) => {
      const script = document.createElement('script');
      script.src = LIVEKIT_SDK;
      script.onload = () => window.LivekitClient ? resolve(window.LivekitClient) : reject(new Error('LiveKit SDK did not initialize.'));
      script.onerror = () => reject(new Error('Could not load the LiveKit voice engine. Check internet access.'));
      document.head.appendChild(script);
    });
    return livekitSdkPromise;
  }

  function audioBox() {
    let box = document.getElementById('cm-audio-box');
    if (!box) {
      box = document.createElement('div');
      box.id = 'cm-audio-box';
      box.style.display = 'none';
      document.body.appendChild(box);
    }
    return box;
  }

  async function requestLiveKitToken() {
    const user = auth.currentUser;
    if (!user) throw new Error('Sign in first.');
    if (!groupCode()) throw new Error('Join a group first.');
    if (!LIVEKIT_TOKEN_URL || LIVEKIT_TOKEN_URL.includes('YOUR_API_HOST')) {
      throw new Error('LiveKit is not configured. Set livekitTokenUrl in firebase-config.js after deploying the CampMesh voice server.');
    }
    const idToken = await user.getIdToken(true);
    const response = await fetch(LIVEKIT_TOKEN_URL, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Authorization': 'Bearer ' + idToken },
      body: JSON.stringify({ groupCode: groupCode(), displayName: myName() })
    });
    const data = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(data.error || 'Could not obtain a secure live-talk token (' + response.status + ').');
    if (!data.serverUrl || !data.token) throw new Error('Voice server returned an incomplete connection response.');
    return data;
  }

  async function joinGroupTalk() {
    await init();
    if (live) return;
    const sdk = await loadLiveKitSdk();
    const credentials = await requestLiveKitToken();
    const room = new sdk.Room({
      adaptiveStream: true,
      dynacast: true,
      audioCaptureDefaults: { echoCancellation: true, noiseSuppression: true, autoGainControl: true }
    });
    live = { room, localTrack: null, muted: false };
    room.on(sdk.RoomEvent.TrackSubscribed, (track, publication, participant) => {
      if (track.kind === 'audio') {
        const element = track.attach();
        element.autoplay = true;
        element.id = 'cm-a-' + participant.identity;
        audioBox().appendChild(element);
        element.play().catch(() => {});
      }
    });
    room.on(sdk.RoomEvent.TrackUnsubscribed, track => track.detach().forEach(el => el.remove()));
    room.on(sdk.RoomEvent.ParticipantConnected, () => updateLiveTalkCount());
    room.on(sdk.RoomEvent.ParticipantDisconnected, () => updateLiveTalkCount());
    room.on(sdk.RoomEvent.Disconnected, () => { if (live && live.room === room) live = null; updateLiveTalkCount(); });
    try {
      await room.connect(credentials.serverUrl, credentials.token, { autoSubscribe: true });
      live.localTrack = await sdk.createLocalAudioTrack({
        echoCancellation: true, noiseSuppression: true, autoGainControl: true
      });
      await room.localParticipant.publishTrack(live.localTrack);
      updateLiveTalkCount();
    } catch (error) {
      try { await room.disconnect(); } catch (_) {}
      live = null;
      throw error;
    }
  }

  async function leaveGroupTalk() {
    if (!live) return;
    const current = live;
    live = null;
    try { if (current.localTrack) current.localTrack.stop(); } catch (_) {}
    try { await current.room.disconnect(); } catch (_) {}
    const box = document.getElementById('cm-audio-box');
    if (box) box.innerHTML = '';
    updateLiveTalkCount();
  }

  function setMuted(muted) {
    if (!live || !live.localTrack) return;
    live.muted = !!muted;
    if (live.muted) live.localTrack.mute().catch(() => {});
    else live.localTrack.unmute().catch(() => {});
  }

  function updateLiveTalkCount() {
    const box = document.getElementById('cl-lcount');
    if (!box) return;
    box.textContent = live ? `LiveKit SFU talk: ${live.room.remoteParticipants.size + 1} people (you included)` : 'Not in live talk.';
  }

  // ---------- the Group tab ----------
  window.cloudTab = function (el) {
    unsubs.forEach(u => { try { u(); } catch (_) {} }); unsubs = [];
    if (authUnsub) { authUnsub(); authUnsub = null; }
    clearInterval(locTimer);
    el.innerHTML = `<div class="card">
      <h3>Sign in</h3>
      <input id="cl-name" placeholder="Your name" value="${esc(localStorage.getItem('cm-name') || '')}">
      <input id="cl-email" placeholder="Email" type="email" style="margin-top:6px">
      <input id="cl-pass" placeholder="Password" type="password" style="margin-top:6px">
      <div class="row">
        <button class="btn blue" id="cl-in">Sign in</button>
        <button class="btn" id="cl-up">Create account</button>
        <button class="btn" id="cl-anon">Continue as guest</button>
        <button class="btn" id="cl-google">Google</button>
        <button class="btn" id="cl-out">Sign out</button>
      </div>
      <p id="cl-status" class="muted"></p>
    </div>
    <div class="card">
      <h3>Group</h3>
      <div class="row"><input id="cl-code" placeholder="Group code, e.g. CAMP1" value="${esc(groupCode())}" style="width:60%"><button class="btn blue" id="cl-join">Join</button></div>
      <div class="row"><button class="btn" id="cl-loc">Share my location now</button><button class="btn" id="cl-auto">Auto-share every minute</button></div>
      <div id="cl-members" class="muted"></div>
    </div>
    <div class="card">
      <h3>Private chat</h3>
      <p class="muted">Send a one-to-one message to another member of this group.</p>
      <select id="cl-dm-person" style="width:100%;background:#111;color:#fff;border:1px solid #333;border-radius:8px;padding:10px"><option value="">Choose a group member</option></select>
      <div id="cl-dm-log" style="max-height:260px;overflow:auto;margin:10px 0"></div>
      <div class="row"><input id="cl-dm-text" placeholder="Write a private message" style="flex:1;min-width:160px"><button class="btn blue" id="cl-dm-send">Send</button></div>
    </div>
    <div class="card">
      <h3>Group live talk (internet)</h3>
      <p class="muted">Shared internet group talk powered by a central SFU. Needs internet and a deployed CampMesh LiveKit voice server.</p>
      <div class="row"><button class="btn blue" id="cl-jt">Join live talk</button><button class="btn" id="cl-mute">Mute</button><button class="btn" id="cl-lt">Leave</button></div>
      <div id="cl-lcount" class="muted"></div>
    </div>
    <div class="card">
      <h3>Voice notes</h3>
      <div class="row"><button class="btn blue" id="cl-rec">Tap to record</button></div>
      <div id="cl-voice"></div>
    </div>`;

    const status = t => { $('cl-status').textContent = t; };
    const fail = e => status(e.message || 'Something went wrong.');
    const authed = () => !!(auth && auth.currentUser);
    const needGroup = () => { if (!groupCode()) { status('Join a group first.'); return false; } return true; };

    const afterAuth = async message => {
      status(message);
      if (groupCode()) await startGroupListeners();
    };
    $('cl-in').onclick = () => signInEmail($('cl-email').value.trim(), $('cl-pass').value).then(() => afterAuth('Signed in.')).catch(fail);
    $('cl-up').onclick = () => signUpEmail($('cl-email').value.trim(), $('cl-pass').value).then(() => afterAuth('Account created.')).catch(fail);
    $('cl-anon').onclick = () => signInAnon().then(() => afterAuth('Signed in as guest.')).catch(fail);
    $('cl-google').onclick = () => signInGoogle().then(() => status('Signed in with Google.')).catch(e =>
      status('Google sign-in does not work inside the Android app. Use email or guest there. ' + (e.message || '')));
    $('cl-out').onclick = () => leaveGroupTalk().then(() => signOut()).then(() => {
      unsubs.forEach(u => { try { u(); } catch (_) {} });
      unsubs = [];
      dmUnsub = null;
      status('Signed out.');
    }).catch(fail);
    $('cl-name').onchange = e => localStorage.setItem('cm-name', e.target.value.trim());

    init().then(() => {
      authUnsub = auth.onAuthStateChanged(user => {
        if (user && groupCode()) startGroupListeners();
        else {
          unsubs.forEach(u => { try { u(); } catch (_) {} });
          unsubs = [];
          dmUnsub = null;
        }
      });
    }).catch(fail);

    $('cl-join').onclick = () => {
      if (!authed()) return status('Sign in first.');
      localStorage.setItem('cm-name', $('cl-name').value.trim());
      joinGroup($('cl-code').value).then(() => startGroupListeners()).catch(fail);
    };

    const share = () => shareLocation().then(() => status('Location shared.')).catch(fail);
    $('cl-loc').onclick = () => { if (authed() && needGroup()) share(); else if (!authed()) status('Sign in first.'); };
    $('cl-auto').onclick = () => {
      if (!authed() || !needGroup()) return status('Sign in and join a group first.');
      if (locTimer) { clearInterval(locTimer); locTimer = null; return status('Auto-share stopped.'); }
      share();
      locTimer = setInterval(share, 60000);
      status('Auto-sharing every minute while this tab is open.');
    };

    const renderMembers = list => {
      if (!groupCode()) { $('cl-members').textContent = 'No group joined.'; return; }
      $('cl-members').innerHTML = list.length ? list.map(m => {
        const when = m.updated ? new Date(m.updated.toMillis ? m.updated.toMillis() : m.updated).toLocaleString() : 'waiting to send';
        const where = m.loc ? `${m.loc.lat.toFixed(5)}, ${m.loc.lng.toFixed(5)} (±${m.loc.acc} m)` : 'no location yet';
        return `<div><b>${esc(m.name || 'Camper')}</b>: ${where}<br><small>last update ${esc(when)}</small></div>`;
      }).join('<hr style="border-color:#222">') : 'No members yet.';
      const picker = $('cl-dm-person');
      if (picker) {
        const previous = picker.value;
        picker.innerHTML = '<option value="">Choose a group member</option>' +
          list.filter(m => m.uid !== (auth && auth.currentUser && auth.currentUser.uid))
            .map(m => `<option value="${esc(m.uid)}">${esc(m.name || 'Camper')}</option>`).join('');
        if (list.some(m => m.uid === previous)) picker.value = previous;
      }
    };

    let dmUnsub = null;
    const renderDM = messages => {
      const box = $('cl-dm-log');
      if (!box) return;
      box.innerHTML = messages.length ? messages.map(m => {
        const mine = auth && auth.currentUser && m.from === auth.currentUser.uid;
        const when = m.ts && m.ts.toDate ? m.ts.toDate().toLocaleTimeString() : '';
        return `<div style="margin:6px 0;text-align:${mine ? 'right' : 'left'}"><span style="display:inline-block;max-width:85%;padding:8px 10px;border-radius:10px;background:${mine ? '#123d75' : '#222'}">${esc(m.text || '')}<br><small class="muted">${mine ? 'You' : 'Member'} ${esc(when)}</small></span></div>`;
      }).join('') : '<p class="muted">No messages yet. Start the conversation.</p>';
      box.scrollTop = box.scrollHeight;
    };

    const startGroupListeners = async () => {
      if (!authed() || !groupCode()) return;
      unsubs.forEach(u => { try { u(); } catch (_) {} });
      unsubs = [];
      if (dmUnsub) { try { dmUnsub(); } catch (_) {} dmUnsub = null; }
      unsubs.push(watchMembers(renderMembers));
      unsubs.push(watchVoice(list => {
        const box = $('cl-voice');
        if (!box) return;
        box.innerHTML = list.length ? list.map(v =>
          `<div style="margin:6px 0"><small>${esc(v.name || 'Camper')}</small><audio controls preload="none" src="${v.data}" style="width:100%"></audio></div>`).join('')
          : '<p class="muted">No voice notes yet.</p>';
      }));
      status('Connected to group ' + groupCode() + '.');
    };

    $('cl-dm-person').onchange = () => {
      if (dmUnsub) { dmUnsub(); unsubs = unsubs.filter(u => u !== dmUnsub); }
      dmUnsub = null;
      $('cl-dm-log').innerHTML = '';
      const uid = $('cl-dm-person').value;
      if (uid && authed() && needGroup()) {
        openDirectThread(uid).then(() => {
          if ($('cl-dm-person') && $('cl-dm-person').value === uid) {
            dmUnsub = watchDirectMessages(uid, renderDM);
            unsubs.push(dmUnsub);
          }
        }).catch(fail);
      }
    };
    $('cl-dm-send').onclick = async () => {
      const uid = $('cl-dm-person').value;
      if (!authed() || !needGroup()) return status('Sign in and join a group first.');
      if (!uid) return status('Choose a group member first.');
      try {
        await sendDirectMessage(uid, $('cl-dm-text').value);
        $('cl-dm-text').value = '';
        status('Private message sent.');
      } catch (e) { fail(e); }
    };

    // Group live talk controls
    let muted = false;
    $('cl-jt').onclick = () => {
      if (!authed() || !needGroup()) return status('Sign in and join a group first.');
      joinGroupTalk().then(() => status('Connected to the group voice room.')).catch(fail);
    };
    $('cl-lt').onclick = () => leaveGroupTalk().then(() => status('Left live talk.'));
    $('cl-mute').onclick = () => {
      muted = !muted;
      setMuted(muted);
      $('cl-mute').textContent = muted ? 'Unmute' : 'Mute';
    };
    const countTimer = setInterval(() => {
      const box = $('cl-lcount');
      if (!box) { clearInterval(countTimer); return; }
      updateLiveTalkCount();
    }, 1500);

    // Voice notes
    $('cl-rec').onclick = async () => {
      if (!authed() || !needGroup()) return status('Sign in and join a group first.');
      try {
        if (recorder && recorder.state === 'recording') {
          $('cl-rec').textContent = 'Sending...';
          const blob = await stopVoice();
          await sendVoice(blob);
          $('cl-rec').textContent = 'Tap to record';
          status('Voice note sent.');
        } else {
          await startVoice();
          $('cl-rec').textContent = 'Recording... tap to send';
          setTimeout(() => { if (recorder && recorder.state === 'recording') $('cl-rec').click(); }, 30000);
        }
      } catch (e) { $('cl-rec').textContent = 'Tap to record'; fail(e); }
    };
  };
})();
