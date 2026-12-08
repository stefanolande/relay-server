package org.thehellnet.model

import scala.collection.immutable.ArraySeq

/** The 12-byte nonce of a v2 ping, with value equality so it can be used as a map key. */
final case class Nonce(bytes: ArraySeq[Byte])

object Nonce {
  def apply(bytes: Array[Byte]): Nonce = Nonce(ArraySeq.from(bytes))
}
