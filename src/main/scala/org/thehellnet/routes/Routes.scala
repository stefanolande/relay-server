package org.thehellnet.routes
import cats.effect.IO
import org.http4s.HttpRoutes
import org.thehellnet.routes.model.RadioClientsView
import org.thehellnet.service.ClientRegistrationService
import sttp.model.sse.ServerSentEvent
import sttp.tapir.server.http4s.Http4sServerInterpreter

import scala.concurrent.duration.*

class Routes(clientRegistrationService: ClientRegistrationService, sseInterval: Int) {

  import Endpoints._
  import io.circe.generic.auto._
  import io.circe.syntax._

  private val snapshot: IO[ServerSentEvent] =
    clientRegistrationService.getActiveClients.map { registry =>
      ServerSentEvent(Some(RadioClientsView.fromModel(registry).asJson.noSpaces))
    }

  // One long-lived stream that pushes an update every `sseInterval` seconds (it used to send one event and close).
  private val sseRoute: HttpRoutes[IO] =
    Http4sServerInterpreter[IO]().toRoutes(sseEndpoint.serverLogicSuccess[IO] { _ =>
      IO(
        fs2.Stream.eval(snapshot) ++ fs2.Stream.awakeEvery[IO](sseInterval.seconds).evalMap(_ => snapshot)
      )
    })

  val routes: HttpRoutes[IO] = sseRoute
}
