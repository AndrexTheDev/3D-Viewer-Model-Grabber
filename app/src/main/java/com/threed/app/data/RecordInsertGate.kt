package com.threed.app.data

import kotlinx.coroutines.sync.Mutex

/**
 * Serializes the repository's check-then-insert sequence.
 *
 * URL uniqueness is currently a logical rule rather than a Room constraint:
 * URLs can have several historical normalized representations. The lookup
 * and insert therefore need one coroutine-level critical section.
 */
internal class RecordInsertGate {
    private val mutex = Mutex()

    suspend fun <T> withLock(action: suspend () -> T): T {
        mutex.lock()
        try {
            return action()
        } finally {
            mutex.unlock()
        }
    }
}
