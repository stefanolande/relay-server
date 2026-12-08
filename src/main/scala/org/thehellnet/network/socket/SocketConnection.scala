package org.thehellnet.network.socket

import cats.effect.IO

import java.net.{DatagramPacket, DatagramSocket}

class SocketConnection(socket: DatagramSocket, packetSize: Int) {

  /** Receives one datagram. The buffer has one spare byte, so an oversize datagram shows up as `getLength > packetSize`
    * instead of being silently truncated.
    */
  def receive(): IO[DatagramPacket] = {
    val buffer = new Array[Byte](packetSize + 1)
    val packet = new DatagramPacket(buffer, buffer.length)
    IO.blocking(socket.receive(packet)).as(packet)
  }

  def isOversize(packet: DatagramPacket): Boolean = packet.getLength > packetSize

  def send(datagramPacket: DatagramPacket): IO[Unit] =
    IO.blocking(socket.send(datagramPacket))
}
