package org.thehellnet.model

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

import java.net.InetSocketAddress
import java.time.Instant
import java.util.UUID

class ClientRegistryTest extends AnyWordSpec with Matchers {

  private def key(ip: String, id: Int) = ClientKey(new InetSocketAddress(ip, 5000), new UUID(0, id.toLong))
  private def at(s: Long)               = Instant.ofEpochSecond(s)

  "register" should {
    "register, refresh and expire clients" in {
      val (r1, a) = ClientRegistry.empty(10, 100).register(key("10.0.0.1", 1), at(100))
      a shouldBe Registration.New
      val (r2, b) = r1.register(key("10.0.0.1", 1), at(105))
      b shouldBe Registration.Refreshed
      val (r3, c) = r2.register(key("10.0.0.1", 2), at(105))
      withClue("other identifier on same address: ")(c shouldBe Registration.New)
      val (r4, _) = r3.register(key("10.0.0.2", 1), at(100))
      r4.size shouldBe 3

      val (r5, expired) = r4.expire(at(110))
      expired shouldBe List(key("10.0.0.2", 1))
      r5.size shouldBe 2
      r5.expire(at(115))._1.size shouldBe 0
    }

    "refuse new clients when full, but keep refreshing existing ones" in {
      val r0      = ClientRegistry.empty(10, 2)
      val (r1, _) = r0.register(key("10.0.0.1", 1), at(1))
      val (r2, _) = r1.register(key("10.0.0.2", 1), at(1))
      val (r3, c) = r2.register(key("10.0.0.3", 1), at(1))
      c shouldBe Registration.Full
      r3.size shouldBe 2
      val (r4, a) = r3.register(key("10.0.0.1", 1), at(2))
      a shouldBe Registration.Refreshed
      val (r5, _) = r4.expire(at(11))
      r5.size shouldBe 1
      r5.register(key("10.0.0.3", 1), at(11))._2 shouldBe Registration.New
    }
  }
}
