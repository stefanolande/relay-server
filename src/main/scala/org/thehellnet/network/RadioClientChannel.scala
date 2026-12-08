package org.thehellnet.network

import cats.effect.IO
import org.thehellnet.model.{AudioData, Nonce, Ping}
import org.thehellnet.network.socket.SocketConnection
import org.thehellnet.service.CryptoService
import org.typelevel.log4cats.StructuredLogger
import org.typelevel.log4cats.slf4j.Slf4jLogger

import java.net.{DatagramPacket, InetSocketAddress}
import java.util

/** A ping that decrypted and parsed; it still has to be validated. */
final case class ReceivedPing(ping: Ping, nonce: Nonce, from: InetSocketAddress)

class RadioClientChannel(socketConnection: SocketConnection, crypto: CryptoService) {

  private val logger: StructuredLogger[IO] = Slf4jLogger.getLogger

  def receive(): IO[Option[ReceivedPing]] =
    socketConnection.receive().flatMap { packet =>
      val from = new InetSocketAddress(packet.getAddress, packet.getPort)
      if (socketConnection.isOversize(packet)) logger.debug(s"ping from $from: packet too large, ignored").as(None)
      else {
        val bytes = util.Arrays.copyOfRange(packet.getData, 0, packet.getLength)
        crypto.decrypt(bytes) match {
          case None => logger.debug(s"ping from $from: cannot decrypt, ignored").as(None)
          case Some((plain, nonce)) =>
            Ping.parse(plain) match {
              case None       => logger.debug(s"ping from $from: malformed, ignored").as(None)
              case Some(ping) => IO.pure(Some(ReceivedPing(ping, nonce, from)))
            }
        }
      }
    }

  /** Sends audio from the clients socket, so it traverses the NAT mapping the ping opened. A failing destination is
    * logged and skipped: it must not stop the relay for everyone else.
    */
  def forward(audioData: AudioData, destination: InetSocketAddress): IO[Unit] =
    IO(new DatagramPacket(audioData.payload, audioData.payload.length, destination))
      .flatMap(socketConnection.send)
      .handleErrorWith(t => logger.debug(s"forward to $destination failed: ${t.getMessage}"))
}
