package org.thehellnet.model

import java.net.InetSocketAddress
import java.time.Instant
import java.util.UUID

/** A listener is identified by its address and the UUID in its pings. */
final case class ClientKey(address: InetSocketAddress, identifier: UUID)

enum Registration {
  case New, Refreshed

  /** The registry already holds `maxClients` listeners; the ping was ignored. */
  case Full
}

/** Registered listeners and when each was last seen. */
final case class ClientRegistry(clients: Map[ClientKey, Instant], ttlSecs: Long, maxClients: Int) {

  /** Registers or refreshes a client. Known clients are always refreshed; new ones are refused once `maxClients` are
    * registered, which bounds outgoing bandwidth.
    */
  def register(key: ClientKey, now: Instant): (ClientRegistry, Registration) =
    if (clients.contains(key)) (copy(clients = clients.updated(key, now)), Registration.Refreshed)
    else if (clients.size >= maxClients) (this, Registration.Full)
    else (copy(clients = clients.updated(key, now)), Registration.New)

  /** Drops clients not seen for `ttlSecs`; returns the new registry and the expired clients. */
  def expire(now: Instant): (ClientRegistry, List[ClientKey]) = {
    val (alive, expired) = clients.partition { case (_, lastSeen) => lastSeen.plusSeconds(ttlSecs).isAfter(now) }
    (copy(clients = alive), expired.keys.toList)
  }

  def destinations: List[InetSocketAddress] = clients.keys.map(_.address).toList

  def size: Int = clients.size
}

object ClientRegistry {
  def empty(ttlSecs: Long, maxClients: Int): ClientRegistry = ClientRegistry(Map.empty, ttlSecs, maxClients)
}
