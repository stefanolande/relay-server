package org.thehellnet.service

import cats.effect.{IO, Ref}
import cats.implicits.*
import org.thehellnet.model.ClientRegistry
import org.thehellnet.network.{Allowlist, AudioChannel, RadioClientChannel}
import org.typelevel.log4cats.StructuredLogger
import org.typelevel.log4cats.slf4j.Slf4jLogger

import java.net.InetSocketAddress
import scala.concurrent.duration.*

class RelayService(audioChannel: AudioChannel,
                   radioClientChannel: RadioClientChannel,
                   registryR: Ref[IO, ClientRegistry],
                   allowlist: Allowlist,
                   packetSize: Int) {

  private val logger: StructuredLogger[IO] = Slf4jLogger.getLogger

  /** Packets dropped by the allowlist since the last warning, and when that warning was logged (monotonic nanos). */
  private val rejectionsR: Ref[IO, (Long, Option[Long])] = Ref.unsafe((0L, None))

  def forwardPackets: IO[Nothing] = forwardOne.foreverM

  private def forwardOne: IO[Unit] =
    audioChannel
      .receive()
      .flatMap { packet =>
        if (!allowlist.allows(packet.source.getAddress)) recordRejection(packet.source)
        else if (packet.oversize)
          logger.warn(s"audio packet from ${packet.source} larger than UDP_PACKET_SIZE ($packetSize), dropped")
        else
          for {
            registry <- registryR.get
            destinations = registry.destinations
            _ <- destinations.traverse_(radioClientChannel.forward(packet.data, _))
            _ <- logger.debug(s"forwarded ${packet.data.payload.length} bytes from ${packet.source} to ${destinations.size} clients")
          } yield ()
      }
      .handleErrorWith(ReceiveErrors.handle("audio", logger))

  /** Counts audio packets from addresses outside AUDIO_ALLOWED_SOURCES and warns at most every 10 s, so a
    * misconfigured allowlist is visible without flooding the log during an attack.
    */
  private def recordRejection(source: InetSocketAddress): IO[Unit] =
    for {
      _   <- logger.debug(s"audio packet from $source not in AUDIO_ALLOWED_SOURCES, dropped")
      now <- IO.monotonic.map(_.toNanos)
      warnCount <- rejectionsR.modify { case (count, lastWarn) =>
        val total = count + 1
        if (lastWarn.forall(t => now - t >= 10.seconds.toNanos)) ((0L, Some(now)), Some(total))
        else ((total, lastWarn), None)
      }
      _ <- warnCount.traverse_(n =>
        logger.warn(s"dropped $n audio packet(s) from addresses not in AUDIO_ALLOWED_SOURCES (latest: $source)")
      )
    } yield ()
}

object ReceiveErrors {

  /** UDP receive errors are per-datagram (e.g. ICMP port-unreachable) and must not stop the server. The short sleep
    * avoids a hot loop if the error is persistent.
    */
  def handle(socket: String, logger: StructuredLogger[IO])(t: Throwable): IO[Unit] =
    logger.debug(s"$socket socket error: ${t.getMessage}") >> IO.sleep(10.millis)
}
