package org.thehellnet.service

import org.thehellnet.model.Nonce

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets.UTF_8
import java.util
import javax.crypto.spec.{GCMParameterSpec, PBEKeySpec, SecretKeySpec}
import javax.crypto.{Cipher, Mac, SecretKeyFactory}
import scala.util.Try

/** Ping decryption, wire-compatible with relay-server-rs and the current Radioware iOS app.
  *
  * Wire format: `0x02 | nonce (12) | AES-256-GCM ciphertext | tag (16)`, random nonce per ping, AAD `radioware-ping-v2`.
  * The master key is PBKDF2-HMAC-SHA256(`ENCRYPTION_KEY`, `ENCRYPTION_SALT`, 65 536 rounds, 256 bit) and the GCM key is
  * `HMAC-SHA256(master, "radioware-ping-v2 aes-gcm key")`. The tag rejects any tampered or forged ping.
  *
  * The original zero-IV AES-CBC format (no integrity check) is no longer accepted.
  */
class CryptoService(encryptionKey: String, salt: String) {
  import CryptoService.*

  // Derived once: the old code ran PBKDF2 (65 536 rounds) for every incoming datagram.
  private val gcmKey = new SecretKeySpec(v2Key(masterKey(encryptionKey, salt)), "AES")

  /** Decrypts a ping. Returns the plaintext and the nonce, or `None` if the ping is malformed or fails authentication. */
  def decrypt(message: Array[Byte]): Option[(String, Nonce)] =
    if (message.length < 1 + NonceLength + TagLength || message(0) != Version) None
    else
      Try {
        val nonce  = util.Arrays.copyOfRange(message, 1, 1 + NonceLength)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, gcmKey, new GCMParameterSpec(TagLength * 8, nonce))
        cipher.updateAAD(Aad)
        // Java expects the tag appended to the ciphertext, which is exactly the rest of the datagram.
        val plain = cipher.doFinal(message, 1 + NonceLength, message.length - 1 - NonceLength)
        (UTF_8.newDecoder().decode(ByteBuffer.wrap(plain)).toString, Nonce(nonce))
      }.toOption
}

object CryptoService {
  val Pbkdf2Rounds: Int   = 65536
  val Version: Byte       = 0x02
  val NonceLength: Int    = 12
  val TagLength: Int      = 16
  val Aad: Array[Byte]    = "radioware-ping-v2".getBytes(UTF_8)
  val KeyInfo: Array[Byte] = "radioware-ping-v2 aes-gcm key".getBytes(UTF_8)

  def masterKey(password: String, salt: String): Array[Byte] = {
    val keyFactory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    keyFactory.generateSecret(new PBEKeySpec(password.toCharArray, salt.getBytes(UTF_8), Pbkdf2Rounds, 256)).getEncoded
  }

  def v2Key(master: Array[Byte]): Array[Byte] = {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(new SecretKeySpec(master, "HmacSHA256"))
    mac.doFinal(KeyInfo)
  }
}
