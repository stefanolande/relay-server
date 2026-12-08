package org.thehellnet

import cats.effect.*
import cats.syntax.all.*
import org.http4s.dsl.io.*
import org.http4s.blaze.server.BlazeServerBuilder
import org.http4s.server.Router
import org.http4s.{HttpApp, HttpRoutes, StaticFile}
import org.thehellnet.model.ClientRegistry
import org.thehellnet.network.socket.SocketConnection
import org.thehellnet.network.{Allowlist, AudioChannel, RadioClientChannel}
import org.thehellnet.routes.Routes
import org.thehellnet.service.{ClientRegistrationService, CryptoService, RelayService}
import org.typelevel.log4cats.StructuredLogger
import org.typelevel.log4cats.slf4j.Slf4jLogger
import pureconfig.*

import java.net.{DatagramSocket, InetSocketAddress}

object Relay extends IOApp {

  private val logger: StructuredLogger[IO] = Slf4jLogger.getLogger

  private val version: String = Option(getClass.getPackage.getImplementationVersion).getOrElse("dev")

  override def run(args: List[String]): IO[ExitCode] =
    loadConfig.flatMap {
      case Left(error) =>
        IO.consoleForIO.errorln(s"configuration error: $error").as(ExitCode(2))
      case Right((config, allowlist)) =>
        relay(config, allowlist)
          .as(ExitCode.Success)
          .handleErrorWith { t =>
            // A fatal error exits non-zero, so systemd / Docker restart policies kick in.
            logger.error(t)(s"fatal: ${t.getMessage}").as(ExitCode.Error)
          }
    }

  private def loadConfig: IO[Either[String, (ServiceConf, Allowlist)]] = IO {
    ConfigSource.default.load[ServiceConf] match {
      case Left(error)   => Left(error.prettyPrint())
      case Right(config) => config.validate.map(config -> _)
    }
  }

  private def bindUdp(host: String, port: Int): Resource[IO, DatagramSocket] =
    Resource.fromAutoCloseable(
      IO(new DatagramSocket(new InetSocketAddress(host, port)))
        .adaptError(e => new RuntimeException(s"binding UDP $host:$port: ${e.getMessage}", e))
    )

  private def relay(config: ServiceConf, allowlist: Allowlist): IO[Unit] = {
    val rs = config.relayServer
    val sockets = for {
      clientsSocket <- bindUdp(rs.udpBind, rs.clientsPort)
      audioSocket   <- bindUdp(rs.effectiveAudioBind, rs.audioPort)
    } yield (clientsSocket, audioSocket)

    // Secrets are never logged.
    logger.info(s"starting relay-server $version (${config.summary(allowlist)})") >>
      logger
        .warn("AUDIO_ALLOWED_SOURCES is not set: audio from ANY address will be relayed to all listeners")
        .whenA(allowlist.isEmpty) >>
      sockets.use { case (clientsSocket, audioSocket) =>
        val clientSocketConnection = new SocketConnection(clientsSocket, rs.udpPacketSize)
        val radioSocketConnection  = new SocketConnection(audioSocket, rs.udpPacketSize)

        val cryptoService      = new CryptoService(rs.security.encryptionKey, rs.security.encryptionSalt)
        val audioChannel       = new AudioChannel(radioSocketConnection)
        val radioClientChannel = new RadioClientChannel(clientSocketConnection, cryptoService)

        for {
          registryR <- Ref.of[IO, ClientRegistry](ClientRegistry.empty(rs.clientTTL.toLong, rs.maxClients))
          clientRegistrationService = new ClientRegistrationService(
            radioClientChannel,
            registryR,
            rs.clientExpirationCheck,
            rs.security.pingSecret,
            rs.pingMaxSkew
          )
          relayService = new RelayService(audioChannel, radioClientChannel, registryR, allowlist, rs.udpPacketSize)
          routes       = new Routes(clientRegistrationService, rs.sseInterval)
          _ <- logger.info(s"listening: clients udp/${rs.clientsPort} audio udp/${rs.audioPort} http ${config.web.url}:${config.web.port}")
          _ <- (
            clientRegistrationService.clientsRegistrationLogic,
            relayService.forwardPackets,
            webServer(routes, config.web.url, config.web.port)
          ).parTupled
        } yield ()
      }
  }

  // Only the status page is served, from the jar (the old server exposed the whole static/ directory, which was
  // missing from the Docker image anyway).
  private val indexRoute: HttpRoutes[IO] = HttpRoutes.of[IO] {
    case req @ GET -> Root =>
      StaticFile.fromResource[IO]("/static/index.html", Some(req)).getOrElseF(NotFound())
  }

  private def webServer(routes: Routes, host: String, port: Int): IO[Nothing] = {

    def httpApp: HttpApp[IO] =
      Router(
        "api" -> routes.routes,
        "/"   -> indexRoute
      ).orNotFound

    BlazeServerBuilder[IO]
      .bindHttp(port, host)
      .withHttpApp(httpApp)
      .resource
      .useForever
  }
}
