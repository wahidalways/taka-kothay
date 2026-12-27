package io.github.wahidalways.takakothay.data

import android.content.Context
import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.wahidalways.takakothay.core.EVENING
import io.github.wahidalways.takakothay.core.EVENINGS
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.store by preferencesDataStore("settings")

/** Q11: System follows the phone; on Android 8 and 9, which have no dark mode, it follows Battery saver. */
enum class Theme { LIGHT, DARK, SYSTEM }

/** The app's own colour, each after a taka note but the last (owner, 25 Dec). */
enum class Accent { GREEN, BLUE, PURPLE, PINK, BROWN, BLACK }

/** What a switch in Settings keeps as dots: your salary with the totals it's in (R42), and every balance (R65). */
enum class Secret { SALARY, BALANCE, /** Every amount, by the eye on Home. */ ALL }

/** As [Settings.reports] keeps it. */
data class Reports(val pin: Boolean = true, val tell: Boolean = true, val away: Boolean = false)

/** The app's single values, in DataStore (08 "Settings in DataStore"). */
class Settings(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.store)

    val theme: Flow<Theme> = store.data.map { p -> Theme.entries.firstOrNull { it.name.lowercase() == p[THEME] } ?: Theme.SYSTEM }.distinctUntilChanged()

    suspend fun setTheme(theme: Theme) = store.edit { it[THEME] = theme.name.lowercase() }

    val accent: Flow<Accent> = store.data.map { p -> Accent.entries.firstOrNull { it.name.lowercase() == p[ACCENT] } ?: Accent.GREEN }.distinctUntilChanged()

    suspend fun setAccent(accent: Accent) = store.edit { it[ACCENT] = accent.name.lowercase() }

    /** Black in place of dark's grey (Q11). */
    val pureBlack: Flow<Boolean> = store.data.map { it[PURE_BLACK] ?: false }.distinctUntilChanged()

    suspend fun setPureBlack(on: Boolean) = store.edit { it[PURE_BLACK] = on }

    /** Whether the phone's clock and bottom bar are hidden (Q11). */
    val fullScreen: Flow<Boolean> = store.data.map { it[FULL_SCREEN] ?: false }.distinctUntilChanged()

    suspend fun setFullScreen(on: Boolean) = store.edit { it[FULL_SCREEN] = on }

    private suspend fun prefs() = store.data.first()

    /** When the newest SMS read by the first import or the catch-up arrived (R4); only the catch-up moves it on. */
    suspend fun smsCaughtUpTo(): Long = prefs()[CAUGHT_UP_TO] ?: 0

    suspend fun firstImportDone(): Boolean = prefs()[FIRST_IMPORT_DONE] ?: false

    /** Setup asked for SMS once, so a refusal opens Home with the banner, not the question again (flow A2) (my call). */
    suspend fun smsAsked(): Boolean = prefs()[SMS_ASKED] ?: false

    /** The rule files whose 6 months were read, so an update's new sender gets its own 6 months (R6) (my call). */
    suspend fun sendersRead(): Set<String> = prefs()[SENDERS_READ] ?: emptySet()

    /** The setup steps after the import (accounts, cash) were done or skipped (flow A1) (my call). */
    suspend fun setupDone(): Boolean = prefs()[SETUP_DONE] ?: false

    /** Home's first-time card, until its X (flow A1 step 10). */
    val tagCard: Flow<Boolean> = store.data.map { !(it[TAG_CARD_CLOSED] ?: false) }.distinctUntilChanged()

    suspend fun closeTagCard() = store.edit { it[TAG_CARD_CLOSED] = true }

    /** Home's "Make it yours", from the end of setup until all of it is done, or its X. */
    val makeYours: Flow<Boolean> = store.data.map { it[MAKE_YOURS] ?: false }.distinctUntilChanged()

    suspend fun closeMakeYours() = store.edit { it -= MAKE_YOURS }

    /** Whether the first Home still has to show what's what: once, after setup. */
    val tourWaits: Flow<Boolean> = store.data.map { it[TOUR_WAITS] ?: false }.distinctUntilChanged()

    suspend fun tourDone() = store.edit { it[TOUR_WAITS] = false }

    /** Whether the first Home asked about notifications, which it does once. */
    val tellAsked: Flow<Boolean> = store.data.map { it[TELL_ASKED] ?: false }.distinctUntilChanged()

    suspend fun setTellAsked() = store.edit { it[TELL_ASKED] = true }

    /** When the regular costs come or ask, and "Anything to add today?" with them. */
    val eveningAt: Flow<LocalTime> = store.data.map { p -> p[EVENING_AT]?.let { runCatching { LocalTime.parse(it) }.getOrNull() }?.takeIf { it.hour in EVENINGS } ?: EVENING }.distinctUntilChanged()

    suspend fun setEveningAt(at: LocalTime) = store.edit { it[EVENING_AT] = "$at" }

    /** "Anything to add today?" in the evening. On from the start only for whoever types everything (owner, 26 Dec): the SMS remember for the rest. */
    val evening: Flow<Boolean> = store.data.map { it[EVENING_ASKS] ?: it[OWN_WAY] ?: false }.distinctUntilChanged()

    suspend fun setEvening(on: Boolean) = store.edit { it[EVENING_ASKS] = on }

    /** "Last week's spending" on Friday morning (R58), on until you turn it off (owner, 26 Dec). */
    val weekly: Flow<Boolean> = store.data.map { it[WEEKLY] ?: true }.distinctUntilChanged()

    suspend fun setWeekly(on: Boolean) = store.edit { it[WEEKLY] = on }

    /** The parts of a category's limit told in [month], so each comes once (R35). True when [part] is new. */
    suspend fun limitTold(month: YearMonth, category: Long, part: Int): Boolean {
        var new = false
        store.edit {
            val kept = it[LIMITS_TOLD].orEmpty().filter { m -> m.startsWith("$month ") }.toSet()
            new = "$month $category $part" !in kept
            it[LIMITS_TOLD] = kept + "$month $category $part"
        }
        return new
    }

    /** With a new limit, both parts can be told again. */
    suspend fun forgetLimit(category: Long) = store.edit { it[LIMITS_TOLD] = it[LIMITS_TOLD].orEmpty().filterNot { m -> m.split(' ')[1] == "$category" }.toSet() }

    /** When the newest SMS came that Android didn't hand over at once, so only a catch-up found it (risk 3). */
    val cameLate: Flow<Long> = store.data.map { it[CAME_LATE] ?: 0 }.distinctUntilChanged()

    suspend fun cameLate(at: Long) = store.edit { it[CAME_LATE] = maxOf(it[CAME_LATE] ?: 0, at) }

    /** How a month is counted (R28). Until a salary is marked, the first way is the calendar's month (owner, 23 Dec). */
    val monthWay: Flow<MonthWay> = store.data.map { p -> MonthWay.entries.firstOrNull { it.name.lowercase() == p[MONTH_WAY] } ?: MonthWay.SALARY_NEXT }.distinctUntilChanged()

    suspend fun setMonthWay(way: MonthWay) = store.edit { it[MONTH_WAY] = way.name.lowercase() }

    /** What you plan to save or spend each month (R29), empty until you say. Kept as "save 800000". */
    val monthPlan: Flow<MonthPlan?> = store.data.map { p -> p[MONTH_PLAN]?.let(MonthPlan::of) }.distinctUntilChanged()

    /** The plan from [month] on. The last one said in a month is that month's, and the ones before it stay for their reports (R72). */
    suspend fun setMonthPlan(plan: MonthPlan?, month: YearMonth) = store.edit {
        // The first time, the plan so far is known only from now, and last month is what it's compared with
        val kept = it[PLANS] ?: setOfNotNull(it[MONTH_PLAN]?.let { was -> "${month.minusMonths(1)} $was" })
        it[PLANS] = kept.filterNot { p -> p.startsWith("$month ") }.toSet() + "$month ${plan?.code() ?: "none"}"
        if (plan == null) it.remove(MONTH_PLAN) else it[MONTH_PLAN] = plan.code()
    }

    /** The plan from each month on, by the month. Null is that you took it away. */
    val plans: Flow<Map<YearMonth, MonthPlan?>> = store.data.map { p -> p[PLANS].orEmpty().associate { YearMonth.parse(it.substringBefore(' ')) to MonthPlan.of(it.substringAfter(' ')) } }.distinctUntilChanged()

    /** What shows as dots (R42, R65). */
    val hides: Flow<Set<Secret>> = store.data.map(::hidden).distinctUntilChanged()

    /** Balances start hidden for whoever set the app up since 25 Dec, until the switch is touched. */
    private fun hidden(p: Preferences) = Secret.entries.filter { p[it.key] ?: (it == Secret.BALANCE && p[BALANCES_START_HIDDEN] == true) }.toSet()

    /** What of [hides] isn't there at all, not even as dots, until Lock and hiding shows it again (owner, 27 Dec). */
    val gone: Flow<Set<Secret>> = store.data.map { p -> hidden(p).filter { it.name in p[HIDE_FULLY].orEmpty() }.toSet() }.distinctUntilChanged()

    suspend fun setHides(secret: Secret, on: Boolean, gone: Boolean = false) = store.edit {
        it[secret.key] = on
        it[HIDE_FULLY] = it[HIDE_FULLY].orEmpty().let { all -> if (gone) all + secret.name else all - secret.name }
    }

    /** Who may see your reports (R72): [pin] asks each time, [tell] says when a month's is ready, and [away] takes them out of My money. */
    val reports: Flow<Reports> = store.data.map { Reports(it[REPORTS_PIN] ?: true, it[REPORTS_TELL] ?: true, it[REPORTS_AWAY] ?: false) }.distinctUntilChanged()

    suspend fun setReports(r: Reports) = store.edit { it[REPORTS_PIN] = r.pin; it[REPORTS_TELL] = r.tell; it[REPORTS_AWAY] = r.away }

    /** The newest month whose report you were told about, so each comes once. */
    suspend fun reportToldFor(): YearMonth? = store.data.first()[REPORT_TOLD_FOR]?.let(YearMonth::parse)

    suspend fun setReportToldFor(month: YearMonth) = store.edit { it[REPORT_TOLD_FOR] = month.toString() }

    /** Whether you chose "Show anyway" with no PIN set, so the warning isn't shown again (R65). A PIN, or turning it off, forgets it. */
    val shownAnyway: Flow<Boolean> = store.data.map { it[SHOWN_ANYWAY] ?: false }.distinctUntilChanged()

    suspend fun setShownAnyway() = store.edit { it[SHOWN_ANYWAY] = true }

    private val Secret.key get() = when (this) { Secret.SALARY -> HIDE_SALARY; Secret.BALANCE -> HIDE_BALANCES; Secret.ALL -> HIDE_ALL }

    /** The accounts you hide, by id: still counted, but with no name or amount until you unlock them (owner, 25 Dec). */
    val hiddenAccounts: Flow<Set<Long>> = store.data.map { p -> p[HIDDEN_ACCOUNTS].orEmpty().map(String::toLong).toSet() }.distinctUntilChanged()

    suspend fun hideAccount(id: Long, on: Boolean) = store.edit { it[HIDDEN_ACCOUNTS] = it[HIDDEN_ACCOUNTS].orEmpty().let { all -> if (on) all + "$id" else all - "$id" } }

    /** The banks and wallets you turned off, by rule file. */
    val banksOff: Flow<Set<String>> = store.data.map { it[BANKS_OFF] ?: emptySet() }.distinctUntilChanged()

    /** Turned on again, it counts as a new sender, so the next catch-up reads the SMS that came meanwhile (R6). */
    suspend fun setBank(id: String, on: Boolean) = store.edit {
        val off = it[BANKS_OFF] ?: emptySet()
        it[BANKS_OFF] = if (on) off - id else off + id
        if (on) it[SENDERS_READ] = (it[SENDERS_READ] ?: emptySet()) - id
    }

    /** Whether the app may ask, once a day, if there's a newer version (Q1). */
    val lookForUpdates: Flow<Boolean> = store.data.map { it[LOOK_FOR_UPDATES] ?: true }.distinctUntilChanged()

    suspend fun setLookForUpdates(on: Boolean) = store.edit { it[LOOK_FOR_UPDATES] = on }

    /** The newest version when it was last asked for, or null when there was none yet. */
    val newest: Flow<String?> = store.data.map { it[NEWEST_VERSION] }.distinctUntilChanged()

    /** Whether it was ever asked for, so About never says "newest" without knowing. */
    val updatesAsked: Flow<Boolean> = store.data.map { it[UPDATES_ASKED_ON] != null }.distinctUntilChanged()

    suspend fun updatesAskedOn(): LocalDate? = prefs()[UPDATES_ASKED_ON]?.let(LocalDate::parse)

    suspend fun setNewest(version: String?, on: LocalDate) = store.edit {
        if (version == null) it -= NEWEST_VERSION else it[NEWEST_VERSION] = version
        it[UPDATES_ASKED_ON] = on.toString()
    }

    /** Whether you chose to type everything yourself, so no SMS is read even while Android allows it (owner, 26 Dec). */
    val ownWay: Flow<Boolean> = store.data.map { it[OWN_WAY] ?: false }.distinctUntilChanged()

    suspend fun endOwnWay() = store.edit { it -= OWN_WAY }

    /** When you began typing everything yourself, until your SMS take over. */
    suspend fun ownSince(): Long? = store.data.first()[OWN_SINCE]

    /** What you put by and can take out any time, and when you said so. When your SMS are read it's only the cash kept at home: the rest is in your accounts. */
    val savedMoney: Flow<Pair<Long, Long>?> = store.data.map { p -> p[SAVED_MONEY]?.split(' ')?.mapNotNull(String::toLongOrNull)?.takeIf { it.size == 2 }?.let { it[0] to it[1] } }.distinctUntilChanged()

    suspend fun setSavedMoney(minor: Long, at: Long) = store.edit { it[SAVED_MONEY] = "$minor $at" }

    /** The salary you say you get and the day of the month it comes, when you type everything yourself (owner, 26 Dec). It's gone by until the first one you write down. */
    val saidPay: Flow<Pair<Long, Int>?> = store.data.map { p -> p[SAID_PAY]?.split(' ')?.let { (minor, day) -> minor.toLong() to day.toInt() } }.distinctUntilChanged()

    suspend fun setSaidPay(minor: Long, day: Int) = store.edit { it[SAID_PAY] = "$minor $day" }

    /** Your SMS have told the whole month: a plan begun partway into it is for all of it, and what you said you have is in your accounts. */
    suspend fun tookOver() = store.edit {
        fun whole(plan: String) = MonthPlan.of(plan)?.copy(since = null)?.code() ?: plan
        it[MONTH_PLAN]?.let { p -> it[MONTH_PLAN] = whole(p) }
        it[PLANS]?.let { all -> it[PLANS] = all.map { p -> p.substringBefore(' ') + " " + whole(p.substringAfter(' ')) }.toSet() }
        it -= OWN_SINCE
        it -= SAVED_MONEY
        it -= SAID_PAY
    }

    /** The end of setup. Typing it all yourself is an answer to the SMS question too. */
    suspend fun setSetupDone(own: Boolean = false) = store.edit {
        it[SETUP_DONE] = true
        it[OWN_WAY] = own
        if (own) {
            it[SMS_ASKED] = true
            it[OWN_SINCE] = System.currentTimeMillis()
        }
        it[BALANCES_START_HIDDEN] = true
        it[MAKE_YOURS] = true
        // Setup ends again when SMS are allowed later, and once is enough
        if (TOUR_WAITS !in it) it[TOUR_WAITS] = true
    }

    suspend fun setSmsAsked() = store.edit { it[SMS_ASKED] = true }

    suspend fun caughtUpTo(at: Long) = store.edit { it[CAUGHT_UP_TO] = maxOf(it[CAUGHT_UP_TO] ?: 0, at) }

    suspend fun firstImportDone(caughtUpTo: Long, senders: Set<String>) = store.edit {
        it[CAUGHT_UP_TO] = maxOf(it[CAUGHT_UP_TO] ?: 0, caughtUpTo)
        it[SENDERS_READ] = senders
        it[FIRST_IMPORT_DONE] = true
    }

    suspend fun sendersRead(senders: Set<String>) = store.edit { it[SENDERS_READ] = (it[SENDERS_READ] ?: emptySet()) + senders }

    /** The backup password as a key only this phone can use (R56). */
    val backupKey: Flow<String?> = store.data.map { it[BACKUP_KEY] }.distinctUntilChanged()

    suspend fun setBackupKey(key: String) = store.edit { it[BACKUP_KEY] = key; it -= BACKUP_OPEN }

    /** Whether you chose to back up without a password: whoever has the file can open it (owner, 26 Dec). */
    val backupOpen: Flow<Boolean> = store.data.map { it[BACKUP_OPEN] ?: false }.distinctUntilChanged()

    suspend fun setBackupOpen() = store.edit { it[BACKUP_OPEN] = true; it -= BACKUP_KEY }

    /** Whether receipt photos go into the backup too (R41). */
    val backupPhotos: Flow<Boolean> = store.data.map { it[BACKUP_PHOTOS] ?: false }.distinctUntilChanged()

    suspend fun setBackupPhotos(on: Boolean) = store.edit { it[BACKUP_PHOTOS] = on }

    /** When the last backup was saved, or 0 (R61). */
    val lastBackup: Flow<Long> = store.data.map { it[LAST_BACKUP_AT] ?: 0 }.distinctUntilChanged()

    suspend fun setLastBackup(at: Long) = store.edit { it[LAST_BACKUP_AT] = at }

    /** The nightly copy (R62). On from the start, and it begins with the first password. */
    val backupDaily: Flow<Boolean> = store.data.map { it[BACKUP_DAILY] ?: true }.distinctUntilChanged()

    suspend fun setBackupDaily(on: Boolean) = store.edit { it[BACKUP_DAILY] = on }

    /** Whether Android also carries the latest one to your Google account (R62). */
    val googleCopy: Flow<Boolean> = store.data.map { it[GOOGLE_COPY] ?: false }.distinctUntilChanged()

    suspend fun setGoogleCopy(on: Boolean) = store.edit { it[GOOGLE_COPY] = on }

    /** Where it goes on Android 8 and 9, which ask you. */
    val backupFolder: Flow<String?> = store.data.map { it[BACKUP_FOLDER] }.distinctUntilChanged()

    suspend fun setBackupFolder(folder: String) = store.edit { it[BACKUP_FOLDER] = folder }

    /** When "Back up now?" was last shown, or when its count began (R61). */
    val lastBackupReminder: Flow<Long> = store.data.map { it[LAST_BACKUP_REMINDER_AT] ?: 0 }.distinctUntilChanged()

    suspend fun setLastBackupReminder(at: Long) = store.edit { it[LAST_BACKUP_REMINDER_AT] = at }

    /** The last day the 9 am reminders went out, so a day the phone was off is caught up and none comes twice (07 section 6). */
    suspend fun morningPassOn(): LocalDate? = store.data.first()[MORNING_PASS_ON]?.let(LocalDate::parse)

    suspend fun setMorningPassOn(day: LocalDate) = store.edit { it[MORNING_PASS_ON] = day.toString() }

    /** The notes under Needs a look you said OK to, each once. */
    val noted: Flow<Set<String>> = store.data.map { it[NOTED].orEmpty() }.distinctUntilChanged()

    suspend fun setNoted(note: String, on: Boolean = true) = store.edit { it[NOTED] = it[NOTED].orEmpty().let { all -> if (on) all + note else all - note } }

    /** The last month you were told you'd go over, so each month says it once (R46). */
    suspend fun overToldIn(): YearMonth? = store.data.first()[OVER_TOLD_IN]?.let(YearMonth::parse)

    suspend fun setOverToldIn(month: YearMonth) = store.edit { it[OVER_TOLD_IN] = month.toString() }

    /** What goes into a backup made [at] (08 "What goes into a backup"): never the lock, or what belongs to this phone. */
    suspend fun forBackup(language: String, at: Long): String = JSONObject().also { json ->
        val all = prefs()
        IN_BACKUP.forEach { key -> all[key]?.let { json.put(key.name, if (it is Set<*>) JSONArray(it) else it) } }
        json.put(LAST_BACKUP_AT.name, at)
        json.put(LANGUAGE.name, language)
    }.toString()

    /** What [forBackup] wrote; a key this version doesn't know is left out. */
    internal fun read(backup: String): List<Preferences.Pair<*>> = JSONObject(backup).let { json ->
        FLAGS.filter { json.has(it.name) }.map { it to json.getBoolean(it.name) } +
            WORDS.filter { json.has(it.name) }.map { it to json.getString(it.name) } +
            MOMENTS.filter { json.has(it.name) }.map { it to json.getLong(it.name) } +
            SETS.filter { json.has(it.name) }.map { key -> key to json.getJSONArray(key.name).let { a -> (0 until a.length()).map(a::getString).toSet() } }
    }

    /** [backup] with [accounts] hidden too, by their ids in the backup's own database. */
    fun alsoHiding(backup: String, accounts: List<Long>): String = JSONObject(backup).also { json ->
        val theirs = json.optJSONArray(HIDDEN_ACCOUNTS.name)?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty()
        json.put(HIDDEN_ACCOUNTS.name, JSONArray((theirs + accounts.map(Long::toString)).distinct()))
    }.toString()

    /** In place of this phone's, but what's hidden here stays hidden, or a restore would show it without the PIN; hidden accounts come through [alsoHiding]. SMS are read again from a day before the backup's last one; R11 keeps any from counting twice. */
    suspend fun fromBackup(backup: String) = store.edit {
        val hidden = hidden(it)
        val gone = it[HIDE_FULLY].orEmpty()
        val away = it[REPORTS_AWAY] ?: false
        val asks = it[REPORTS_PIN] ?: true
        IN_BACKUP.forEach { key -> it -= key }
        it.putAll(*read(backup).toTypedArray())
        hidden.forEach { s -> it[s.key] = true }
        it[HIDE_FULLY] = it[HIDE_FULLY].orEmpty() + gone
        if (away) it[REPORTS_AWAY] = true
        if (asks) it[REPORTS_PIN] = true
        it[CAUGHT_UP_TO]?.let { at -> it[CAUGHT_UP_TO] = at - DAY }
    }

    /** The language a restored backup had, once: the next screen sets it (R47). */
    suspend fun takeLanguage(): String? = prefs()[LANGUAGE]?.also { _ -> store.edit { it -= LANGUAGE } }

    /** R43. */
    val lock: Flow<LockSetup> = store.data.map { LockSetup(it[PIN], it[FINGERPRINT] ?: false, it[LOCK_AFTER] ?: 300, it[RECOVERY] != null) }.distinctUntilChanged()

    /** A new PIN, or empty to turn the lock and its fingerprint off. */
    suspend fun setPin(pin: String?) {
        val hash = pin?.let { withContext(Dispatchers.Default) { Pin.hash(it) } }
        store.edit {
            if (hash != null) it[PIN] = hash else { it -= PIN; it -= FINGERPRINT; it -= RECOVERY }
            it -= SHOWN_ANYWAY
            it -= WRONG_PINS
            it -= PIN_WAIT
        }
    }

    /** A new recovery code in place of the one before, to show once. */
    suspend fun newCode(): String = RecoveryCode.new().also { code ->
        val hash = withContext(Dispatchers.Default) { Pin.hash(RecoveryCode.plain(code)) }
        store.edit { it[RECOVERY] = hash }
    }

    suspend fun setFingerprint(on: Boolean) = store.edit { it[FINGERPRINT] = on }

    suspend fun setLockAfter(seconds: Int) = store.edit { it[LOCK_AFTER] = seconds }

    /** When the next PIN can be tried. Kept on the phone, so closing the app doesn't skip the wait. */
    val pinWait: Flow<Long> = store.data.map { it[PIN_WAIT] ?: 0 }.distinctUntilChanged()

    /**
     * Whether [pin] opens the app. With no PIN set, anything does. One saved the old, slow way is saved again the quick way.
     */
    suspend fun tryPin(pin: String, now: Long = SystemClock.elapsedRealtime()): Boolean {
        val hash = prefs()[PIN] ?: return true
        if (!attempt(pin, hash, now)) return false
        if (Pin.isOld(hash)) {
            val quick = withContext(Dispatchers.Default) { Pin.hash(pin) }
            store.edit { if (it[PIN] == hash) it[PIN] = quick }
        }
        return true
    }

    /** Whether [code] is the recovery code. It shares the PIN's tries and waits. */
    suspend fun tryCode(code: String, now: Long = SystemClock.elapsedRealtime()): Boolean = prefs()[RECOVERY]?.let { attempt(RecoveryCode.plain(code), it, now) } ?: false

    /**
     * Whether [typed] is what [hash] was made from. The try is written down before it's checked, so stopping the app doesn't get it for
     * free. From the 5th wrong one on, each costs 30 seconds (my call),
     * by the time since the phone started: setting its clock doesn't skip that, and a restart takes as long.
     */
    private suspend fun attempt(typed: String, hash: String, now: Long): Boolean {
        var free = false
        store.edit {
            free = !waiting(it[PIN_WAIT] ?: 0, now)
            if (free) {
                val n = (it[WRONG_PINS] ?: 0) + 1
                it[WRONG_PINS] = n
                if (n >= FREE_TRIES) it[PIN_WAIT] = now + PIN_WAITS
            }
        }
        if (!free || !withContext(Dispatchers.Default) { Pin.matches(typed, hash) }) return false
        store.edit { it -= WRONG_PINS; it -= PIN_WAIT }
        return true
    }

    /** One further off than the wait itself is from before the phone was restarted, and would lock you out. */
    fun waiting(until: Long, now: Long = SystemClock.elapsedRealtime()): Boolean = until - now in 1..PIN_WAITS

    private companion object {
        const val FREE_TRIES = 5
        const val PIN_WAITS = 30_000L
        const val DAY = 24 * 60 * 60_000L
        val PIN = stringPreferencesKey("pinHash")
        val RECOVERY = stringPreferencesKey("recoveryHash")
        val FINGERPRINT = booleanPreferencesKey("fingerprintUnlock")
        val LOCK_AFTER = intPreferencesKey("lockAfterSeconds")
        val WRONG_PINS = intPreferencesKey("wrongPins")
        val PIN_WAIT = longPreferencesKey("pinWaitUntil")
        val MONTH_WAY = stringPreferencesKey("monthWay")
        val MONTH_PLAN = stringPreferencesKey("monthPlan")
        val PLANS = stringSetPreferencesKey("plans")
        val HIDE_SALARY = booleanPreferencesKey("hideSalary")
        val HIDE_BALANCES = booleanPreferencesKey("hideBalances")
        val HIDE_ALL = booleanPreferencesKey("hideAll")
        val HIDE_FULLY = stringSetPreferencesKey("hideFully")
        val HIDDEN_ACCOUNTS = stringSetPreferencesKey("hiddenAccounts")
        val BALANCES_START_HIDDEN = booleanPreferencesKey("balancesStartHidden")
        val SHOWN_ANYWAY = booleanPreferencesKey("shownAnyway")
        val REPORTS_PIN = booleanPreferencesKey("reportsPin")
        val REPORTS_TELL = booleanPreferencesKey("reportsTell")
        val REPORTS_AWAY = booleanPreferencesKey("reportsAway")
        val REPORT_TOLD_FOR = stringPreferencesKey("reportToldFor")
        val THEME = stringPreferencesKey("theme")
        val ACCENT = stringPreferencesKey("accent")
        val PURE_BLACK = booleanPreferencesKey("pureBlack")
        val FULL_SCREEN = booleanPreferencesKey("fullScreen")
        val CAUGHT_UP_TO = longPreferencesKey("smsCaughtUpTo")
        val CAME_LATE = longPreferencesKey("cameLate")
        val FIRST_IMPORT_DONE = booleanPreferencesKey("firstImportDone")
        val SMS_ASKED = booleanPreferencesKey("smsAsked")
        val SETUP_DONE = booleanPreferencesKey("setupDone")
        val OWN_WAY = booleanPreferencesKey("ownWay")
        val OWN_SINCE = longPreferencesKey("ownSince")
        val SAID_PAY = stringPreferencesKey("saidPay")
        val SAVED_MONEY = stringPreferencesKey("savedMoney")
        val TELL_ASKED = booleanPreferencesKey("tellAsked")
        val TOUR_WAITS = booleanPreferencesKey("tourWaits")
        val EVENING_ASKS = booleanPreferencesKey("eveningAsks")
        val EVENING_AT = stringPreferencesKey("eveningAt")
        val TAG_CARD_CLOSED = booleanPreferencesKey("tagCardClosed")
        val MAKE_YOURS = booleanPreferencesKey("makeYours")
        val BANKS_OFF = stringSetPreferencesKey("banksOff")
        val SENDERS_READ = stringSetPreferencesKey("sendersRead")
        val BACKUP_KEY = stringPreferencesKey("backupKey")
        val BACKUP_OPEN = booleanPreferencesKey("backupOpen")
        val BACKUP_PHOTOS = booleanPreferencesKey("backupPhotos")
        val WEEKLY = booleanPreferencesKey("weekly")
        val LIMITS_TOLD = stringSetPreferencesKey("limitsTold")
        val LAST_BACKUP_AT = longPreferencesKey("lastBackupAt")
        val BACKUP_DAILY = booleanPreferencesKey("backupDaily")
        val GOOGLE_COPY = booleanPreferencesKey("backupGoogleCopy")
        val BACKUP_FOLDER = stringPreferencesKey("backupFolder")
        val LAST_BACKUP_REMINDER_AT = longPreferencesKey("lastBackupReminderAt")
        val MORNING_PASS_ON = stringPreferencesKey("morningPassOn")
        val OVER_TOLD_IN = stringPreferencesKey("overToldIn")
        val NOTED = stringSetPreferencesKey("noted")
        val LANGUAGE = stringPreferencesKey("language")
        val LOOK_FOR_UPDATES = booleanPreferencesKey("lookForUpdates")
        val NEWEST_VERSION = stringPreferencesKey("newestVersion")
        val UPDATES_ASKED_ON = stringPreferencesKey("updatesAskedOn")

        val FLAGS = listOf(HIDE_SALARY, HIDE_BALANCES, BALANCES_START_HIDDEN, FIRST_IMPORT_DONE, SETUP_DONE, TAG_CARD_CLOSED, BACKUP_DAILY, GOOGLE_COPY, REPORTS_PIN, REPORTS_TELL, REPORTS_AWAY, LOOK_FOR_UPDATES, PURE_BLACK, FULL_SCREEN, OWN_WAY, EVENING_ASKS, WEEKLY, BACKUP_PHOTOS)
        val WORDS = listOf(EVENING_AT, MONTH_WAY, MONTH_PLAN, THEME, ACCENT, LANGUAGE, SAVED_MONEY, SAID_PAY)
        val MOMENTS = listOf(CAUGHT_UP_TO, LAST_BACKUP_AT, OWN_SINCE)
        val SETS = listOf(BANKS_OFF, SENDERS_READ, PLANS, HIDE_FULLY, HIDDEN_ACCOUNTS)
        val IN_BACKUP: List<Preferences.Key<*>> = FLAGS + WORDS + MOMENTS + SETS
    }
}
