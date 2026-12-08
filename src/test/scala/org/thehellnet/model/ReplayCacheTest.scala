package org.thehellnet.model

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

class ReplayCacheTest extends AnyWordSpec with Matchers {

  "checkAndInsert" should {
    "reject replays until the nonce expires" in {
      val n  = Nonce(Array.fill[Byte](12)(7))
      val c0 = ReplayCache(15L)
      val (c1, fresh1) = c0.checkAndInsert(n, 1000)
      fresh1 shouldBe true
      c1.checkAndInsert(n, 1000)._2 shouldBe false
      withClue("still inside 2 x skew: ")(c1.checkAndInsert(n, 1029)._2 shouldBe false)
      val (c2, fresh2) = c1.checkAndInsert(Nonce(Array.fill[Byte](12)(8)), 1001)
      fresh2 shouldBe true
      c2.prune(1029).seen.size shouldBe 2
      withClue("first nonce expired at 1030: ")(c2.prune(1030).seen.size shouldBe 1)
      withClue("an expired nonce is forgotten: ")(c2.checkAndInsert(n, 1030)._2 shouldBe true)
    }
  }
}
