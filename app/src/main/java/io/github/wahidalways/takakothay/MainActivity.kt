package io.github.wahidalways.takakothay

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.data.Lock
import io.github.wahidalways.takakothay.data.Nightly
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.Theme
import io.github.wahidalways.takakothay.data.accountLines
import io.github.wahidalways.takakothay.data.addDaily
import io.github.wahidalways.takakothay.data.cleanUp
import io.github.wahidalways.takakothay.data.countCash
import io.github.wahidalways.takakothay.data.edit
import io.github.wahidalways.takakothay.data.fillGap
import io.github.wahidalways.takakothay.data.setOwn
import io.github.wahidalways.takakothay.data.setSalaries
import io.github.wahidalways.takakothay.data.startCashWallet
import io.github.wahidalways.takakothay.reading.canReadSms
import io.github.wahidalways.takakothay.reading.planEvening
import io.github.wahidalways.takakothay.reading.planMidnight
import io.github.wahidalways.takakothay.reading.planMorning
import io.github.wahidalways.takakothay.reading.tellLimits
import io.github.wahidalways.takakothay.ui.Accounts
import io.github.wahidalways.takakothay.ui.Aside
import io.github.wahidalways.takakothay.ui.Ask
import io.github.wahidalways.takakothay.ui.AwayAccounts
import io.github.wahidalways.takakothay.ui.BillForm
import io.github.wahidalways.takakothay.ui.BillPlace
import io.github.wahidalways.takakothay.ui.BillScreen
import io.github.wahidalways.takakothay.ui.Blocked
import io.github.wahidalways.takakothay.ui.CashNow
import io.github.wahidalways.takakothay.ui.CategoryPlace
import io.github.wahidalways.takakothay.ui.CategoryScreen
import io.github.wahidalways.takakothay.ui.CountScreen
import io.github.wahidalways.takakothay.ui.DailyForm
import io.github.wahidalways.takakothay.ui.DaysOffPage
import io.github.wahidalways.takakothay.ui.EntriesScreen
import io.github.wahidalways.takakothay.ui.EntryScreen
import io.github.wahidalways.takakothay.ui.EventScreen
import io.github.wahidalways.takakothay.ui.Frame
import io.github.wahidalways.takakothay.ui.GoalForm
import io.github.wahidalways.takakothay.ui.GoalScreen
import io.github.wahidalways.takakothay.ui.HiddenScreen
import io.github.wahidalways.takakothay.ui.HomeScreen
import io.github.wahidalways.takakothay.ui.Limit
import io.github.wahidalways.takakothay.ui.LoanScreen
import io.github.wahidalways.takakothay.ui.LocalAway
import io.github.wahidalways.takakothay.ui.LocalCoin
import io.github.wahidalways.takakothay.ui.LocalDeep
import io.github.wahidalways.takakothay.ui.LocalFinger
import io.github.wahidalways.takakothay.ui.LocalFull
import io.github.wahidalways.takakothay.ui.LocalGone
import io.github.wahidalways.takakothay.ui.LocalHasPin
import io.github.wahidalways.takakothay.ui.LocalProve
import io.github.wahidalways.takakothay.ui.LocalReveal
import io.github.wahidalways.takakothay.ui.LocalSecrets
import io.github.wahidalways.takakothay.ui.LocalSee
import io.github.wahidalways.takakothay.ui.LocalUnwarned
import io.github.wahidalways.takakothay.ui.LockScreen
import io.github.wahidalways.takakothay.ui.LockSetupStep
import io.github.wahidalways.takakothay.ui.Look
import io.github.wahidalways.takakothay.ui.LookScreen
import io.github.wahidalways.takakothay.ui.LooksScreen
import io.github.wahidalways.takakothay.ui.MakeEntryScreen
import io.github.wahidalways.takakothay.ui.Mine
import io.github.wahidalways.takakothay.ui.MonthOver
import io.github.wahidalways.takakothay.ui.MonthStep
import io.github.wahidalways.takakothay.ui.MyMoneyScreen
import io.github.wahidalways.takakothay.ui.gone
import io.github.wahidalways.takakothay.ui.guard
import io.github.wahidalways.takakothay.ui.Nav
import io.github.wahidalways.takakothay.ui.NoPinWarning
import io.github.wahidalways.takakothay.ui.Now
import io.github.wahidalways.takakothay.ui.Opened
import io.github.wahidalways.takakothay.ui.Panel
import io.github.wahidalways.takakothay.ui.PeopleScreen
import io.github.wahidalways.takakothay.ui.PhotoScreen
import io.github.wahidalways.takakothay.ui.PlanPlace
import io.github.wahidalways.takakothay.ui.AskPage
import io.github.wahidalways.takakothay.ui.AskPlace
import io.github.wahidalways.takakothay.ui.PlanScreen
import io.github.wahidalways.takakothay.ui.Private
import io.github.wahidalways.takakothay.ui.Reading
import io.github.wahidalways.takakothay.ui.ReceiverScreen
import io.github.wahidalways.takakothay.ui.ReportPlace
import io.github.wahidalways.takakothay.ui.ReportScreen
import io.github.wahidalways.takakothay.ui.ReportsPlace
import io.github.wahidalways.takakothay.ui.SaveLimit
import io.github.wahidalways.takakothay.ui.SearchScreen
import io.github.wahidalways.takakothay.ui.SettingsPage
import io.github.wahidalways.takakothay.ui.SettingsPlace
import io.github.wahidalways.takakothay.ui.SettingsScreen
import io.github.wahidalways.takakothay.ui.SetupWait
import io.github.wahidalways.takakothay.ui.SplitScreen
import io.github.wahidalways.takakothay.ui.Start
import io.github.wahidalways.takakothay.ui.StayFull
import io.github.wahidalways.takakothay.ui.Stopped
import io.github.wahidalways.takakothay.ui.Text
import io.github.wahidalways.takakothay.ui.TourOver
import io.github.wahidalways.takakothay.ui.WeekPlace
import io.github.wahidalways.takakothay.ui.Welcome
import io.github.wahidalways.takakothay.ui.WentScreen
import io.github.wahidalways.takakothay.ui.Yours
import io.github.wahidalways.takakothay.ui.fadeOut
import io.github.wahidalways.takakothay.ui.hideBars
import io.github.wahidalways.takakothay.ui.isDark
import io.github.wahidalways.takakothay.ui.likelySalary
import io.github.wahidalways.takakothay.ui.name
import io.github.wahidalways.takakothay.ui.planNote
import io.github.wahidalways.takakothay.ui.redrawWidgets
import io.github.wahidalways.takakothay.ui.rememberTexts
import io.github.wahidalways.takakothay.ui.restorePicker
import io.github.wahidalways.takakothay.ui.used
import io.github.wahidalways.takakothay.ui.waiting
import java.time.Instant
import java.time.YearMonth
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// AppCompat, for the app's own language on Android 8–12 (07 section 5). It decides which step of first open shows (flow A1), then the app frame.
class MainActivity : AppCompatActivity() {
    private enum class Step { WELCOME, START, ASK, BLOCKED, MINE, ASIDE, NOW, READING, ACCOUNTS, MONTH, CASH, LOCK, MAIN }

    private var box by mutableStateOf<AppContainer?>(null)
    private var step by mutableStateOf<Step?>(null)
    private var stopped by mutableStateOf(false)
    private var hasSms by mutableStateOf(false)
    /** Off while you type everything yourself, even if Android allows it. */
    private var readsSms by mutableStateOf(false)
    private var canAskAgain = false
    /** The plan as setup has it so far. */
    private var draft by mutableStateOf(MonthPlan(false, 0))
    private var fromBanner by mutableStateOf(false)
    /** What you have to spend and put by, as setup has it so far. */
    private var have by mutableStateOf(0L to 0L)
    /** The salary you said in setup and its day, if you did. */
    private var pay by mutableStateOf<Pair<Long, Int>?>(null)
    /** How many pages with a green top are up: two while one slides over the other. */
    private var greens by mutableIntStateOf(0)
    /** The same for pages that are green down to the phone's bottom bar. */
    private val deep = mutableIntStateOf(0)
    private val coin = Animatable(0.5f)
    private var filled = false
    private var toOpen by mutableStateOf<NavKey?>(null)

    /** What waits for the PIN or a fingerprint inside the open app (R42, R43). */
    private var proving by mutableStateOf<(() -> Unit)?>(null)

    /** What waits for "Show anyway" while there's no PIN (R65). */
    private var warning by mutableStateOf<(() -> Unit)?>(null)

    /** What waits for the phone's own lock, for the accounts you hide while the app has no PIN, or for the finger that turns the fingerprint on. */
    private var phoneAsked: (() -> Unit)? = null

    /** "Use my PIN" under the finger that shows your salary: the PIN page then asks for only that. */
    private var pinNext = false
    private var pinOnly by mutableStateOf(false)

    private fun proved() = proving.let { proving = null; pinOnly = false; box?.lock?.prove(); it?.invoke() }

    /** Typing it yourself was picked, so going back shows it so. */
    private var byHand = false

    /** The setup page that's up. When it's Home's turn this stays behind until Home is all there. */
    private var page by mutableStateOf<Step?>(null)

    /** Whether Home has all it needs: its parts come from five places, and would push each other around. */
    private var home by mutableStateOf(false)

    /** The lock page is fading. */
    private var lifting by mutableStateOf(false)

    /** The app's own lock is open. When a report's notice asked for it, that was its PIN too. */
    private fun opened() {
        box?.lock?.open()
        lifting = true
        if (toOpen is Private) box?.lock?.prove()
    }

    private val askSms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        // Allow was tapped twice: Android answers the second tap with nothing while its popup is still open
        if (answers.isNotEmpty()) lifecycleScope.launch {
            val c = container() ?: return@launch
            c.settings.setSmsAsked()
            hasSms = canReadSms()
            when {
                hasSms -> refresh(allowed = true)
                // No popup came: refused twice, or Android 15's restricted setting for a downloaded APK (flow A2, 07 section 9).
                // A second refusal flips the flag too, but there the popup did show.
                !canAskAgain && !shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS) -> step = Step.BLOCKED
                // Said no: typing it yourself needs no SMS
                else -> step = withoutSms()
            }
        }
    }

    /** Where you go without SMS: back to Home, or in setup the other way. */
    private fun withoutSms() = if (fromBanner) Step.MAIN else Step.MINE

    /** Whether notifications come through. Android 13 wants to be asked first. */
    private var tells by mutableStateOf(true)

    /** Android's box about them is up. */
    private var boxUp by mutableStateOf(false)
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { on ->
        tells = on
        boxUp = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // A new language or a turned phone makes a new screen; it carries on at the same step
        step = savedInstanceState?.getString(STEP)?.let { was -> Step.entries.firstOrNull { it.name == was } }
        fromBanner = savedInstanceState?.getBoolean(FROM_BANNER) ?: false
        savedInstanceState?.getLongArray(HAVE)?.let { have = it[0] to it[1]; if (it[2] > 0) pay = it[2] to it[3].toInt() }
        savedInstanceState?.getString(DRAFT)?.let(MonthPlan::of)?.let { draft = it }
        // Not when the screen turns: the notification asked once
        if (savedInstanceState == null) toOpen = placeIn(intent)
        // Made each time, so an answer still reaches the app when the screen turned while Android asked
        fingerprint = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val shown = phoneAsked
                phoneAsked = null
                pinNext = false
                if (shown != null) shown() else if (proving == null) opened() else proved()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (pinNext && errorCode in setOf(BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT)) { pinOnly = true; proving = phoneAsked }
                pinNext = false
                phoneAsked = null
            }
        })
        // Android's opening picture stays until there's something to show, not an empty page (Q3)
        val root = findViewById<View>(android.R.id.content)
        root.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val ready = stopped || step != null && (step != Step.MAIN || filled)
                if (ready) root.viewTreeObserver.removeOnPreDrawListener(this)
                return ready
            }
        })
        setContent {
            fun bars(top: Boolean, bottom: Boolean) {
                fun bar(dark: Boolean) = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bar(top), bar(bottom))
            }
            if (stopped) {
                val night = isDark(Theme.SYSTEM)
                LaunchedEffect(night) { bars(true, night) }
                Look(isDark(Theme.SYSTEM)) { Surface(Modifier.fillMaxSize()) { Stopped { lifecycleScope.launch { refresh() } } } }
                return@setContent
            }
            val c = box ?: return@setContent
            val theme = c.settings.theme.collectAsState(null).value ?: return@setContent
            val accent = c.settings.accent.collectAsState(null).value ?: return@setContent
            val black = c.settings.pureBlack.collectAsState(null).value ?: return@setContent
            val full = c.settings.fullScreen.collectAsState(null).value ?: return@setContent
            val lock = c.settings.lock.collectAsState(null).value ?: return@setContent
            // Waited for, or a hidden figure would show for a moment
            val hides = c.settings.hides.collectAsState(null).value ?: return@setContent
            val gone = c.settings.gone.collectAsState(null).value ?: return@setContent
            val shownAnyway = c.settings.shownAnyway.collectAsState(null).value ?: return@setContent
            val hiddenAccounts = c.settings.hiddenAccounts.collectAsState(null).value ?: return@setContent
            val away = remember(hiddenAccounts, c.lock.accounts, lock.pin, shownAnyway) {
                AwayAccounts(hiddenAccounts, c.lock.accounts, { showAccounts(c.lock, lock.pin != null, shownAnyway, it) }) { if (it) c.lock.accounts = true else c.lock.handOver() }
            }
            val locked = lock.pin != null && !c.lock.isOpen(lock.afterSeconds)
            LaunchedEffect(lock.pin != null) { cover(lock.pin != null) }
            val kept = rememberSaveableStateHolder()
            val dark = isDark(theme)
            // The status bar's icons follow the app's theme, which can differ from the phone's
            val onBand = locked || step != Step.MAIN || greens > 0
            val onDeep = deep.intValue > 0
            LaunchedEffect(dark, onBand, onDeep) { bars(dark || onBand, dark || onDeep) }
            LaunchedEffect(full) { window.hideBars(full, onBackPressedDispatcher::onBackPressed) }
            Look(dark, accent, black) { CompositionLocalProvider(LocalFull provides full, LocalFinger provides { then -> phoneAsked = then; askFingerprint(R.string.not_now) }, LocalDeep provides deep, LocalCoin provides coin) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                        if (locked) {
                            SideEffect { filled = true; proving = null; lifting = false }
                            // Read while you type, so Home is ready when the PIN is
                            LaunchedEffect(Unit) { c.entries.collect {} }
                            LockScreen(lock, c.settings, { askFingerprint() }, onOpen = ::opened)
                        } else kept.SaveableStateProvider("app") { CompositionLocalProvider(
                            LocalSecrets provides hides, LocalGone provides gone, LocalAway provides away, LocalHasPin provides (lock.pin != null),
                            LocalProve provides { act -> if (lock.pin == null) act() else proving = act },
                            LocalReveal provides { act -> if (lock.pin != null) { if (c.lock.yours) act() else proving = act } else if (shownAnyway) act() else warning = act },
                            LocalSee provides { act -> if (lock.pin == null) { if (shownAnyway) act() else warning = act } else if (lock.fingerprint && hasFinger()) { phoneAsked = act; pinNext = true; askFingerprint(R.string.pin_open, R.string.salary_see, R.string.salary_see_small) } else proving = act },
                            LocalUnwarned provides (lock.pin == null && !shownAnyway),
                        ) { Box {
                        if (step == Step.MAIN) Main(c)
                        val leaving = page.takeIf { step == Step.MAIN && it != Step.MAIN }
                        val left = remember { Animatable(1f) }
                        LaunchedEffect(step) {
                            left.snapTo(1f)
                            if (step == Step.MAIN && page != null && page != Step.MAIN) left.fadeOut(::homeReady)
                            page = step
                        }
                        val shown = leaving ?: step.takeIf { it != Step.MAIN }
                        if (shown != null) Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (leaving != null) left.value else 1f }) { when (shown) {
                            Step.WELCOME -> Welcome(
                                restorePicker(c.backups, Nightly.googleCopy(filesDir)),
                                // The phone's own language stays "the phone's language" in Settings
                                onLanguage = { chosen -> if (chosen != shownLanguage()) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(chosen)) },
                            ) { step = Step.START }
                            Step.START -> Start(byHand, onBack = { step = Step.WELCOME }, onSms = { byHand = false; fromBanner = false; step = Step.ASK }) { byHand = true; step = Step.MINE }
                            Step.MINE -> Mine(draft.minor / 100 - draft.parts.values.sum() / 100, today(), pay, { minor, day -> pay = minor to day }, { draft = draft.copy(minor = it * 100 + draft.parts.values.sum()) }, onBack = { step = Step.START }, onSkip = { draft = MonthPlan(false, 0); step = Step.NOW }) { step = Step.ASIDE }
                            Step.ASIDE -> c.entries.collectAsState().value?.let { data ->
                                Aside(draft, data, c.senders, c.db, today(), { draft = it }, onBack = { step = Step.MINE }) { step = Step.NOW }
                            } ?: SetupWait()
                            Step.NOW -> Now(have.first, have.second, { spend, saved -> have = spend to saved }, onBack = { step = if (draft.minor > 0) Step.ASIDE else Step.MINE }, onSkip = { finishOwn(c, 0L to 0L) }) { finishOwn(c, have) }
                            // From Home, Not now is an answer, so the next open goes to Home too
                            Step.ASK -> Ask(first = !fromBanner, onBack = { step = if (fromBanner) Step.MAIN else Step.START }, onLater = { if (fromBanner) go { c.settings.setSmsAsked(); Step.MAIN } else step = Step.START }) {
                                canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)
                                askSms.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                            }
                            Step.BLOCKED -> Blocked(onOpen = ::openAppInfo, onLater = { step = withoutSms() })
                            Step.READING -> {
                                val state = c.sync.import.collectAsState().value
                                LaunchedEffect(state.finished) { // Long enough to see how many, when there are only a few
                                    if (state.finished) { delay(900); step = Step.ACCOUNTS } }
                                Reading(state) { c.scope.launch { c.sync.firstImport() } }
                            }
                            Step.ACCOUNTS -> loaded { c.db.accountLines() to c.sync.found() }?.let { (lines, found) ->
                                Accounts(lines, found, c.senders) { own -> go { if (lines.isNotEmpty()) c.db.setOwn(own); Step.MONTH } }
                            } ?: SetupWait()
                            Step.MONTH -> loaded { c.db.dao().run { accounts().first() to entryLines().first() } }?.let { (accounts, lines) ->
                                val salary = lines.likelySalary(accounts, Instant.now().dhakaDate())
                                MonthStep(salary, rememberTexts(accounts, c.senders), onBack = { step = Step.ACCOUNTS }) { way, isSalary, hide ->
                                    go {
                                        c.settings.setMonthWay(way)
                                        c.settings.setHides(Secret.SALARY, hide)
                                        if (salary.isNotEmpty()) if (isSalary) c.db.setSalaries(salary.map { it.id }.toSet()) else c.db.dao().noSalaryQuestion(salary.first().accountId)
                                        Step.CASH
                                    }
                                }
                            } ?: SetupWait()
                            Step.CASH -> CashNow(onBack = { step = Step.MONTH }) { spend, saved ->
                                go {
                                    if (spend == 0L) c.db.startCashWallet(System.currentTimeMillis())
                                    saveHave(c, spend, saved)
                                    c.settings.setSetupDone()
                                    // SMS turned on later: the lock was asked about already
                                    if (lock.pin == null && !fromBanner) Step.LOCK else Step.MAIN
                                }
                            }
                            Step.LOCK -> LockSetupStep(c.settings, c.lock::open) { step = Step.MAIN }
                            Step.MAIN -> {}
                        } } } } }
                        warning?.let { show -> NoPinWarning({ warning = null }, { toOpen = SettingsPlace(SettingsPage.PIN) }) { c.scope.launch { c.settings.setShownAnyway() }; show() } }
                        // A window of its own, or a sheet would stay on top of it
                        if (!locked && proving != null) Dialog({ proving = null; pinOnly = false }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)) {
                            // So the status bar's icons need telling here too
                            StayFull()
                            val view = LocalView.current
                            SideEffect { (view.parent as? DialogWindowProvider)?.window?.let { WindowCompat.getInsetsController(it, view).run { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false } } }
                            Surface(Modifier.fillMaxSize()) {
                                LockScreen(if (pinOnly) lock.copy(fingerprint = false) else lock, c.settings, { askFingerprint() }, onCancel = { proving = null; pinOnly = false }, onOpen = ::proved)
                            }
                        }
                    }
                    if (lifting && !locked) Opened(lock, ::homeReady) { lifting = false }
                }
            } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // It covers Hide accounts while that's open, so they're hidden again
        placeIn(intent)?.let { toOpen = it; box?.lock?.accounts = false }
    }

    /** The page a notification asks for. */
    private fun placeIn(intent: Intent): NavKey? = when {
        intent.getBooleanExtra(OPEN_BACKUP, false) -> SettingsPlace(SettingsPage.BACKUP)
        intent.getBooleanExtra(OPEN_PLAN, false) -> PlanPlace
        intent.getBooleanExtra(OPEN_DAILY, false) -> AskPlace
        intent.hasExtra(OPEN_REPORT) -> intent.getStringExtra(OPEN_REPORT)?.let(::ReportPlace)
        intent.hasExtra(OPEN_WEEK) -> intent.getStringExtra(OPEN_WEEK)?.let(::WeekPlace)
        intent.hasExtra(OPEN_LIMIT) -> intent.getStringExtra(OPEN_MONTH)?.let { CategoryPlace(intent.getLongExtra(OPEN_LIMIT, 0), it, limited = true) }
        intent.hasExtra(OPEN_BILL) -> BillPlace(intent.getLongExtra(OPEN_BILL, 0))
        else -> null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STEP, step?.name)
        outState.putBoolean(FROM_BANNER, fromBanner)
        outState.putString(DRAFT, draft.code())
        outState.putLongArray(HAVE, longArrayOf(have.first, have.second, pay?.first ?: 0, pay?.second?.toLong() ?: 0))
    }

    /** Saves what a step asked, then shows the next one. */
    private fun go(save: suspend () -> Step) {
        lifecycleScope.launch { step = save() }
    }

    private fun today() = Instant.now().dhakaDate()

    /** Setup's end when you type everything yourself, with what you [have] to spend and put by. A plan of 0 is one you skipped. */
    private fun finishOwn(c: AppContainer, have: Pair<Long, Long>) = go {
        val day = today()
        val plan = draft
        saveHave(c, have.first, have.second)
        if (plan.minor > 0) c.settings.setMonthPlan(plan.copy(parts = plan.parts.filterValues { it > 0 }, since = day), YearMonth.from(day))
        pay?.let { (minor, on) -> c.settings.setSaidPay(minor, on) }
        c.settings.setSetupDone(own = true)
        readsSms = false
        Step.LOCK
    }

    /** 0 is nothing typed: a wallet begun at nothing would be below it with your first entry. */
    private suspend fun saveHave(c: AppContainer, spend: Long, saved: Long) {
        val now = System.currentTimeMillis()
        if (spend > 0) c.db.countCash(spend, now)
        if (saved > 0) c.settings.setSavedMoney(saved, now)
    }

    @Composable
    private fun <T : Any> loaded(load: suspend () -> T): T? = produceState<T?>(null) { value = load() }.value

    private fun shownLanguage() = if (resources.configuration.locales[0].language == "bn") "bn" else "en"

    /** White signs in the status bar while this page is up. */
    @Composable
    private fun Green() = DisposableEffect(Unit) {
        greens++
        onDispose { greens-- }
    }

    private suspend fun homeReady() { withTimeoutOrNull(3000) { snapshotFlow { home }.first { it } } }

    @Composable
    private fun Main(c: AppContainer) {
        val own = c.settings.ownWay.collectAsState(null).value ?: return
        // Your SMS would show what a PIN hides, so with one it asks for that first (owner, 26 Dec)
        val prove = LocalProve.current
        val ask = { if (own) prove { fromBanner = true; step = Step.ASK } else { fromBanner = true; step = Step.ASK } }
        // Typing it yourself is a choice, not something to fix
        val banner: (@Composable () -> Unit)? = if (readsSms || own) null else ({ SmsOff(ask) })
        val entries = c.entries.collectAsState().value
        val tagCard = c.settings.tagCard.collectAsState(null).value
        val makeYours = c.settings.makeYours.collectAsState(null).value
        val lastBackup = c.settings.lastBackup.collectAsState(null).value
        val reportsSet = c.settings.reports.collectAsState(null).value
        val data = entries ?: return
        val asking = tagCard ?: return
        val yours = makeYours ?: return
        val backedUp = lastBackup ?: return
        val who = reportsSet ?: return
        DisposableEffect(Unit) {
            home = true
            onDispose { home = false }
        }
        // With something hidden they always ask: a report would show it (R42, R65)
        val reveal = LocalReveal.current.takeIf { who.pin || LocalSecrets.current.isNotEmpty() }
        val pinned = LocalHasPin.current
        val unlock = { then: () -> Unit -> if (reveal == null || c.lock.proved) then() else if (pinned) proving = then else reveal { c.lock.prove(); then() } }
        // Every one of them is about what you earned
        val earns = !gone(Secret.SALARY)
        val salary = guard(Secret.SALARY)
        val reports = { nav: Nav -> { if (earns) unlock { nav.open(ReportsPlace) } else salary {} } }
        val setEvening = { at: LocalTime -> c.scope.launch { c.settings.setEveningAt(at); planEvening() }; Unit }
        val savePlan = { plan: MonthPlan? ->
            data.months.of(Instant.now().dhakaDate()).let { m -> c.scope.launch { c.settings.setMonthPlan(plan, m); c.settings.setNoted(planNote(m)) } }
            Unit
        }
        val noted = { note: String -> c.scope.launch { c.settings.setNoted(note) }; Unit }
        // What's gone already when you set it is on the page in front of you, so only what comes after is told
        val limit: SaveLimit = { id, minor, tells ->
            val today = Instant.now().dhakaDate()
            val month = data.months.of(today)
            c.settings.forgetLimit(id)
            if (minor != null) Limit(id, minor, data.used(id, month), tells).part.let { part -> listOf(80, 100).filter { it <= part }.forEach { c.settings.limitTold(month, id, it) } }
            c.db.dao().setLimit(id, minor, tells)
        }
        LaunchedEffect(data) { c.tellLimits(data) }
        SideEffect { filled = true }
        Frame(
            c.undo, c.tour, waiting = remember(data) { data.waiting(Instant.now().dhakaDate()) },
            home = { nav ->
                Green()
                HomeScreen(data, c.senders, c.db, c.scope, nav, ask.takeIf { !readsSms }, if (yours) Yours(own, asking, backedUp > 0) { c.scope.launch { c.settings.closeMakeYours() } } else null, banner, if (who.away == true) reports(nav) else null, { on -> if (on) c.lock.handOver(); c.scope.launch { c.settings.setHides(Secret.ALL, on) } }) { note, on -> c.settings.setNoted(note, on) }
                // As for the notice: not when you turned that off, or keep reports out of sight (R72)
                if (who.tell && !who.away && earns) MonthOver(data, c.senders, reveal != null && pinned && !c.lock.proved, noted) { m -> unlock { nav.open(ReportPlace(m.toString())) } }
            },
            went = { place, nav -> Green(); WentScreen(data, place, c.senders, nav) },
            category = { place, nav -> Green(); CategoryScreen(data, place, c.senders, nav, limit) },
            entries = { view, onView, nav -> Green(); EntriesScreen(data, view, onView, c.senders, c.db, c.scope, nav, banner, asking) },
            look = { place, nav -> Green(); LookScreen(data, place, c.senders, c.db, c.scope, nav, asking, { c.scope.launch { c.settings.closeTagCard() } }, noted) },
            looks = { place, nav -> Green(); LooksScreen(data, place, c.senders, nav, asking) },
            entry = { place, nav -> Green(); EntryScreen(data, place, c.senders, c.db, c.scope, nav) },
            search = { place, nav -> SearchScreen(data, place, c.senders, nav) },
            hidden = { place, nav -> HiddenScreen(data, place, c.senders, c.db, c.scope, nav) },
            make = { place, nav ->
                MakeEntryScreen(data, place, c.senders, c.db, nav.back) { made ->
                    val gap = data.checks.gaps.firstOrNull { it.entryId == place.gap }
                    c.scope.launch { if (place.entryId != null) c.db.edit(place.entryId, made) else if (place.smsId != null) c.writer.make(place.smsId, made) else if (gap != null) c.db.fillGap(gap, made) }
                    nav.back()
                }
            },
            count = { nav -> CountScreen(data, c.senders, c.db, c.scope, nav) },
            money = { nav -> Green(); MyMoneyScreen(data, c.senders, nav, if (!who.away && earns) reports(nav) else null, { spend, saved -> c.scope.launch { saveHave(c, spend, saved) } }, { saved -> c.scope.launch { c.settings.setSavedMoney(saved, System.currentTimeMillis()) } }) { on -> if (on) c.lock.handOver(); c.scope.launch { c.settings.setHides(Secret.BALANCE, on) } } },
            report = { place, nav -> Green(); ReportScreen(data, place, c.senders, nav, savePlan, noted, if (earns) ({ unlock {} }).takeIf { reveal != null && !c.lock.proved } else ({ salary {} })) },
            plan = { nav -> Green(); PlanScreen(data, c.senders, c.db, c.scope, nav, limit) },
            split = { place, nav -> Green(); SplitScreen(data, place, c.senders, c.db, c.scope, nav, savePlan) },
            bill = { place, nav -> Green(); BillScreen(data, place, c.senders, c.db, c.scope, nav) },
            billForm = { place, nav -> BillForm(data, place, c.senders, c.db, c.scope, nav) },
            daily = { place, nav -> Green(); DailyForm(data, place, c.senders, c.db, c.scope, nav, setEvening) },
            daysOff = { nav -> Green(); DaysOffPage(data, c.db, c.scope, nav) },
            asks = { nav -> Green(); AskPage(data, c.senders, c.db, nav, c.alerts::answeredDaily) },
            goal = { place, nav -> Green(); GoalScreen(data, place, c.db, nav) },
            goalForm = { place, nav -> GoalForm(data, place, c.db, c.scope, nav) },
            photo = { place, nav -> Green(); PhotoScreen(data, place, c.senders, c.db, nav) },
            event = { place, nav -> Green(); EventScreen(data, place, c.senders, c.db, c.scope, nav) },
            receiver = { place, nav -> Green(); ReceiverScreen(data, place, c.senders, c.db, c.scope, nav) },
            people = { nav -> Green(); PeopleScreen(data, c.senders, c.db, c.scope, nav) },
            loan = { place, nav -> Green(); LoanScreen(data, place, c.senders, c.db, c.scope, nav) },
            settings = { place, nav -> Green(); SettingsScreen(data, place, c.senders, c.db, c.settings, c.backups, c.nightly, c.updates, c.alerts, c.scope, readsSms, ask, ::openAppInfo, nav, limit, onReports = reports(nav), onOpen = c.lock::open, onTime = setEvening) { bank, on ->
                c.scope.launch {
                    c.settings.setBank(bank, on)
                    if (on && readsSms) c.sync.catchUp(c.alerts::fake)
                }
            } },
            asked = toOpen, onAsked = { toOpen = null },
        )
        // Once, on the first Home, when the setup page has faded. Android's own box says enough. Before Android 13 they're on already
        val tellAsked = c.settings.tellAsked.collectAsState(null).value
        val ready = tellAsked == false && !tells && page == Step.MAIN
        LaunchedEffect(ready) {
            if (!ready) return@LaunchedEffect
            if (Build.VERSION.SDK_INT >= 33) {
                boxUp = true
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            c.settings.setTellAsked()
        }
        // Then the tour, once that's answered
        val tour = c.settings.tourWaits.collectAsState(false).value && tellAsked != null && !ready && !boxUp && page == Step.MAIN && toOpen == null
        // Turning the phone comes here again, with the tour still on
        LaunchedEffect(tour) { if (tour && !c.tour.on) c.tour.start() }
        if (c.tour.on) TourOver(c.tour, readsSms) {
            c.tour.end()
            c.scope.launch { c.settings.tourDone() }
        }
    }

    /** Recent apps shows a plain cover while the lock is on (R43). Before Android 13 the only way also blocks screenshots. */
    private fun cover(on: Boolean) = when {
        Build.VERSION.SDK_INT >= 33 -> setRecentsScreenshotEnabled(!on)
        on -> window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else -> window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private lateinit var fingerprint: BiometricPrompt

    private fun hasFinger() = BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    private fun askFingerprint(@StringRes otherwise: Int = R.string.pin_use, @StringRes title: Int = R.string.app_name, @StringRes small: Int = R.string.fingerprint_touch) = fingerprint.authenticate(
        BiometricPrompt.PromptInfo.Builder().setTitle(getString(title)).setSubtitle(getString(small))
            .setNegativeButtonText(getString(otherwise)).setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setConfirmationRequired(false).build(),
    )

    /** Shows the accounts you hide until you leave the app: after its PIN, or the phone's own lock while it has none. A phone with no lock warns first, as for your balances (R65). */
    private fun showAccounts(lock: Lock, pin: Boolean, shownAnyway: Boolean, then: () -> Unit) {
        val show = { lock.accounts = true; then() }
        if (lock.proved) show()
        else if (pin) proving = show
        else if (BiometricManager.from(this).canAuthenticate(PHONE_LOCK) == BiometricManager.BIOMETRIC_SUCCESS) {
            phoneAsked = show
            fingerprint.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(getString(R.string.account_ask)).setAllowedAuthenticators(PHONE_LOCK).build())
        } else if (shownAnyway) show() else warning = show
    }

    override fun onStop() {
        super.onStop()
        // Not when the screen only turned: with Right away that would lock it
        if (isChangingConfigurations) return
        box?.lock?.let { it.left(); it.accounts = false }
        // Whatever you changed here, its colour and language too
        box?.scope?.launch { applicationContext.redrawWidgets() }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { refresh() }
    }

    /** Each open: the first import once SMS is allowed, else the catch-up (R4), which also reads a new sender's 6 months (R6). */
    private suspend fun refresh(allowed: Boolean = false) {
        val c = container() ?: return
        c.lock.back(c.settings.lock.first().afterSeconds)
        // What the midnight job does, for a phone that keeps it from running
        c.scope.launch {
            planMidnight()
            planMorning()
            planEvening()
            c.db.addDaily(at = c.settings.eveningAt.first())
            c.db.cleanUp()
            c.nightly.run()
            if (c.settings.setupDone()) c.updates.daily()
        }
        hasSms = canReadSms()
        // Allowed, just now or on Android's own page
        if (allowed || step == Step.BLOCKED && hasSms) c.settings.endOwnWay()
        val own = c.settings.ownWay.first()
        readsSms = hasSms && !own
        tells = NotificationManagerCompat.from(this).areNotificationsEnabled()
        val asked = c.settings.smsAsked()
        // A restored backup's, which sets the screen up again
        c.settings.takeLanguage()?.let { if (it != AppCompatDelegate.getApplicationLocales().toLanguageTags()) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it)) }
        val imported = c.settings.firstImportDone()
        when {
            // Setup left halfway starts over the next time the app is opened (owner, 23 Dec); its SMS aren't read twice
            step == null && !c.settings.setupDone() -> step = Step.WELCOME
            // Back from another app: its own button goes on
            step in CHOOSING || step == Step.ASK && !allowed && (hasSms || !asked) -> {}
            // Its SMS stay unread until you ask for them
            own -> if (step == null) step = Step.MAIN
            // Restored on a new phone, which hasn't been asked for SMS yet (flow H3)
            step == null && !hasSms && !asked -> { fromBanner = true; step = Step.ASK }
            !hasSms -> if (step == null || step == Step.READING) step = Step.MAIN
            !imported -> {
                step = Step.READING
                c.scope.launch { c.sync.firstImport() }
            }
            else -> {
                if (step !in AFTER_IMPORT) step = if (c.settings.setupDone()) Step.MAIN else Step.ACCOUNTS
                c.scope.launch { c.sync.catchUp(c.alerts::fake); applicationContext.redrawWidgets() }
            }
        }
    }

    /** Built off the main thread: it parses the rule files and upgrades the database. Null, and the page that says so, when that failed (08, Q6). */
    private suspend fun container(): AppContainer? = box ?: withContext(Dispatchers.IO) {
        try {
            applicationContext.container
        } catch (e: Exception) {
            Log.w("TakaKothay", "not opened: ${e.javaClass.name}")
            null
        }
    }.also {
        box = it
        stopped = it == null
    }

    companion object {
        const val OPEN_BACKUP = "openBackup"
        const val OPEN_REPORT = "openReport"
        const val OPEN_BILL = "openBill"
        const val OPEN_WEEK = "openWeek"
        const val OPEN_PLAN = "openPlan"
        const val OPEN_DAILY = "openDaily"
        const val OPEN_LIMIT = "openLimit"
        const val OPEN_MONTH = "openMonth"
        private const val STEP = "step"
        /** A fingerprint or face, or the phone's own PIN, pattern or password. */
        private const val PHONE_LOCK = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        private const val FROM_BANNER = "fromBanner"
        private const val DRAFT = "draft"
        const val HAVE = "have"
        /** Coming back to the app stays on these. */
        private val CHOOSING = setOf(Step.WELCOME, Step.START, Step.MINE, Step.ASIDE, Step.NOW)
        private val AFTER_IMPORT = setOf(Step.ACCOUNTS, Step.MONTH, Step.CASH, Step.LOCK, Step.MAIN)
    }

    private fun openAppInfo() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
}

/** Flow A2's banner while SMS access is off; a tap shows the explanation again. */
@Composable
private fun SmsOff(onTap: () -> Unit) = Panel(padding = PaddingValues()) {
    Text(stringResource(R.string.sms_off_banner), Modifier.fillMaxWidth().clickable(onClick = onTap).padding(16.dp))
}
