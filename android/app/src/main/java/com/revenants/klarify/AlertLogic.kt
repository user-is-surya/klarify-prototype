package com.revenants.klarify

/** Turns a series of board replies into new alerts and connection changes. No Android code, so it can be unit tested. */
class AlertLogic(private val offlineAfterMs: Long = 20_000) {
    private var seq = -1L
    private var uptime = 0L
    private var lastOk = -1L
    var offline = false; private set

    /** New alerts since the last reply, oldest first. */
    fun onState(s: BoardState, now: Long): List<BoardState.Entry> {
        lastOk = now
        val first = seq < 0
        if (s.uptimeMs < uptime) seq = 0  // the board restarted, so its counter did too
        uptime = s.uptimeMs
        // On first contact only an alert from the last few seconds still matters.
        val fresh = if (first) s.history.take(1).filter { s.seq > 0 && s.uptimeMs - it.atUptimeMs < 6000 }
        else s.history.take((s.seq - seq).coerceIn(0, 20).toInt())
        seq = s.seq
        return fresh.reversed()
    }

    enum class Link { LOST, BACK }

    /** Call regularly; reports each change between online and offline once. */
    fun link(now: Long): Link? {
        if (lastOk < 0) return null  // never connected: setup, not a failure
        val off = now - lastOk > offlineAfterMs
        if (off == offline) return null
        offline = off
        return if (off) Link.LOST else Link.BACK
    }

    /** Forget the board, for example after choosing another one. */
    fun reset() { seq = -1; uptime = 0; lastOk = -1; offline = false }
}

object Sleep {
    /** True if [minute] of the day is inside from..to, which may cross midnight. */
    fun active(minute: Int, from: Int, to: Int) = if (from <= to) minute in from until to else minute >= from || minute < to
}

object Repeat {
    const val EVERY_MS = 30_000L
    const val FOR_MS = 600_000L

    fun due(alert: Alert, lastShown: Long, now: Long) =
        alert.level == Level.URGENT && !alert.acked && !alert.quiet && now - alert.at < FOR_MS && now - lastShown >= EVERY_MS
}
