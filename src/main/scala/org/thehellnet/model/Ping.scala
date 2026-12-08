package org.thehellnet.model

import java.security.MessageDigest
import java.nio.charset.StandardCharsets.UTF_8
import java.util.UUID
import scala.util.Try

/** Decrypted ping message: `secret|uuid|epochSeconds`. */
final case class Ping(secret: String, identifier: UUID, timestamp: Long) {

  /** Valid if the secret matches and the timestamp is within `maxSkewSecs` of `nowSecs`, in either direction.
    *
    * The original check was `timestamp - now < 15`, which accepts any timestamp in the past, so a captured ping could be
    * replayed forever.
    */
  def isValid(expectedSecret: String, nowSecs: Long, maxSkewSecs: Long): Boolean = {
    val diff = Try(Math.subtractExact(timestamp, nowSecs)).toOption
    MessageDigest.isEqual(secret.getBytes(UTF_8), expectedSecret.getBytes(UTF_8)) &&
    diff.exists(d => d > -maxSkewSecs && d < maxSkewSecs)
  }
}

object Ping {

  private val CanonicalUuid = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}".r

  def parse(text: String): Option[Ping] =
    text.split("\\|", -1).toList match {
      case secret :: uuid :: ts :: _ =>
        for {
          // Only the canonical 8-4-4-4-12 form: UUID.fromString also accepts shortened groups.
          identifier <- Option(uuid.trim).filter(CanonicalUuid.matches).map(UUID.fromString)
          timestamp  <- ts.trim.toLongOption
        } yield Ping(secret, identifier, timestamp)
      case _ => None
    }
}
