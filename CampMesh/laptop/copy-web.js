// Copies the tools page and its files from the Android app so both share one codebase.
const fs = require('fs');
const path = require('path');
const src = path.join(__dirname, '..', 'app', 'src', 'main', 'assets');
const dest = path.join(__dirname, 'web');
fs.rmSync(dest, { recursive: true, force: true });
fs.cpSync(src, dest, { recursive: true });
console.log('Copied tools page to', dest);
