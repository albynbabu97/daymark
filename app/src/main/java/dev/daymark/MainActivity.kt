package dev.daymark

import android.content.*
import android.os.*
import android.widget.Toast
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.room.withTransaction
import java.time.*
import kotlinx.coroutines.*

class MainActivity : FragmentActivity() {
    val backups = Backups(this)
    internal val session
        get() = application as DaymarkApp

    private val exitPresses = ExitPresses()
    private var exitHint: Toast? = null
    private val permission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (!it) toast("Enable notifications in Android Settings for reminders")
        }

    fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    fun authenticate(
        error: (String) -> Unit = { if (it.isNotEmpty()) toast(it) },
        success: () -> Unit,
    ) {
        if (BiometricManager.from(this).canAuthenticate() != BiometricManager.BIOMETRIC_SUCCESS) {
            error("Check biometric access in Android Settings, then try again.")
            return
        }
        BiometricPrompt(
                this,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationError(code: Int, message: CharSequence) {
                        when (code) {
                            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                            BiometricPrompt.ERROR_USER_CANCELED,
                            BiometricPrompt.ERROR_CANCELED -> error("")
                            else -> error(message.toString())
                        }
                    }

                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult
                    ) = success()
                },
            )
            .authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Unlock Daymark")
                    .setNegativeButtonText("Cancel")
                    .build()
            )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("reading", backups.reading)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        session.returning()
        super.onStart()
    }

    override fun onPause() {
        if (!isChangingConfigurations && autoLock.timed) session.leaving()
        super.onPause()
    }

    internal var resumeCount by mutableIntStateOf(0)

    override fun onResume() {
        resumeCount++
        session.returning()
        super.onResume()
    }

    override fun onStop() {
        exitPresses.reset()
        exitHint?.cancel()
        if (!isChangingConfigurations) session.leaving()
        super.onStop()
    }

    fun updateRecentsPrivacy() {
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!locked)
    }

    override fun onCreate(state: Bundle?) {
        backups.reading = state?.getBoolean("reading") ?: false
        super.onCreate(state)
        enableEdgeToEdge()
        updateRecentsPrivacy()
        widgetEntry = intent.hasExtra("destination")
        selectedTab = intent.getIntExtra("destination", 0).coerceIn(0, 5)
        setContent {
            var light by remember { mutableStateOf(preferences.getBoolean("light", true)) }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
            val palette =
                if (light)
                    lightColorScheme(
                        background = Color(0xFFEAF3F5),
                        surface = Color.White,
                        primaryContainer = Color(0xFFD8EAF5),
                        secondaryContainer = Color(0xFFD8EAF5),
                        onSecondaryContainer = Color(0xFF14384F),
                        onSurface = Color(0xFF122632),
                        onBackground = Color(0xFF122632),
                        primary = Color(0xFF174F82),
                        onPrimary = Color.White,
                        outline = Color(0xFF576C82),
                        outlineVariant = Color(0xFF8D9FAF),
                        onPrimaryContainer = Color(0xFF103553),
                        secondary = Color(0xFF137465),
                        tertiary = Color(0xFFAD4C19),
                        onSurfaceVariant = Color(0xFF506572),
                    )
                else
                    darkColorScheme(
                        background = Color(0xFF081720),
                        primaryContainer = Color(0xFF284A68),
                        onPrimary = Color(0xFF08273D),
                        secondaryContainer = Color(0xFF284A68),
                        onSecondaryContainer = Color.White,
                        surface = Color(0xFF162333),
                        primary = Color(0xFF9ED7FF),
                        onSurface = Color(0xFFF2F7FF),
                        outline = Color(0xFFB5C7D8),
                        outlineVariant = Color(0xFF758DA4),
                        onPrimaryContainer = Color.White,
                        secondary = Color(0xFF70DFCE),
                        tertiary = Color(0xFFFFA874),
                        onSurfaceVariant = Color(0xFFBBD1DC),
                        onBackground = Color.White,
                    )
            MaterialTheme(colorScheme = palette) {
                Surface(
                    Modifier.fillMaxSize(),
                    color = palette.background,
                    contentColor = palette.onBackground,
                ) {
                    if (session.authenticated.value || !locked)
                        Home(light) { value ->
                            preferences.edit().putBoolean("light", value).apply()
                            light = value
                        }
                    else
                        LockScreen(light) { report ->
                            authenticate(report) { session.authenticated.value = true }
                        }
                }
            }
        }
    }

    private var widgetEntry = false
    private var widgetLaunch by mutableIntStateOf(0)
    private var selectedTab by mutableIntStateOf(0)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("destination")) {
            selectedTab = intent.getIntExtra("destination", 0).coerceIn(0, 5)
            widgetEntry = true
            widgetLaunch++
        }
    }

    @Composable
    fun Home(light: Boolean, changeTheme: (Boolean) -> Unit) {
        Updates(false)
        val db = database()
        val dao = db.store()
        val scope = rememberCoroutineScope()
        val habits by remember { dao.habits() }.collectAsState(emptyList())
        val marks by remember { dao.marks() }.collectAsState(emptyList())
        val counters by remember { dao.counters() }.collectAsState(emptyList())
        var now by remember { mutableStateOf(LocalDateTime.now()) }
        var day by remember(widgetLaunch) { mutableLongStateOf(now.toLocalDate().toEpochDay()) }
        val today = now.toLocalDate().toEpochDay()
        LaunchedEffect(Unit) {
            while (true) {
                delay(30000)
                if (day == now.toLocalDate().toEpochDay()) day = LocalDate.now().toEpochDay()
                now = LocalDateTime.now()
            }
        }
        val history = remember(habits, marks, today) { History(habits, marks, today) }
        LaunchedEffect(history, counters, light, resumeCount) {
            withContext(Dispatchers.IO) { refresh(this@MainActivity.history()) }
        }

        var quickEnabled by remember { mutableStateOf(preferences.getBoolean("quick", true)) }
        val release = remember {
            packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        }
        var preview by remember(widgetLaunch) { mutableStateOf(false) }
        var quick by remember(widgetLaunch) { mutableStateOf<Deck?>(null) }
        val savedGlow = remember { Animatable(0f) }
        var savedId by remember { mutableStateOf<String?>(null) }
        var editingCounter by remember { mutableStateOf<Counter?>(null) }
        var editor by remember { mutableStateOf<Habit?>(null) }
        LaunchedEffect(resumeCount, widgetLaunch) {
            if (resumeCount == 0) return@LaunchedEffect
            val fromWidget = widgetEntry
            widgetEntry = false
            val instant = LocalDateTime.now()
            if (day == today) day = instant.toLocalDate().toEpochDay()
            now = instant
            if (
                resumeCount > 0 &&
                    quickEnabled &&
                    selectedTab == 0 &&
                    day == instant.toLocalDate().toEpochDay() &&
                    quick == null &&
                    editor == null &&
                    !fromWidget
            ) {
                val pending = deck()
                val shown =
                    if (preferences.getString("quickRelease", null) == release)
                        preferences.getStringSet("quickShown", emptySet()).orEmpty()
                    else emptySet()
                if (
                    pending.cards.any { it.quickKey !in shown } &&
                        selectedTab == 0 &&
                        editor == null
                ) {
                    preview = false
                    quick = pending
                }
            }
        }
        val opened = quick
        if (opened != null) {
            if (opened.data.today != today) LaunchedEffect(today) { quick = null }
            else
                QuickCheck(opened, light, now, preview) { visible ->
                    preferences
                        .edit()
                        .putString("quickRelease", release)
                        .putStringSet(
                            "quickShown",
                            visible.cards.map { it.quickKey }.toSet() - visible.upcoming,
                        )
                        .apply()
                    quick = null
                    selectedTab = 0
                    day = today
                }
            return
        }
        val feedback = androidx.compose.ui.platform.LocalHapticFeedback.current
        var nickname by remember { mutableStateOf(preferences.getString("nickname", "").orEmpty()) }
        var haptics by remember { mutableStateOf(preferences.getBoolean("haptic", true)) }
        val add = { editor = Habit(name = "", start = day) }
        val edit: (Habit) -> Unit = { editor = it }
        val labels = listOf("Today", "Habits", "Streaks", "Calendar", "Insights", "Settings")
        val icons =
            listOf(
                R.drawable.nav_today,
                R.drawable.nav_habits,
                R.drawable.nav_streak,
                R.drawable.nav_calendar,
                R.drawable.nav_insights,
                R.drawable.nav_settings,
            )
        LaunchedEffect(selectedTab, day, editor, widgetLaunch) {
            exitPresses.reset()
            exitHint?.cancel()
        }
        BackHandler {
            when {
                selectedTab != 0 || day != today -> {
                    selectedTab = 0
                    day = today
                }
                exitPresses.confirm(SystemClock.elapsedRealtime()) -> {
                    exitHint?.cancel()
                    // Let onPause/onStop apply the chosen policy after the UI leaves.
                    // Keeping the task also avoids killing a live timed session on Back.
                    val keepSession = locked && autoLock != AutoLock.IMMEDIATE
                    if (!keepSession || !moveTaskToBack(true)) finishAndRemoveTask()
                }
                else -> {
                    exitHint?.cancel()
                    exitHint =
                        Toast.makeText(this, "Press back again to exit Daymark", Toast.LENGTH_SHORT)
                            .also { it.show() }
                }
            }
        }
        Box(
            Modifier.fillMaxSize()
                .daylight(light, now.hour)
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
        ) {
            // Keep the focused field above the raised tab icon while the keyboard is open.
            val keyboardOpen =
                WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
            AnimatedContent(
                targetState = selectedTab,
                modifier =
                    Modifier.fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                            )
                        )
                        .padding(bottom = tabBarBodyHeight + if (keyboardOpen) 32.dp else 0.dp),
                transitionSpec = {
                    val direction = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(175, 35)) +
                            slideInHorizontally(tween(210)) { direction * it / 18 })
                        .togetherWith(
                            fadeOut(tween(110)) +
                                slideOutHorizontally(tween(130)) { -direction * it / 28 }
                        )
                },
                label = "Tab",
            ) { page ->
                key(widgetLaunch) {
                    val pageScroll = rememberScrollState()
                    Column(
                        Modifier.fillMaxSize()
                            .verticalScroll(pageScroll)
                            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 44.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (page == 0 && day == today) DayPortrait(now.hour, now.minute)
                            else
                                Image(
                                    painterResource(R.drawable.icon_mark),
                                    null,
                                    Modifier.size(44.dp).background(Color(0xFF174F82), CircleShape),
                                )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Caption(day.label("EEEE, MMMM d"), muted)
                                Text(
                                    if (page == 0 && day == today) greeting(now.hour, nickname)
                                    else if (page == 0) "Schedule" else labels[page],
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-.6).sp,
                                )
                            }
                            if (page == 2)
                                Button(
                                    { editingCounter = Counter(name = "", since = today) },
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                ) {
                                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                                    Text("New")
                                }
                            if (page == 0 || page == 1)
                                IconButton(add, Modifier.glass(lilac, CircleShape)) {
                                    Icon(Icons.Default.Add, "Add habit")
                                }
                        }
                        if (page == 0 && day == today && quickEnabled) {
                            val due = history.pending(now.toLocalTime()).size
                            val later =
                                history.tasks(today).count {
                                    it.state == "Open" && !it.h.archived
                                } - due
                            Row(
                                Modifier.fillMaxWidth()
                                    .glass(lilac, RoundedCornerShape(18.dp))
                                    .clickable {
                                        scope.launch {
                                            val pending = deck(preview = true)
                                            if (selectedTab == 0 && editor == null) {
                                                preview = true
                                                quick = pending
                                            }
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Quick check-in", fontWeight = FontWeight.SemiBold)
                                    Caption(
                                        if (due + later == 0) "All caught up"
                                        else "$due due now · $later later"
                                    )
                                }
                                Text("Check in", fontWeight = FontWeight.SemiBold, color = lilac)
                                Icon(Icons.Default.KeyboardArrowRight, null, tint = lilac)
                            }
                        }
                        when (page) {
                            0,
                            3 -> {
                                if (day != today)
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        FilledTonalButton({ day -= 7 }) { Text("‹ Week") }
                                        FilledTonalButton({ day = today }) { Text("Today") }
                                        FilledTonalButton({ day += 7 }) { Text("Week ›") }
                                    }
                                if (page == 3) Month(history, day) { day = it }
                                else Week(day) { day = it }
                                val tasks =
                                    history.tasks(day).sortedBy {
                                        listOf(
                                                "Morning",
                                                "Afternoon",
                                                "Evening",
                                                "Bedtime",
                                                "Any time",
                                            )
                                            .indexOf(it.group())
                                    }
                                if (page == 0) Dashboard(day, tasks, add, edit) { selectedTab = 1 }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.weight(1f)) {
                                        Title(
                                            if (page == 0) "Schedule" else day.label("EEEE, MMM d")
                                        )
                                    }
                                }
                                val skipped = habits.filter { !it.archived && it.skipped(day) }
                                if (tasks.isEmpty() && skipped.isEmpty())
                                    Caption("Nothing scheduled for this day.")
                                for (habit in skipped) {
                                    Panel(lilac, Modifier.fillMaxWidth()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Caption("Day off · ${day.label("MMM d")}")
                                                Title(habit.name)
                                            }
                                            OutlinedButton({
                                                val restored = habit.undoSkip(day)
                                                scope.launch { dao.save(restored) }
                                            }) {
                                                Text("Undo skip")
                                            }
                                        }
                                    }
                                }
                                var hide by remember(day) { mutableStateOf(false) }
                                if (page == 0) {
                                    SunriseStatus(history, tasks, now, day)
                                    if (tasks.any { it.state == "Done" })
                                        OutlinedButton({ hide = !hide }) {
                                            Text(if (hide) "Show completed" else "Hide completed")
                                        }
                                }
                                val visible = tasks.filterNot { hide && it.state == "Done" }
                                visible.forEachIndexed { index, t ->
                                    if (
                                        page == 0 &&
                                            visible.getOrNull(index - 1)?.group() != t.group()
                                    )
                                        Caption(t.group(), lilac)
                                    fun complete(checked: Boolean) {
                                        if (haptics)
                                            feedback.performHapticFeedback(
                                                androidx.compose.ui.hapticfeedback
                                                    .HapticFeedbackType
                                                    .LongPress
                                            )
                                        scope.launch {
                                            if (checked) dao.save(t.mark("Done"))
                                            else dao.remove(t.mark(""))
                                        }
                                    }

                                    Panel(
                                        when (t.state) {
                                            "Done" -> mint
                                            "Missed" -> orange
                                            else -> lilac
                                        },
                                        Modifier.fillMaxWidth()
                                            .then(
                                                if (day == today && t.state == "Open")
                                                    Modifier.swipeCheck(
                                                        t,
                                                        { complete(true) },
                                                        {
                                                            if (
                                                                t.slot.isNotEmpty() &&
                                                                    t.slot <=
                                                                        LocalTime.now()
                                                                            .toString()
                                                                            .take(5)
                                                            ) {
                                                                snooze(t)
                                                                toast("Snoozed for 10 minutes")
                                                            } else
                                                                toast(
                                                                    "Snooze is available after an alert is due"
                                                                )
                                                        },
                                                    )
                                                else Modifier
                                            )
                                            .animateContentSize(tween(185))
                                            .savedPulse(t.h.id == savedId, savedGlow),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                t.h.symbol(),
                                                Modifier.background(
                                                        lilac.copy(alpha = .07f),
                                                        CircleShape,
                                                    )
                                                    .padding(8.dp),
                                                fontSize = 22.sp,
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f).clickable { edit(t.h) }) {
                                                Caption(
                                                    t.h.kind +
                                                        "   /   " +
                                                        t.slot.ifEmpty { "Any time" }
                                                )
                                                Title(t.h.name)
                                                if (t.h.note.isNotBlank()) Text(t.h.note)
                                            }
                                            if (day <= today)
                                                Checkbox(
                                                    t.state == "Done",
                                                    { checked -> complete(checked) },
                                                )
                                        }
                                        TaskExtras(t, history, dao, haptics)
                                        val canSkip =
                                            !t.h.archived &&
                                                visible.indexOfFirst { it.h.id == t.h.id } ==
                                                    index &&
                                                tasks.none {
                                                    it.h.id == t.h.id &&
                                                        (it.amount > 0 || it.state == "Frozen")
                                                }
                                        if (
                                            canSkip ||
                                                (day == today &&
                                                    t.state in listOf("Open", "Missed"))
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (canSkip)
                                                    OutlinedButton({
                                                        val holiday = t.h.skipDay(t.day)
                                                        scope.launch { dao.save(holiday) }
                                                    }) {
                                                        Text("Skip day")
                                                    }
                                                if (
                                                    day == today &&
                                                        t.state in listOf("Open", "Missed")
                                                )
                                                    OutlinedButton({
                                                        scope.launch {
                                                            if (t.state == "Missed")
                                                                dao.remove(t.mark(""))
                                                            else dao.save(t.mark("Missed"))
                                                        }
                                                    }) {
                                                        Text(
                                                            if (t.state == "Open") "Mark missed"
                                                            else "Undo missed",
                                                            color = orange,
                                                        )
                                                    }
                                            }
                                        }
                                        if (day < today && t.state == "Missed")
                                            Caption("Missed", orange)
                                    }
                                }
                                if (page == 0) Heat(history)
                            }
                            1 -> {
                                if (habits.isEmpty()) Button(add) { Text("New habit") }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val ordered =
                                        habits.sortedWith(
                                            compareBy<Habit> { it.archived }.thenBy { it.rank ?: 0 }
                                        )
                                    ordered.forEachIndexed { pos, h ->
                                        Row(
                                            Modifier.fillMaxWidth()
                                                .savedPulse(h.id == savedId, savedGlow)
                                                .glass(lilac, RoundedCornerShape(18.dp))
                                                .clickable { edit(h) }
                                                .padding(horizontal = 14.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Text(
                                                h.symbol(),
                                                Modifier.background(
                                                        lilac.copy(alpha = .09f),
                                                        CircleShape,
                                                    )
                                                    .padding(7.dp),
                                                fontSize = 19.sp,
                                            )
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    h.name,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2,
                                                    overflow =
                                                        androidx.compose.ui.text.style.TextOverflow
                                                            .Ellipsis,
                                                )
                                                val schedule =
                                                    when {
                                                        h.archived -> "Archived"
                                                        h.pausedOn(today) -> "Paused"
                                                        h.weekly != null ->
                                                            "${h.weekly} days / week"
                                                        h.rule == "Once" ->
                                                            h.start.date().toString()
                                                        h.interval == 1 && h.rule == "Days" ->
                                                            "Daily"
                                                        else ->
                                                            "Every ${h.interval} ${h.rule.lowercase()}"
                                                    }
                                                Text(
                                                    "$schedule · " + h.times.ifEmpty { "Any time" },
                                                    fontSize = 13.sp,
                                                    lineHeight = 18.sp,
                                                    color = muted,
                                                    maxLines = 1,
                                                    overflow =
                                                        androidx.compose.ui.text.style.TextOverflow
                                                            .Ellipsis,
                                                )
                                            }
                                            if (pos > 0 && ordered[pos - 1].archived == h.archived)
                                                IconButton({
                                                    val reordered =
                                                        ordered.toMutableList().apply {
                                                            add(pos - 1, removeAt(pos))
                                                        }
                                                    scope.launch {
                                                        db.withTransaction {
                                                            reordered.forEachIndexed { i, item ->
                                                                dao.save(item.copy(rank = i))
                                                            }
                                                        }
                                                    }
                                                }) {
                                                    Icon(
                                                        Icons.Default.KeyboardArrowUp,
                                                        "Move ${h.name} up",
                                                        tint = lilac,
                                                    )
                                                }
                                            Icon(
                                                Icons.Default.KeyboardArrowRight,
                                                null,
                                                tint = muted,
                                            )
                                        }
                                    }
                                }
                            }
                            2 ->
                                Streaks(history, counters, dao, editingCounter, pageScroll) {
                                    editingCounter = it
                                }
                            4 ->
                                Insights(history) {
                                    day = it
                                    selectedTab = 3
                                }
                            5 -> {
                                Settings(light, changeTheme, history, now)
                                Panel(lilac, Modifier.fillMaxWidth()) {
                                    Title("Personal touches")
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Title("Quick check-in")
                                            Caption("Show pending check-ins when you open Daymark.")
                                        }
                                        Switch(
                                            quickEnabled,
                                            {
                                                quickEnabled = it
                                                preferences
                                                    .edit()
                                                    .putBoolean("quick", it)
                                                    .remove("quickShown")
                                                    .apply()
                                            },
                                        )
                                    }
                                    Field("Greeting name", nickname) {
                                        nickname = it.take(28)
                                        preferences.edit().putString("nickname", nickname).apply()
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Check-in haptics", Modifier.weight(1f))
                                        Switch(
                                            haptics,
                                            {
                                                haptics = it
                                                preferences.edit().putBoolean("haptic", it).apply()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter)) {
                BottomTabs(labels, icons, selectedTab) {
                    selectedTab = it
                    if (it == 0) day = today
                }
            }
        }
        editor?.let { h ->
            Editor(
                h,
                history,
                habits.any { it.id == h.id },
                { editor = null },
                { updated ->
                    scope.launch {
                        // Saving and registering alarms must finish even if the lock screen
                        // replaces Home.
                        withContext(NonCancellable + Dispatchers.IO) {
                            dao.save(updated)
                            applicationContext.scheduleAlerts(applicationContext.history())
                        }
                        savedId = updated.id
                        savedGlow.snapTo(1f)
                        savedGlow.animateTo(0f, tween(500))
                        savedId = null
                    }
                    if (
                        (updated.times.isNotEmpty() ||
                            updated.stock != null ||
                            updated.expiry != null) && Build.VERSION.SDK_INT >= 33
                    )
                        permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    editor = null
                },
                {
                    scope.launch {
                        db.withTransaction {
                            dao.clear(h.id)
                            dao.remove(h)
                        }
                    }
                    editor = null
                },
            )
        }
    }
}

private fun Modifier.savedPulse(
    active: Boolean,
    amount: Animatable<Float, AnimationVector1D>,
): Modifier =
    if (!active) this
    else
        graphicsLayer {
            scaleX = 1f - .035f * amount.value
            scaleY = scaleX
            alpha = 1f - .28f * amount.value
        }
