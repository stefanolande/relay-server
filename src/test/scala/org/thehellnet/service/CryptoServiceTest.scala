package org.thehellnet.service

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import org.thehellnet.model.Nonce

import java.nio.charset.StandardCharsets.UTF_8
import javax.crypto.Cipher
import javax.crypto.spec.{GCMParameterSpec, SecretKeySpec}

class CryptoServiceTest extends AnyWordSpec with Matchers {

  private val secret = "43g5szJ8"
  private val salt   = "2GHh5T3v"
  private val plain  = "test|51ba91bf-6b44-470f-9639-afb6687e34a5|1650029970"

  // A valid ping in the old zero-IV CBC format: must be refused.
  private val legacy = Array[Byte](-76, -76, -11, 87, -114, -93, -114, -40, 114, -15, -40, 127, 113, -120, 91, -45, -45, -40, -114, 5, -66, 41,
    -48, 85, -125, -69, -64, 82, 39, 11, 8, 74, -71, 80, 74, -97, -108, 110, 114, -21, -86, 20, -37, 118, 28, -120, -44, 99, -66, 21, 21, -37,
    103, -110, -78, -1, -114, 110, 22, 8, 98, -13, -83, -54)

  // Cross-language vector shared with relay-server-rs (src/crypto.rs) and the iOS PingCryptoTests.
  private val v2Nonce = Array.tabulate[Byte](12)(_.toByte)
  private val v2VectorHex =
    "02000102030405060708090a0bf6867dc34a355a11821be0bf0e6d0ce3be0b63ddc3144bf7db0dc31bd2bcbcdb4927637aa7ef6e64dafdced473409166c6de89c044c1373dca7e15fd3bc58c959a708a24"

  private def hex(s: String): Array[Byte] = s.grouped(2).map(Integer.parseInt(_, 16).toByte).toArray

  "decrypt" should {
    "decrypt the reference v2 message" in {
      new CryptoService(secret, salt).decrypt(hex(v2VectorHex)) shouldBe Some((plain, Nonce(v2Nonce)))
    }

    "produce the shared vector when encrypting" in {
      val key    = new SecretKeySpec(CryptoService.v2Key(CryptoService.masterKey(secret, salt)), "AES")
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, v2Nonce))
      cipher.updateAAD(CryptoService.Aad)
      val wire = Array(CryptoService.Version) ++ v2Nonce ++ cipher.doFinal(plain.getBytes(UTF_8))
      wire.map(b => f"${b & 0xff}%02x").mkString shouldBe v2VectorHex
    }

    "refuse legacy zero-IV CBC pings" in {
      new CryptoService(secret, salt).decrypt(legacy) shouldBe None
    }

    "refuse a tampered message" in {
      val crypto = new CryptoService(secret, salt)
      val good   = hex(v2VectorHex)
      for (i <- List(0, 1, 13, good.length - 1)) {
        val bad = good.clone()
        bad(i) = (bad(i) ^ 1).toByte
        withClue(s"byte $i flipped: ")(crypto.decrypt(bad) shouldBe None)
      }
      new CryptoService("other", salt).decrypt(good) shouldBe None
    }

    "refuse short input" in {
      val crypto = new CryptoService("k", "s")
      crypto.decrypt(Array[Byte](1, 2, 3)) shouldBe None
      crypto.decrypt(Array.emptyByteArray) shouldBe None
      crypto.decrypt(Array.fill[Byte](28)(CryptoService.Version)) shouldBe None
    }
  }
}
