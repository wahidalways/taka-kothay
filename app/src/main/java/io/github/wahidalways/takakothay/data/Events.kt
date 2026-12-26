package io.github.wahidalways.takakothay.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.first

/** The event called [name], made when there's none yet (R55). */
suspend fun AppDb.makeEvent(name: String): Long = withTransaction {
    dao().events().first().firstOrNull { it.name.equals(name, ignoreCase = true) }?.id ?: dao().insertEvent(EventRow(name = name))
}

/** Takes an event away and gives the entries it had, for [bringBack]. The entries themselves stay. */
suspend fun AppDb.removeEvent(event: EventRow): List<Long> = withTransaction {
    dao().entriesInEvent(event.id).also { dao().takeOutAll(event.id); dao().deleteEvent(event.id) }
}

suspend fun AppDb.bringBack(event: EventRow, entries: List<Long>) = withTransaction {
    dao().insertEvent(event)
    dao().putInEvent(entries.toSet(), event.id)
}
