package org.thehellnet
import org.thehellnet.network.Allowlist
import pureconfig.*
import pureconfig.generic.derivation.default.*

case class Web(url: String, port: Int)

case class RelayServer(
    udpBind: String,
    audioBind: String,
    clientsPort: Int,
    audioPort: Int,
    audioAllowedSources: String,
    maxClients: Int,
    udpPacketSize: Int,
    clientTTL: Int,
    clientExpirationCheck: Int,
    pingMaxSkew: Int,
    sseInterval: Int,
    security: Security
) {

  /** AUDIO_BIND defaults to UDP_BIND. */
  def effectiveAudioBind: String = if (audioBind.trim.isEmpty) udpBind else audioBind.trim
}

case class Security(
    encryptionKey: String,
    encryptionSalt: String,
    pingSecret: String
)

case class ServiceConf(
    web: Web,
    relayServer: RelayServer
) derives ConfigReader {

  /** Checks the values and parses the audio allowlist. */
  def validate: Either[String, Allowlist] = {
    val r = relayServer
    val s = r.security
    val allowlist = Allowlist.parse(r.audioAllowedSources).left.map(e => s"AUDIO_ALLOWED_SOURCES: $e")
    val errors = List(
      Option.when(s.encryptionKey.isEmpty)("ENCRYPTION_KEY is required"),
      Option.when(s.encryptionSalt.isEmpty)("ENCRYPTION_SALT is required"),
      Option.when(s.pingSecret.isEmpty)("PING_SECRET is required"),
      Option.when(!validPort(web.port))("WEB_PORT must be between 1 and 65535"),
      Option.when(!validPort(r.clientsPort))("CLIENTS_PORT must be between 1 and 65535"),
      Option.when(!validPort(r.audioPort))("AUDIO_PORT must be between 1 and 65535"),
      Option.when(r.udpPacketSize <= 0 || r.udpPacketSize > 65535)("UDP_PACKET_SIZE must be between 1 and 65535"),
      Option.when(r.maxClients <= 0)("MAX_CLIENTS must be > 0"),
      Option.when(r.clientTTL <= 0)("CLIENT_TTL must be > 0"),
      Option.when(r.pingMaxSkew <= 0)("PING_MAX_SKEW must be > 0"),
      Option.when(r.clientExpirationCheck <= 0 || r.sseInterval <= 0)("CLIENT_EXPIRATION_CHECK and SSE_INTERVAL must be > 0"),
      allowlist.left.toOption
    ).flatten
    if (errors.isEmpty) allowlist else Left(errors.mkString("; "))
  }

  private def validPort(p: Int): Boolean = p >= 1 && p <= 65535

  /** Loggable summary. Secrets are intentionally left out. */
  def summary(allowlist: Allowlist): String = {
    val r = relayServer
    s"web=${web.url}:${web.port} udp_bind=${r.udpBind} audio_bind=${r.effectiveAudioBind} " +
      s"clients_port=${r.clientsPort} audio_port=${r.audioPort} audio_allowed_sources=$allowlist " +
      s"max_clients=${r.maxClients} udp_packet_size=${r.udpPacketSize} client_ttl=${r.clientTTL}s " +
      s"expiration_check=${r.clientExpirationCheck}s ping_max_skew=${r.pingMaxSkew}s sse_interval=${r.sseInterval}s"
  }
}
