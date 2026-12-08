package org.thehellnet.network

import cats.effect.IO
import org.thehellnet.model.AudioData
import org.thehellnet.network.socket.SocketConnection

import java.net.InetSocketAddress
import java.util

/** An audio datagram and where it came from. `oversize` means it was larger than UDP_PACKET_SIZE. */
final case class AudioPacket(data: AudioData, source: InetSocketAddress, oversize: Boolean)

class AudioChannel(socketConnection: SocketConnection) {

  def receive(): IO[AudioPacket] =
    for {
      packet <- socketConnection.receive()
      bytes = util.Arrays.copyOfRange(packet.getData, 0, packet.getLength)
      source = new InetSocketAddress(packet.getAddress, packet.getPort)
    } yield AudioPacket(AudioData(bytes), source, socketConnection.isOversize(packet))
}
