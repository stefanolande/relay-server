package org.thehellnet.network

import java.net.{Inet4Address, Inet6Address, InetAddress}
import scala.util.Try

/** Allowed audio sources: a comma-separated list of IPs and/or CIDR ranges, e.g. `203.0.113.7, 10.0.0.0/8,
  * 2001:db8::/32`. An empty list allows every source.
  */
final case class Allowlist(nets: List[Allowlist.Net]) {

  def isEmpty: Boolean = nets.isEmpty

  def allows(ip: InetAddress): Boolean = {
    // `::ffff:a.b.c.d` (seen on dual-stack sockets) is matched as the IPv4 address.
    val canonical = Allowlist.canonical(ip)
    nets.isEmpty || nets.exists(_.contains(canonical))
  }

  override def toString: String =
    if (nets.isEmpty) "any" else nets.map(n => s"${n.addr.getHostAddress}/${n.prefix}").mkString(",")
}

object Allowlist {

  final case class Net(addr: InetAddress, prefix: Int) {
    def contains(ip: InetAddress): Boolean = {
      val a = addr.getAddress
      val b = ip.getAddress
      a.length == b.length && masked(a, prefix) == masked(b, prefix)
    }
  }

  val empty: Allowlist = Allowlist(Nil)

  private val Ipv4Literal = """\d{1,3}(\.\d{1,3}){3}""".r

  def parse(spec: String): Either[String, Allowlist] =
    spec
      .split(',')
      .map(_.trim)
      .filter(_.nonEmpty)
      .toList
      .foldLeft[Either[String, List[Net]]](Right(Nil)) { (acc, item) =>
        acc.flatMap(nets => parseNet(item).map(nets :+ _))
      }
      .map(Allowlist(_))

  private def parseNet(item: String): Either[String, Net] = {
    val (ip, prefix) = item.split("/", 2) match {
      case Array(ip, p) => (ip.trim, Some(p.trim))
      case Array(ip)    => (ip.trim, None)
    }
    for {
      addr <- parseLiteral(ip).toRight(s"invalid IP address \"$ip\"")
      max = if (addr.isInstanceOf[Inet4Address]) 32 else 128
      len <- prefix match {
        case None    => Right(max)
        case Some(p) => p.toIntOption.filter(n => n >= 0 && n <= max).toRight(s"invalid prefix length in \"$item\"")
      }
    } yield Net(addr, len)
  }

  /** Parses an IP literal only: never a host name, so no DNS lookup can happen. */
  private def parseLiteral(s: String): Option[InetAddress] =
    if (Ipv4Literal.matches(s) || (s.contains(':') && s.forall(c => Character.digit(c, 16) >= 0 || c == ':' || c == '.')))
      Try(InetAddress.getByName(s)).toOption.map(canonical)
    else None

  private[network] def canonical(ip: InetAddress): InetAddress = ip match {
    case v6: Inet6Address =>
      val b = v6.getAddress
      val mapped = b.take(10).forall(_ == 0) && b(10) == 0xff.toByte && b(11) == 0xff.toByte
      if (mapped) InetAddress.getByAddress(b.drop(12)) else v6
    case other => other
  }

  private def masked(bytes: Array[Byte], prefix: Int): BigInt = {
    val bits = bytes.length * 8
    if (prefix == 0) BigInt(0) else BigInt(1, bytes) >> (bits - prefix)
  }
}
