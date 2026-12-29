package com.scanner.obd.service

/**
 * Decides which adapter link is the live one and when to retry it.
 *
 * Tearing a link down also reports OFFLINE, asynchronously and more than once. Those late reports
 * must not be taken for a drop of the link opened next, or the app disconnects itself in a loop.
 */
class LinkSupervisor(private val maxAttempts: Int = 3) {
    private var lastId = 0
    private var currentId = NONE
    private var attempts = 0

    val attemptLabel: String get() = if (attempts > maxAttempts) "$attempts" else "$attempts/$maxAttempts"

    /** Start a new link; reports from any earlier one are ignored from now on. */
    fun open(): Int {
        currentId = ++lastId
        return currentId
    }

    fun close() {
        currentId = NONE
    }

    fun isCurrent(id: Int): Boolean = id == currentId

    fun resetAttempts() {
        attempts = 0
    }

    fun onConnected(id: Int): Boolean {
        if (!isCurrent(id)) return false
        attempts = 0
        return true
    }

    /**
     * Ends the link and returns the delay before retrying, or null when no retry is due.
     * With [persistent] it never gives up, only slows down: the car may be off for a while.
     */
    fun onLost(id: Int, persistent: Boolean = false): Long? {
        if (!isCurrent(id)) return null
        close()
        if (attempts >= maxAttempts && !persistent) return null
        attempts++
        return if (attempts > maxAttempts) SLOW_RETRY_MS else 3_000L * attempts
    }

    private companion object {
        const val NONE = 0
        const val SLOW_RETRY_MS = 30_000L
    }
}
