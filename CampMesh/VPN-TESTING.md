# CampMesh internet-sharing test

This test requires **two Android phones**. Do not start with a large group.

## A. Hotspot mode (system tethering)

1. On the SIM phone, enable mobile data.
2. Open CampMesh → **Wi-Fi QR**.
3. Tap **Open Android Hotspot Settings** and enable Android's hotspot.
4. Return to CampMesh, enter the hotspot SSID and password, and generate the QR code.
5. Scan the QR code from the second phone. Android's own tethering service supplies internet.

CampMesh does not silently switch the system hotspot on or off; Android requires the
user to control tethering from system settings.

## B. CampMesh VPN mode (hotspot stays OFF)

1. Install the same CampMesh APK on both phones.
2. On the SIM phone, turn **mobile data ON** and leave the normal hotspot OFF.
3. Open CampMesh on both phones and allow the Nearby / Bluetooth / location permissions
   requested by Android. Keep both apps open and close enough for Nearby Connections.
4. On the SIM phone, open **Wi-Fi QR → Start SIM Internet Gateway**.
5. Wait until the gateway status says Android selected the cellular data network.
6. On the second phone, open **Wi-Fi QR**. Wait for the SIM phone's gateway name to appear
   in the gateway list. Select it and tap **Connect to Selected Gateway (VPN)**.
7. Approve Android's VPN consent dialog. Android shows a VPN notification while the tunnel
   is active.
8. On the SIM phone, approve the first **Share mobile data?** request for the client device.
   The client and gateway exchange an ephemeral encryption key before carrying tunnel data.
9. On the second phone, open **Chrome or another app outside CampMesh** and visit
   `https://example.com`. CampMesh itself is excluded from the VPN so its own Nearby and
   local proxy sockets cannot loop back into the tunnel. Then try a DNS-based site and a
   normal app. For a stronger check, compare the public IP before and after connecting;
   the connected phone should appear to use the SIM phone's cellular egress.
10. Tap **Stop VPN / Gateway** when finished.

## Troubleshooting

- If no gateway appears, confirm both CampMesh apps are open, nearby permissions are
  granted, and the gateway phone has tapped **Start SIM Internet Gateway**. The gateway
  announcement is relayed through the CampMesh mesh; it may take a short time to arrive.
- If the gateway says cellular data is unavailable, turn on mobile data, confirm the SIM
  has a working data plan, and wait for Android to make the cellular network available.
- Disconnect any other VPN on the client phone before starting CampMesh VPN mode. CampMesh's own app traffic is excluded; use Chrome or another app to test the tunnel.
- Disable battery optimization for CampMesh during testing if Android suspends the gateway.
- Start with one client. Mesh flooding is bandwidth-intensive and will become less efficient
  as the number of relay devices and concurrent users increases.
- Mobile data charges apply to the SIM phone. The gateway currently blocks private/local
  destination addresses and only forwards public internet destinations.

This is an early networking implementation. The ECDH exchange is not yet authenticated
against a verified device identity, and relay flooding has not been load-tested. It has not
been tested on physical phones in this environment. Do not rely on it for emergency
communications or sensitive traffic until real-device, load, privacy and security testing
has been completed.
