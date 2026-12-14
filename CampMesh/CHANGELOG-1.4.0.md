# CampMesh 1.4.0 — in-progress source update

## Added in this source update
- Android internet gateway can request either an existing Wi-Fi internet network or a cellular/mobile-data network.
- The Internet Sharing screen now includes a source selector: SIM mobile data or Existing Wi-Fi.
- Gateway status messages identify the selected source and report when that network is unavailable or lost.
- Android app version advanced to 1.4.0.

## Not yet implemented
- A Windows VPN/tunnel client.
- A Windows-to-Android gateway transport and pairing protocol. The existing Nearby Connections transport is Android-only; an Electron desktop app cannot join it directly.
- Wi-Fi upstream selection has not yet been validated across Android manufacturers or physical devices.
- Large-scale mesh load balancing, gateway failover, and a verified 20–30-device capacity.

This is an incremental source update, not a claim that all CampMesh internet-sharing goals are complete.
