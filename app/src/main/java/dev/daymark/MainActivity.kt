package dev.daymark

import android.os.*
import android.view.WindowManager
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
    private var access by mutableStateOf(false)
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

    override fun onStop() {
        super.onStop()
        if (locked) access = false
    }

    override fun onCreate(state: Bundle?) {
        backups.reading = state?.getBoolean("reading") ?: false
        super.onCreate(state)
        enableEdgeToEdge()
        access = !locked
        if (locked) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        selectedTab = intent.getIntExtra("destination", 0).coerceIn(0, 5)
        setContent {
            var light by remember { mutableStateOf(preferences.getBoolean("light", false)) }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
            val palette =
                if (light)
                    lightColorScheme(
                        background = Color(0xFFF6F5FA),
                        surface = Color.White,
                        primary = Color(0xFF6039A2),
                        secondary = Color(0xFF006747),
                        tertiary = Color(0xFFAB3F0B),
                        onSurfaceVariant = Color(0xFF514D5C),
                    )
                else
                    darkColorScheme(
                        background = Color.Black,
                        surface = Color(0xFF151519),
                        primary = Color(0xFFC3AAFF),
                        secondary = Color(0xFF64E7AE),
                        tertiary = Color(0xFFFFA064),
                        onSurfaceVariant = Color(0xFFB6B3BE),
                        onBackground = Color.White,
                    )
            MaterialTheme(colorScheme = palette) {
                Surface(
                    Modifier.fillMaxSize(),
                    color = palette.background,
                    contentColor = palette.onBackground,
                ) {
                    if (access)
                        Home(light) { value ->
                            preferences.edit().putBoolean("light", value).apply()
                            light = value
                        }
                    else LockScreen(light) { report -> authenticate(report) { access = true } }
                }
            }
        }
    }

    private var widgetLaunch by mutableIntStateOf(0)
    private var selectedTab by mutableIntStateOf(0)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("destination")) {
            selectedTab = intent.getIntExtra("destination", 0).coerceIn(0, 5)
            widgetLaunch++
        }
    }

    @Composable
    fun Home(light: Boolean, changeTheme: (Boolean) -> Unit) {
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
        LaunchedEffect(history, counters, light) {
            withContext(Dispatchers.IO) { refresh(this@MainActivity.history()) }
        }

        val savedGlow = remember { Animatable(0f) }
        var savedId by remember { mutableStateOf<String?>(null) }
        var editor by remember { mutableStateOf<Habit?>(null) }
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
        BackHandler(selectedTab != 0 || day != today) {
            selectedTab = 0
            day = today
        }
        Column(
            Modifier.fillMaxSize().daylight(light).safeDrawingPadding().padding(horizontal = 18.dp)
        ) {
            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.weight(1f).fillMaxWidth(),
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
                    Column(
                        Modifier.fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Caption(day.label("EEEE, MMMM d"), muted)
                                Text(
                                    if (page == 0)
                                        when (now.hour) {
                                            in 0..11 -> "Good morning"
                                            in 12..17 -> "Good afternoon"
                                            else -> "Good evening"
                                        }
                                    else labels[page],
                                    fontSize = 31.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = (-1).sp,
                                )
                            }
                            if (page == 0 || page == 1)
                                IconButton(add, Modifier.glass(lilac, CircleShape)) {
                                    Icon(Icons.Default.Add, "Add habit")
                                }
                        }
                        when (page) {
                            0,
                            3 -> {
                                if (page == 3 || day != today)
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        TextButton({ day -= 7 }) { Text("‹ Week") }
                                        TextButton({ day = today }) { Text("Today") }
                                        TextButton({ day += 7 }) { Text("Week ›") }
                                    }
                                if (page == 3) Month(history, day) { day = it }
                                else Week(day) { day = it }
                                val tasks = history.tasks(day)
                                if (page == 0) Dashboard(history, day, tasks, add, edit)
                                Title(if (page == 0) "Schedule" else day.label("EEEE, MMM d"))
                                if (tasks.isEmpty())
                                    Caption("Nothing scheduled. Add a habit to get started.")
                                tasks.forEach { t ->
                                    Panel(
                                        when (t.state) {
                                            "Done" -> mint
                                            "Missed" -> orange
                                            else -> lilac
                                        },
                                        Modifier.fillMaxWidth()
                                            .animateContentSize(tween(185))
                                            .savedPulse(t.h.id == savedId, savedGlow),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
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
                                                    { checked ->
                                                        scope.launch {
                                                            if (checked) dao.save(t.mark("Done"))
                                                            else dao.remove(t.mark(""))
                                                        }
                                                    },
                                                )
                                        }
                                        if (t.state != "Done" && day <= today)
                                            TextButton(
                                                {
                                                    scope.launch {
                                                        if (t.state == "Missed")
                                                            dao.remove(t.mark(""))
                                                        else dao.save(t.mark("Missed"))
                                                    }
                                                },
                                                enabled = day == today,
                                            ) {
                                                Text(
                                                    if (t.state == "Open") "Mark missed"
                                                    else if (day == today) "Missed • undo"
                                                    else "Missed",
                                                    color = orange,
                                                )
                                            }
                                    }
                                }
                            }
                            1 -> {
                                Button(add) { Text("New habit") }
                                habits
                                    .sortedBy { it.archived }
                                    .forEach { h ->
                                        Panel(
                                            if (h.archived) muted else lilac,
                                            Modifier.fillMaxWidth()
                                                .savedPulse(h.id == savedId, savedGlow)
                                                .clickable { edit(h) },
                                        ) {
                                            Caption(if (h.archived) "Archived" else h.kind)
                                            Title(h.name)
                                            Text(
                                                if (h.rule == "Once") h.start.date().toString()
                                                else "Every ${h.interval} ${h.rule.lowercase()}"
                                            )
                                            Caption(h.times.ifEmpty { "Any time" })
                                        }
                                    }
                            }
                            2 -> Streaks(history, counters, dao)
                            4 ->
                                Insights(history) {
                                    day = it
                                    selectedTab = 3
                                }
                            5 -> Settings(light, changeTheme)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .glass(lilac, CircleShape)
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                labels.forEachIndexed { i, label ->
                    val active = i == selectedTab
                    val fill by
                        animateColorAsState(
                            if (active) lilac else Color.Transparent,
                            tween(185),
                            label = "Tab background",
                        )
                    val ink by
                        animateColorAsState(
                            if (active) MaterialTheme.colorScheme.onPrimary else muted,
                            tween(185),
                            label = "Tab icon",
                        )
                    val iconScale by
                        animateFloatAsState(
                            if (active) 1.07f else .96f,
                            tween(185),
                            label = "Tab emphasis",
                        )
                    IconButton(
                        {
                            selectedTab = i
                            if (i == 0) day = today
                        },
                        Modifier.background(fill, CircleShape),
                    ) {
                        Icon(
                            painterResource(icons[i]),
                            label,
                            modifier =
                                Modifier.graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                            tint = ink,
                        )
                    }
                }
            }
        }
        editor?.let { h ->
            Editor(
                h,
                habits.any { it.id == h.id },
                { editor = null },
                { updated ->
                    scope.launch {
                        dao.save(updated)
                        savedId = updated.id
                        savedGlow.snapTo(1f)
                        savedGlow.animateTo(0f, tween(500))
                        savedId = null
                    }
                    if (updated.times.isNotEmpty() && Build.VERSION.SDK_INT >= 33)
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
