# Relay

Relay Server for the Radioware project.

The Rust port ([relay-server-rs](https://github.com/stefanolande/relay-server-rs)) and this server speak the same
wire protocol and read the same environment variables, so either one works with the current Radioware iOS app and the
same `/etc/relay-server.env`.

## Configuration (environment variables)

| Variable | Default | Notes |
|---|---|---|
| `ENCRYPTION_KEY` | **required** | PBKDF2 password for the ping AES key |
| `ENCRYPTION_SALT` | **required** | PBKDF2 salt |
| `PING_SECRET` | **required** | shared secret inside the ping |
| `WEB_URL` / `WEB_PORT` | `localhost` / `8080` | HTTP bind (the Docker image sets `WEB_URL=0.0.0.0`) |
| `CLIENTS_PORT` | `64123` | UDP: pings in, audio out |
| `AUDIO_PORT` | `40000` | UDP: audio in |
| `AUDIO_ALLOWED_SOURCES` | *(empty = any)* | comma-separated IPs/CIDRs allowed to send audio, e.g. `100.64.0.0/10` |
| `UDP_BIND` | `0.0.0.0` | UDP bind address (use `::` for dual-stack IPv6) |
| `AUDIO_BIND` | *(same as `UDP_BIND`)* | bind address of the audio input socket only, e.g. `127.0.0.1` or a Tailscale IP |
| `MAX_CLIENTS` | `100` | new listeners beyond this are refused (existing ones keep refreshing) |
| `UDP_PACKET_SIZE` | `8192` | larger datagrams are dropped, not truncated |
| `CLIENT_TTL` | `10` | seconds a listener stays registered after its last ping |
| `CLIENT_EXPIRATION_CHECK` | `1` | seconds between expiry sweeps |
| `PING_MAX_SKEW` | `15` | max \|server time − ping time\| in seconds |
| `SSE_INTERVAL` | `1` | seconds between updates on `/api/clients` |
| `LOG_LEVEL` | `info` | logback level: `error`, `warn`, `info`, `debug` |

## Ping format

Listeners send `secret|uuid|epochSeconds` every second. The AES master key is
PBKDF2-HMAC-SHA256(`ENCRYPTION_KEY`, `ENCRYPTION_SALT`, 65 536 rounds, 256 bit).

`0x02 | 12-byte random nonce | AES-256-GCM ciphertext | 16-byte tag`, AAD `radioware-ping-v2`,
GCM key = HMAC-SHA256(master, `radioware-ping-v2 aes-gcm key`). Tampered pings fail the tag, and a nonce seen
in the last 2 × `PING_MAX_SKEW` seconds is rejected, so a captured ping can't be replayed from another address.
The original zero-IV AES-256-CBC ping is no longer accepted: use a Radioware iOS build with v2 pings.

## Build / run

```sh
sbt test assembly
ENCRYPTION_KEY=… ENCRYPTION_SALT=… PING_SECRET=… java -jar target/scala-3.3.4/radioware-relay-server.jar
docker build -t radioware/relay .
```

A configuration error exits with code 2, any other fatal error with code 1.


## Operations

How this is deployed and run (hosts, ports, runbooks, sanitized configs) is documented in the private
[stefanolande/radioware-infra](https://github.com/stefanolande/radioware-infra) repo.
