package io.github.wahidalways.takakothay.updates

import android.util.Log
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.data.Settings
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

private const val NEWEST = "https://api.github.com/repos/wahidalways/taka-kothay/releases/latest"
private const val MOST = 1_000_000
private val TAG = Regex("""v?(\d{1,4}(?:\.\d{1,4}){1,3})""")

/** The version a release's [tag] names, or null for anything else. */
internal fun versionIn(tag: String): String? = TAG.matchEntire(tag.trim())?.groupValues?.get(1)

/** Whether [this] version comes after [other]: 1.10 is newer than 1.9. */
internal fun String.isNewerThan(other: String): Boolean {
    val (a, b) = listOf(this, other).map { v -> v.takeWhile { it.isDigit() || it == '.' }.split('.').map { it.toIntOrNull() ?: 0 } }
    return (0 until maxOf(a.size, b.size)).map { (a.getOrElse(it) { 0 }).compareTo(b.getOrElse(it) { 0 }) }.firstOrNull { it != 0 }?.let { it > 0 } ?: false
}

/** Asks GitHub which version is the newest (Q1). It only asks: your browser downloads it, once you say so. The request is the same from every phone. */
class Updates(private val settings: Settings, private val version: String) {
    enum class Now { IDLE, LOOKING, FAILED }

    private val state = MutableStateFlow(Now.IDLE)
    val now: StateFlow<Now> = state

    /** When the app opens, at most once a day, unless you turned it off. */
    suspend fun daily() {
        if (settings.lookForUpdates.first() && settings.updatesAskedOn() != Instant.now().dhakaDate()) look(quiet = true)
    }

    /** Whether it got through and this is the newest. With [quiet], not getting through isn't said: nobody asked. */
    suspend fun look(quiet: Boolean = false): Boolean {
        if (!state.compareAndSet(Now.IDLE, Now.LOOKING) && !state.compareAndSet(Now.FAILED, Now.LOOKING)) return false
        var got = false
        var newest: String? = null
        try {
            newest = withContext(Dispatchers.IO) { ask() }
            settings.setNewest(newest, Instant.now().dhakaDate())
            got = true
        } catch (e: IOException) {
            Log.w("TakaKothay", "updates: ${e.javaClass.name}")
        } catch (e: JSONException) {
            Log.w("TakaKothay", "updates: ${e.javaClass.name}")
        } finally {
            state.value = if (got || quiet) Now.IDLE else Now.FAILED
        }
        return got && ready(newest) == null
    }

    /** The newest version, or null while there's no release. */
    private fun ask(): String? {
        val to = URL(NEWEST).openConnection() as HttpURLConnection
        try {
            to.connectTimeout = 10_000
            to.readTimeout = 10_000
            // Android's own would name the phone
            to.setRequestProperty("User-Agent", "TakaKothay")
            to.setRequestProperty("Accept", "application/vnd.github+json")
            return when (val code = to.responseCode) {
                404 -> null
                200 -> {
                    val text = to.inputStream.reader().use { from ->
                        val into = StringBuilder()
                        val part = CharArray(8192)
                        while (true) {
                            val n = from.read(part)
                            if (n < 0) break
                            into.append(part, 0, n)
                            if (into.length > MOST) throw IOException("too long")
                        }
                        into.toString()
                    }
                    versionIn(JSONObject(text).getString("tag_name"))
                }
                else -> throw IOException("answer $code")
            }
        } finally {
            to.disconnect()
        }
    }

    /** The newest version, when it's newer than this one. */
    fun ready(newest: String?): String? = newest?.takeIf { it.isNewerThan(version) }
}
