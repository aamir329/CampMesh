# CampMesh 1.5.4 — User Guide

**Built by Afolabi Aamir aka PrinceDev**  
CEO & Founder, Nexa Innovation Company  
**QUANTUM LEAP**

## Welcome
CampMesh is a developing camp companion that brings together practical camp tools, nearby communication, group features, saved information and games. Available features depend on device compatibility, permissions and service configuration.

## First launch
1. Read the in-app Welcome, How to use, Privacy and Safety sections.
2. Grant only the permissions needed for features you choose.
3. Check that your device has the required Wi-Fi, Bluetooth and internet connection for the feature you are opening.
4. If a cloud feature reports that it is not configured, contact the person who supplied your CampMesh build.

## Main features
- **Home and camp tools:** use the navigation tabs to explore the available tools.
- **Prayer and Qibla:** location can improve local calculations. Confirm prayer times with your local mosque. Compass accuracy varies by device.
- **Adhkar:** use the counter to keep track of recitations.
- **Nearby chat:** follow the in-app prompts and grant Nearby Devices/Bluetooth permissions when requested. Range and reliability depend on the devices and surroundings.
- **Group, private messages, voice notes and live talk:** these online features require the operator's Firebase and LiveKit configuration and a working internet connection.
- **Camp Brain:** this is a local search over notes you teach it; it is not a general-purpose AI assistant.
- **Games, expenses and moments:** use these tools for personal or group activities. Check whether information is stored locally or synced before using a shared device.

## Internet sharing — important status
The Android source includes an experimental peer internet gateway and VPN components. This release does **not** establish that the full Windows Wintun-to-Android route, QR-based laptop pairing, Wi-Fi transport or phone-hotspot fallback works end-to-end. Treat those functions as under development until a tested release explicitly marks them available. Do not rely on them for emergency or essential connectivity.

## Permissions explained
| Permission | Why it may be needed |
|---|---|
| Location | Prayer/Qibla calculations and optional group location sharing |
| Microphone | Voice commands, voice notes and live talk |
| Nearby devices, Bluetooth and Wi-Fi | Discovering and communicating with nearby CampMesh devices |
| VPN consent | A user-started VPN feature; Android shows a system approval prompt |

You can revoke permissions in system settings. Some features will stop working if a required permission is denied.

## Troubleshooting
- **Nearby device not found:** keep devices close, enable Wi-Fi/Bluetooth, check Nearby Devices permission and restart discovery.
- **Cloud sign-in/group feature unavailable:** Firebase configuration may be missing or internet access may be unavailable.
- **Live talk unavailable:** the LiveKit endpoint and token service must be configured by the operator.
- **Location or compass inaccurate:** enable device location, move outdoors if possible and calibrate the compass. Confirm important prayer times locally.
- **Battery or heat concerns:** stop active discovery, voice or sharing sessions when not needed.

## Support and feedback
This source package does not include a verified public support email or help-desk endpoint. Contact the person or organisation that provided your CampMesh installation.

---

*CampMesh 1.5.4 — User Guide. Features and screens may change between builds.*
