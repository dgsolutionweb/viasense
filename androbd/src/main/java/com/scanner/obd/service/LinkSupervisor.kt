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

    val attemptLabel: String get() = "$attempts/$maxAttempts"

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

    /** Ends the link and returns the delay before retrying, or null when no retry is due. */
    fun onLost(id: Int): Long? {
        if (!isCurrent(id)) return null
        close()
        if (attempts >= maxAttempts) return null
        attempts++
        return 3_000L * attempts
    }

    private companion object {
        const val NONE = 0
    }
}
