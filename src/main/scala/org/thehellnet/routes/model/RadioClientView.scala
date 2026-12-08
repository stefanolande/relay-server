package org.thehellnet.routes.model

import org.thehellnet.model.ClientRegistry

import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

case class RadioClientView(ip: String, port: Int, lastSeen: String)

case class RadioClientsView(clients: List[RadioClientView])

object RadioClientsView {

  private val Iso8601Millis = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

  /** `{"clients":[{"ip":"1.2.3.4","port":5000,"lastSeen":"2026-01-01T00:00:00.000Z"}]}`, like the Rust relay. */
  def fromModel(registry: ClientRegistry): RadioClientsView = {
    val list = registry.clients.toList
      .map { case (client, lastSeen) =>
        RadioClientView(client.address.getAddress.getHostAddress, client.address.getPort, Iso8601Millis.format(lastSeen))
      }
      .sortBy(c => (c.ip, c.port))
    RadioClientsView(list)
  }
}
