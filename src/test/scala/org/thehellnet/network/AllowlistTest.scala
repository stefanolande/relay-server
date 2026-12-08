package org.thehellnet.network

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

import java.net.InetAddress

class AllowlistTest extends AnyWordSpec with Matchers {

  private def ip(s: String) = InetAddress.getByName(s)
  private def parse(s: String) = Allowlist.parse(s).toOption.get

  "Allowlist" should {
    "allow everything when empty" in {
      val a = parse(" , ")
      a.isEmpty shouldBe true
      a.allows(ip("1.2.3.4")) shouldBe true
      a.toString shouldBe "any"
    }

    "match single IPs and ranges" in {
      val a = parse("203.0.113.7, 10.0.0.0/8, 2001:db8::/32, 100.64.0.0/10")
      a.allows(ip("203.0.113.7")) shouldBe true
      a.allows(ip("203.0.113.8")) shouldBe false
      a.allows(ip("10.255.1.2")) shouldBe true
      a.allows(ip("11.0.0.1")) shouldBe false
      a.allows(ip("2001:db8:1::5")) shouldBe true
      a.allows(ip("2001:db9::1")) shouldBe false
      a.allows(ip("100.68.86.56")) shouldBe true
      a.allows(ip("100.128.0.1")) shouldBe false
    }

    "match IPv4-mapped IPv6 addresses against IPv4 rules" in {
      val mapped = InetAddress.getByAddress(Array[Byte](0, 0, 0, 0, 0, 0, 0, 0, 0, 0, -1, -1, 10, 0, 0, 1))
      parse("10.0.0.0/8").allows(mapped) shouldBe true
    }

    "treat a zero prefix as the whole address family" in {
      val a = parse("0.0.0.0/0")
      a.allows(ip("8.8.8.8")) shouldBe true
      a.allows(ip("::1")) shouldBe false
    }

    "reject bad entries" in {
      for (bad <- List("nope", "1.2.3", "10.0.0.0/33", "::/129", "1.2.3.4/x", "localhost", "example.com"))
        withClue(bad)(Allowlist.parse(bad).isLeft shouldBe true)
    }
  }
}
