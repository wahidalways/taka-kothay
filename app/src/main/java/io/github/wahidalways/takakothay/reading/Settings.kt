package io.github.wahidalways.takakothay.reading

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.store by preferencesDataStore("settings")

/** The single values reading SMS needs, in DataStore (08 "Settings in DataStore"). */
class Settings(context: Context) {
    private val store = context.applicationContext.store

    private suspend fun prefs() = store.data.first()

    /** When the newest SMS read by the first import or the catch-up arrived (R4); only the catch-up moves it on. */
    suspend fun smsCaughtUpTo(): Long = prefs()[CAUGHT_UP_TO] ?: 0

    suspend fun firstImportDone(): Boolean = prefs()[FIRST_IMPORT_DONE] ?: false

    /** Setup asked for SMS once, so a refusal opens Home with the banner, not the question again (flow A2) (my call). */
    suspend fun smsAsked(): Boolean = prefs()[SMS_ASKED] ?: false

    /** The rule files whose 6 months were read, so an update's new sender gets its own 6 months (R6) (my call). */
    suspend fun sendersRead(): Set<String> = prefs()[SENDERS_READ] ?: emptySet()

    suspend fun setSmsAsked() = store.edit { it[SMS_ASKED] = true }

    suspend fun caughtUpTo(at: Long) = store.edit { it[CAUGHT_UP_TO] = maxOf(it[CAUGHT_UP_TO] ?: 0, at) }

    suspend fun firstImportDone(caughtUpTo: Long, senders: Set<String>) = store.edit {
        it[CAUGHT_UP_TO] = maxOf(it[CAUGHT_UP_TO] ?: 0, caughtUpTo)
        it[SENDERS_READ] = senders
        it[FIRST_IMPORT_DONE] = true
    }

    suspend fun sendersRead(senders: Set<String>) = store.edit { it[SENDERS_READ] = (it[SENDERS_READ] ?: emptySet()) + senders }

    private companion object {
        val CAUGHT_UP_TO = longPreferencesKey("smsCaughtUpTo")
        val FIRST_IMPORT_DONE = booleanPreferencesKey("firstImportDone")
        val SMS_ASKED = booleanPreferencesKey("smsAsked")
        val SENDERS_READ = stringSetPreferencesKey("sendersRead")
    }
}
