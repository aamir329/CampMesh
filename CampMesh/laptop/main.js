const { app, BrowserWindow, shell } = require('electron');
const path = require('path');
const { pathToFileURL } = require('url');

const LOCAL_APP = path.join(__dirname, 'web', 'index.html');
const LOCAL_APP_URL = pathToFileURL(LOCAL_APP).href;

function isAllowedExternalUrl(rawUrl) {
  try {
    const url = new URL(rawUrl);
    return url.protocol === 'https:' || url.protocol === 'mailto:' || url.protocol === 'tel:' || url.protocol === 'sms:';
  } catch (_) {
    return false;
  }
}

function createWindow() {
  const win = new BrowserWindow({
    width: 1280,
    height: 860,
    minWidth: 900,
    minHeight: 650,
    title: 'CampMesh | Built by PrinceDev',
    backgroundColor: '#000000',
    autoHideMenuBar: true,
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      webSecurity: true,
      allowRunningInsecureContent: false,
      webviewTag: false
    }
  });

  // The desktop UI is a bundled local page. Never let remote content replace it.
  win.webContents.on('will-navigate', (event, targetUrl) => {
    if (targetUrl !== LOCAL_APP_URL) event.preventDefault();
  });
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (isAllowedExternalUrl(url)) shell.openExternal(url).catch(() => {});
    return { action: 'deny' };
  });
  win.webContents.on('will-attach-webview', event => event.preventDefault());

  win.webContents.session.setPermissionRequestHandler((wc, permission, callback) => {
    const requestingUrl = wc.getURL();
    const isLocalApp = requestingUrl.startsWith('file://') && requestingUrl.endsWith('/web/index.html');
    callback(isLocalApp && ['geolocation', 'notifications', 'media'].includes(permission));
  });

  win.loadFile(LOCAL_APP);
}

app.whenReady().then(createWindow);
app.on('window-all-closed', () => app.quit());
