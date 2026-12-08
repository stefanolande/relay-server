package org.thehellnet

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

class ConfigTest extends AnyWordSpec with Matchers {

  private val ok = ServiceConf(
    Web("localhost", 8080),
    RelayServer("0.0.0.0", "", 64123, 40000, "", 100, 8192, 10, 1, 15, 1, Security("k", "s", "p"))
  )

  "validate" should {
    "accept the defaults" in {
      ok.validate.isRight shouldBe true
    }

    "reject out-of-range ports" in {
      ok.copy(web = ok.web.copy(port = 0)).validate.left.toOption.get should include("WEB_PORT")
      ok.copy(relayServer = ok.relayServer.copy(clientsPort = 70000)).validate.left.toOption.get should include("CLIENTS_PORT")
      ok.copy(relayServer = ok.relayServer.copy(audioPort = -1)).validate.left.toOption.get should include("AUDIO_PORT")
    }

    "require the secrets" in {
      ok.copy(relayServer = ok.relayServer.copy(security = Security("", "", ""))).validate.left.toOption.get should include(
        "ENCRYPTION_KEY is required"
      )
    }
  }
}
