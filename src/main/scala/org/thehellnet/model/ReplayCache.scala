package org.thehellnet.model

/** Rejects v2 pings whose nonce was already seen, so a captured ping cannot be replayed (for example from another
  * address) while its timestamp is still inside `PING_MAX_SKEW`.
  *
  * A ping is valid for `maxSkew` either side of its timestamp, so a nonce is remembered for `2 * maxSkew` seconds.
  */
final case class ReplayCache(seen: Map[Nonce, Long], memorySecs: Long) {

  /** Records `nonce` and returns `true` if it is fresh, `false` if it is a replay (or the cache is full of unexpired
    * nonces).
    */
  def checkAndInsert(nonce: Nonce, nowSecs: Long): (ReplayCache, Boolean) =
    if (seen.get(nonce).exists(_ > nowSecs)) (this, false)
    else {
      val base = if (seen.size >= ReplayCache.MaxEntries) prune(nowSecs) else this
      if (base.seen.size >= ReplayCache.MaxEntries) (base, false)
      else (base.copy(seen = base.seen.updated(nonce, nowSecs + memorySecs)), true)
    }

  /** Drops expired nonces. */
  def prune(nowSecs: Long): ReplayCache = copy(seen = seen.filter { case (_, expires) => expires > nowSecs })
}

object ReplayCache {

  /** At 1 ping/s per listener and a 30 s memory this is far above any real load; past it new pings are refused rather
    * than growing memory.
    */
  val MaxEntries = 65536

  def apply(maxSkewSecs: Long): ReplayCache = ReplayCache(Map.empty, maxSkewSecs * 2)
}
