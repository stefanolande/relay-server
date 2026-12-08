package org.thehellnet.service

import cats.effect.{Clock, IO, Ref}
import cats.implicits.*
import org.thehellnet.model.{ClientKey, ClientRegistry, Registration, ReplayCache}
import org.thehellnet.network.{RadioClientChannel, ReceivedPing}
import org.typelevel.log4cats.StructuredLogger
import org.typelevel.log4cats.slf4j.Slf4jLogger

import java.time.Instant
import scala.concurrent.duration.*

class ClientRegistrationService(radioClientChannel: RadioClientChannel,
                                registryR: Ref[IO, ClientRegistry],
                                clientExpirationCheck: Int,
                                pingSecret: String,
                                pingMaxSkew: Int) {

  private val logger: StructuredLogger[IO] = Slf4jLogger.getLogger

  private val replaysR: Ref[IO, ReplayCache] = Ref.unsafe(ReplayCache(pingMaxSkew.toLong))

  def getActiveClients: IO[ClientRegistry] = registryR.get

  def clientsRegistrationLogic: IO[Nothing] =
    (expireClients.foreverM, receiveClient.foreverM).parTupled >> IO.never

  private def receiveClient: IO[Unit] =
    radioClientChannel
      .receive()
      .flatMap {
        case None       => IO.unit
        case Some(ping) => Clock[IO].realTimeInstant.flatMap(handlePing(ping, _))
      }
      .handleErrorWith(ReceiveErrors.handle("clients", logger))

  private def handlePing(received: ReceivedPing, now: Instant): IO[Unit] = {
    val from = received.from
    if (!received.ping.isValid(pingSecret, now.getEpochSecond, pingMaxSkew.toLong))
      logger.debug(s"ping from $from: wrong secret or timestamp out of window, ignored")
    else
      replaysR.modify(_.checkAndInsert(received.nonce, now.getEpochSecond)).flatMap {
        case false => logger.debug(s"ping from $from: replayed nonce, ignored")
        case true =>
          registryR.modify(_.register(ClientKey(from, received.ping.identifier), now)).flatMap {
            case Registration.New       => logger.info(s"client $from registered")
            case Registration.Refreshed => logger.debug(s"client $from refreshed")
            case Registration.Full =>
              registryR.get.flatMap(r => logger.warn(s"client $from refused: MAX_CLIENTS (${r.maxClients}) listeners already registered"))
          }
      }
  }

  private def expireClients: IO[Unit] =
    for {
      _       <- IO.sleep(clientExpirationCheck.seconds)
      now     <- Clock[IO].realTimeInstant
      expired <- registryR.modify(_.expire(now))
      _       <- expired.traverse_(c => logger.info(s"client ${c.address} expired"))
      _       <- replaysR.update(_.prune(now.getEpochSecond))
      active  <- registryR.get
      _       <- logger.debug(s"active clients: ${active.size}")
    } yield ()
}
