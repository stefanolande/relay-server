# Changelog

## 0.9.0

Brings the fixes and behaviour changes of the Rust port (relay-server-rs 0.9.0) over, so the current iOS app works with
either server.

- Pings are AES-256-GCM with a random nonce (v2 format, see README). The zero-IV CBC format is no longer accepted.
- A nonce seen in the last 2 x `PING_MAX_SKEW` seconds is rejected (replay protection).
- Ping timestamps are checked in both directions. The old check accepted any past timestamp, which allowed replays.
- The ping key is derived once at startup instead of on every packet. Secrets are compared in constant time and are no
  longer logged.
- New settings, same names as the Rust relay: `UDP_BIND`, `AUDIO_BIND`, `MAX_CLIENTS`, `AUDIO_ALLOWED_SOURCES`,
  `PING_MAX_SKEW`, `SSE_INTERVAL`, `LOG_LEVEL`; every existing setting can now be set from the environment too.
- A failing destination or a bad datagram is logged and skipped instead of stopping the relay. Fatal errors exit non-zero.
- Oversize datagrams are dropped instead of being relayed truncated.
- `/api/clients` keeps the SSE connection open and pushes an update every `SSE_INTERVAL` seconds. The JSON `ip` field has
  no leading `/`, and `lastSeen` is ISO-8601 UTC with a `Z` suffix.
- Only `index.html` is served, from the jar (it was missing from the Docker image).
- Logging works in the assembled jar again (the slf4j service registration was discarded).
- Ping UUIDs must use the canonical `8-4-4-4-12` form.
- Scala 3.3.4 LTS and sbt 1.10.7 (builds on JDK 17 and 21); Docker image on `eclipse-temurin:17-jre`, non-root.
- GitHub Actions CI.

## 0.6.0

- Build Pipeline
- Add LICENSE
- Add CHANGELOG

## 0.5.0

- Connection and Disconnection of listeners
- Control WebSocket
- Packaging

## 0.1.0

- Main logic

## 0.0.0

- Initial project files
