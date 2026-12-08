package org.thehellnet.model

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

import java.util.UUID

class PingTest extends AnyWordSpec with Matchers {

  private val msg = "test|51ba91bf-6b44-470f-9639-afb6687e34a5|1650029970"

  "parse" should {
    "parse a message" in {
      Ping.parse(msg) shouldBe Some(Ping("test", UUID.fromString("51ba91bf-6b44-470f-9639-afb6687e34a5"), 1650029970L))
      Ping.parse("test|51BA91BF-6B44-470F-9639-AFB6687E34A5|1650029970").map(_.identifier) shouldBe Ping.parse(msg).map(_.identifier)
    }

    "reject malformed messages" in {
      for (bad <- List(
          "",
          "test",
          "test|51ba91bf-6b44-470f-9639-afb6687e34a5",
          "test|not-a-uuid|1650029970",
          "test|51ba91bf-6b44-470f-9639-afb6687e34a5|abc",
          "test|51ba91bf6b44470f9639afb6687e34a5xxxx|1",
          "test|1-1-1-1-1|1"
        ))
        withClue(bad)(Ping.parse(bad) shouldBe None)
    }
  }

  "isValid" should {
    "accept only timestamps within the window, in both directions" in {
      val p  = Ping.parse(msg).get
      val ts = p.timestamp
      p.isValid("test", ts, 15) shouldBe true
      p.isValid("test", ts + 14, 15) shouldBe true
      p.isValid("test", ts - 14, 15) shouldBe true
      withClue("stale ping must be rejected (replay): ")(p.isValid("test", ts + 15, 15) shouldBe false)
      withClue("stale ping must be rejected (replay): ")(p.isValid("test", ts + 100000, 15) shouldBe false)
      withClue("ping from the future must be rejected: ")(p.isValid("test", ts - 15, 15) shouldBe false)
    }

    "require the exact secret" in {
      val p = Ping.parse(msg).get
      p.isValid("tesT", p.timestamp, 15) shouldBe false
      p.isValid("test2", p.timestamp, 15) shouldBe false
      p.isValid("", p.timestamp, 15) shouldBe false
    }

    "not overflow on extreme timestamps" in {
      Ping("s", UUID.randomUUID(), Long.MinValue).isValid("s", Long.MaxValue, 15) shouldBe false
    }
  }
}
