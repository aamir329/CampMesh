# CampMesh 1.5.1 build status

## Updated in this source package
- Refreshed four games with more mature, realistic-inspired 2D/2.5D presentation: Metro Run, Flight Operations, Street Racing and Football Challenge.
- Both Android and Windows desktop use the shared HTML game interface.
- Version updated to 1.5.1.
- Existing combined GitHub Actions workflow retained for Android debug APK and Windows portable build artifacts.
- User selected both USB and same-Wi-Fi as desired Windows/Android transport options. This is a requirement, not proof that the Windows VPN transports are implemented.

## Still outstanding
- Windows VPN/TUN client, privileged routing service, and Windows-to-Android USB/LAN transport are NOT implemented.
- Android gateway and multi-hop relay remain experimental and require physical-device testing.
- Firebase configuration remains placeholder; LiveKit token service still needs credentials and deployment.
- No Android APK or Windows EXE was built in this environment. GitHub Actions must be run after pushing the source.
- Games are improved canvas-based 2D/2.5D experiences, not full 3D AAA games.

## Validation performed
- Shared HTML inline JavaScript syntax check passed.
- Electron main process and LiveKit server JavaScript syntax checks passed.
- Desktop package JSON parsed successfully.
- Android manifest XML parsed successfully.
- ZIP archive integrity check performed after packaging.
