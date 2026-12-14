/*
 * CampMesh offline data layer.
 * Everything is saved on the phone or laptop first (IndexedDB), so it works with no internet.
 * Each change is also queued in an outbox. When a server address is set and the device is
 * online, the queue is sent to that server. Nothing is lost while offline.
 *
 * Server contract (for the backend you connect later):
 *   POST {url}/sync   header: Authorization: Bearer <token>
 *   body: { ops: [ { op: 'put'|'delete', key, store, id, data, ts } ] }
 *   respond 200 when the operations are stored.
 */
(function () {
  const DB_NAME = 'campmesh-data';
  const CFG_KEY = 'cm-sync';
  let syncing = false, timer = null;

  const dbp = new Promise((res, rej) => {
    const r = indexedDB.open(DB_NAME, 1);
    r.onupgradeneeded = () => {
      r.result.createObjectStore('records', { keyPath: 'key' });
      r.result.createObjectStore('outbox', { autoIncrement: true });
    };
    r.onsuccess = () => res(r.result);
    r.onerror = () => rej(r.error);
  });

  const getCfg = () => { try { return JSON.parse(localStorage.getItem(CFG_KEY)) || {}; } catch (e) { return {}; } };

  const write = (fn) => dbp.then(db => new Promise((res, rej) => {
    const t = db.transaction(['records', 'outbox'], 'readwrite');
    fn(t.objectStore('records'), t.objectStore('outbox'));
    t.oncomplete = () => res();
    t.onerror = () => rej(t.error);
    t.onabort = () => rej(t.error);
  }));

  const put = (store, id, data) => {
    const now = Date.now(), key = store + ':' + id;
    return write((rec, out) => {
      rec.put({ key, store, id, data, updated: now });
      out.add({ op: 'put', key, store, id, data, ts: now });
    }).then(() => { scheduleSync(); return { store, id, data }; });
  };

  const del = (store, id) => {
    const now = Date.now(), key = store + ':' + id;
    return write((rec, out) => {
      rec.delete(key);
      out.add({ op: 'delete', key, store, id, ts: now });
    }).then(() => scheduleSync());
  };

  const get = (store, id) => dbp.then(db => new Promise((res, rej) => {
    const q = db.transaction('records').objectStore('records').get(store + ':' + id);
    q.onsuccess = () => res(q.result ? q.result.data : undefined);
    q.onerror = () => rej(q.error);
  }));

  const list = (store) => dbp.then(db => new Promise((res, rej) => {
    const q = db.transaction('records').objectStore('records').getAll();
    q.onsuccess = () => res(q.result.filter(r => r.store === store).map(r => ({ id: r.id, data: r.data, updated: r.updated })));
    q.onerror = () => rej(q.error);
  }));

  const readOutbox = () => dbp.then(db => new Promise((res, rej) => {
    const t = db.transaction('outbox');
    const s = t.objectStore('outbox');
    const ks = s.getAllKeys(), vs = s.getAll();
    t.oncomplete = () => res(ks.result.map((k, i) => ({ k, v: vs.result[i] })));
    t.onerror = () => rej(t.error);
  }));

  const sync = async () => {
    const cfg = getCfg();
    if (!cfg.url) return { status: 'local-only' };
    if (!navigator.onLine) return { status: 'offline' };
    if (syncing) return { status: 'busy' };
    syncing = true;
    try {
      const items = await readOutbox();
      if (!items.length) return { status: 'up-to-date' };
      const r = await fetch(cfg.url.replace(/\/$/, '') + '/sync', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Authorization': 'Bearer ' + (cfg.token || '') },
        body: JSON.stringify({ ops: items.map(i => i.v) })
      });
      if (!r.ok) throw new Error('HTTP ' + r.status);
      await write((rec, out) => items.forEach(i => out.delete(i.k)));
      return { status: 'synced', count: items.length };
    } finally {
      syncing = false;
    }
  };

  const scheduleSync = () => {
    clearTimeout(timer);
    timer = setTimeout(() => sync().catch(() => {}), 2000);
  };

  const pending = () => readOutbox().then(items => items.length);

  window.addEventListener('online', () => sync().catch(() => {}));

  window.CMDB = {
    put, del, get, list, sync, pending,
    setServer(url, token) { localStorage.setItem(CFG_KEY, JSON.stringify({ url, token })); return sync(); },
    status() { return { online: navigator.onLine, serverSet: !!getCfg().url }; }
  };
})();
