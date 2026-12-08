package org.thehellnet.network.socket

import cats.effect.IO
import cats.syntax.all.*

import java.net.{DatagramPacket, DatagramSocket, SocketTimeoutException}

class SocketConnection(socket: DatagramSocket, packetSize: Int) {

  // A blocking receive can't be cancelled, so it waits at most this long and is retried through IO: the fibers can
  // then be cancelled between attempts, and a fatal error elsewhere (e.g. the HTTP port in use) ends the process.
  socket.setSoTimeout(SocketConnection.ReceiveTimeoutMillis)

  /** Receives one datagram. The buffer has one spare byte, so an oversize datagram shows up as `getLength > packetSize`
    * instead of being silently truncated.
    */
  def receive(): IO[DatagramPacket] = {
    val buffer = new Array[Byte](packetSize + 1)
    val packet = new DatagramPacket(buffer, buffer.length)
    IO.blocking(socket.receive(packet))
      .as(Option(packet))
      .recover { case _: SocketTimeoutException => None }
      .flatMap {
        case Some(p) => IO.pure(p)
        case None    => IO.cede >> receive()
      }
  }

  def isOversize(packet: DatagramPacket): Boolean = packet.getLength > packetSize

  def send(datagramPacket: DatagramPacket): IO[Unit] =
    IO.blocking(socket.send(datagramPacket))
}

object SocketConnection {
  val ReceiveTimeoutMillis: Int = 500
}
