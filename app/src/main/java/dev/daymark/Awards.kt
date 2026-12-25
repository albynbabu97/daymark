package dev.daymark

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*

internal data class Award(val name: String, val days: Long, val date: LocalDate = LocalDate.now())

internal fun fireBitmap(days: Long?): Bitmap {
    val bitmap = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val fire =
        Path().apply {
            moveTo(135f, 5f)
            cubicTo(185f, 15f, 242f, 81f, 224f, 132f)
            quadTo(257f, 115f, 258f, 78f)
            cubicTo(335f, 186f, 279f, 314f, 160f, 314f)
            cubicTo(26f, 314f, -9f, 169f, 79f, 83f)
            quadTo(72f, 125f, 102f, 140f)
            cubicTo(102f, 92f, 163f, 69f, 135f, 5f)
            close()
        }
    p.style = Paint.Style.STROKE
    p.strokeJoin = Paint.Join.ROUND
    p.strokeWidth = 8f
    p.color = Color.WHITE
    canvas.drawPath(fire, p)
    p.style = Paint.Style.FILL
    p.shader =
        LinearGradient(
            160f,
            0f,
            160f,
            310f,
            Color.rgb(255, 182, 40),
            Color.rgb(239, 66, 18),
            Shader.TileMode.CLAMP,
        )
    canvas.drawPath(fire, p)
    p.shader = null
    p.color = Color.rgb(255, 214, 95)
    canvas.drawPath(
        Path().apply {
            moveTo(160f, 99f)
            cubicTo(138f, 151f, 64f, 163f, 64f, 224f)
            cubicTo(64f, 334f, 255f, 333f, 255f, 224f)
            quadTo(254f, 181f, 214f, 162f)
            quadTo(214f, 179f, 198f, 187f)
            quadTo(201f, 144f, 160f, 99f)
        },
        p,
    )
    val digits = days?.toString() ?: "•"
    p.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
    p.textAlign = Paint.Align.CENTER
    p.color = Color.rgb(60, 28, 15)
    p.textSize = 125f
    p.textSize *= minOf(1f, 170f / p.measureText(digits))
    canvas.drawText(digits, 160f, 218f - (p.ascent() + p.descent()) / 2, p)
    return bitmap
}

internal fun awardBitmap(
    award: Award,
    showName: Boolean,
    story: Boolean,
    night: Boolean,
    amber: Boolean = false,
): Bitmap {
    val height = if (story) 1920 else 1350
    val bitmap = Bitmap.createBitmap(1080, height, Bitmap.Config.ARGB_8888)
    val c = Canvas(bitmap)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val ink = if (night) Color.WHITE else Color.rgb(13, 52, 79)
    val blue = if (night) Color.rgb(170, 220, 246) else Color.rgb(35, 100, 142)
    val sea = if (amber) Color.rgb(105, 50, 29) else Color.rgb(25, 83, 120)
    val sky =
        if (amber) Color.rgb(255, 211, 137)
        else if (night) Color.rgb(6, 25, 47) else Color.rgb(202, 232, 245)
    val mist =
        if (amber) Color.rgb(255, 248, 226)
        else if (night) Color.rgb(51, 106, 138) else Color.rgb(249, 253, 255)
    val gold = Color.rgb(255, 201, 103)
    val top = (height - 1350) / 2f
    p.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), sky, mist, Shader.TileMode.CLAMP)
    c.drawPaint(p)
    p.shader = null
    c.translate(0f, top)
    fun label(
        text: String,
        y: Float,
        size: Float,
        color: Int,
        bold: Boolean = false,
        width: Float = 930f,
    ) {
        p.style = Paint.Style.FILL
        p.color = color
        p.textSize = size
        p.typeface =
            Typeface.create(if (bold) "sans-serif-black" else "sans-serif-medium", Typeface.NORMAL)
        p.textAlign = Paint.Align.CENTER
        val display =
            android.text.TextUtils.ellipsize(
                text,
                android.text.TextPaint(p),
                width,
                android.text.TextUtils.TruncateAt.END,
            )
        c.drawText(display.toString(), 540f, y, p)
    }
    for (i in 0..2) {
        val y = 1040f + i * 87f
        p.color =
            if (i == 2) sea else if (i == 1) Color.rgb(64, 130, 164) else Color.rgb(125, 177, 198)
        c.drawPath(
            Path().apply {
                moveTo(0f, y - 55f)
                cubicTo(240f, y - 170f + i * 100f, 310f, y + 130f, 580f, y + 10f)
                cubicTo(770f, y - 60f, 870f, y - 180f + i * 55f, 1080f, y - 85f)
                lineTo(1080f, height.toFloat())
                lineTo(0f, height.toFloat())
                close()
            },
            p,
        )
    }
    c.trail(0f, 975f, 1080f, 375f, 1f, night)
    label("D A Y M A R K", 108f, 37f, blue, true)
    // Two enamel ribbons and a fluted medal.
    for (side in listOf(-1, 1)) {
        c.save()
        c.rotate(side * 22f, 540f, 410f)
        p.color = if (side < 0) sea else Color.rgb(49, 115, 159)
        c.drawPath(
            Path().apply {
                moveTo(458f, 475f)
                lineTo(622f, 475f)
                lineTo(622f, 795f)
                lineTo(540f, 742f)
                lineTo(458f, 795f)
                close()
            },
            p,
        )
        c.restore()
    }
    p.color = gold
    c.drawPath(
        Path().apply {
            for (i in 0..95) {
                val a = i * Math.PI / 48
                val r = if (i % 2 == 0) 261f else 248f
                val x = 540f + r * kotlin.math.cos(a).toFloat()
                val y = 433f + r * kotlin.math.sin(a).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        },
        p,
    )
    p.shader =
        LinearGradient(
            540f,
            190f,
            540f,
            675f,
            Color.rgb(50, 123, 167),
            Color.rgb(9, 46, 80),
            Shader.TileMode.CLAMP,
        )
    c.drawCircle(540f, 433f, 238f, p)
    p.shader = null
    p.color = gold
    p.style = Paint.Style.STROKE
    p.strokeWidth = 3f
    c.drawCircle(540f, 433f, 222f, p)
    p.style = Paint.Style.FILL
    for (side in listOf(-1, 1)) {
        for (i in 0..7) {
            c.save()
            c.rotate(side * (60f + i * 14f), 540f, 433f)
            p.color = if (i % 2 == 0) gold else blue
            c.drawOval(532f, 91f + i % 3 * 12f, 548f, 139f, p)
            c.restore()
        }
    }
    label("✦", 330f, 68f, gold)
    val digits = award.days.toString()
    p.textSize = 200f
    p.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
    val numberSize = 200f * minOf(1f, 380f / p.measureText(digits))
    label(digits, 431f + numberSize * .35f, numberSize, Color.WHITE, true, 395f)
    label(if (award.days == 1L) "D A Y" else "D A Y S", 582f, 37f, gold)
    label("Streak award", 870f, 82f, ink, true)
    if (showName) label(award.name, 948f, 50f, ink)
    label(award.date.format(DateTimeFormatter.ofPattern("d MMMM yyyy")), 1280f, 39f, Color.WHITE)
    return bitmap
}

internal fun Context.shareAwardIntent(bitmap: Bitmap): Intent {
    val dir = File(cacheDir, "awards").apply { mkdirs() }
    dir.listFiles()
        ?.filter { System.currentTimeMillis() - it.lastModified() > 86400000L }
        ?.forEach { it.delete() }
    val file = File.createTempFile("daymark-", ".png", dir)
    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    val uri = FileProvider.getUriForFile(this, "$packageName.awards", file)
    return Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(contentResolver, "Streak award", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

@Composable
internal fun AwardSheet(award: Award, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showName by remember { mutableStateOf(false) }
    var story by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val defaultNight = coal != androidx.compose.ui.graphics.Color.White
    var theme by remember { mutableStateOf(if (defaultNight) "Midnight" else "Daylight") }
    val night = theme == "Midnight"
    val image by
        key(award, story, showName, theme) {
            produceState<Bitmap?>(null) {
                value =
                    withContext(Dispatchers.Default) {
                        awardBitmap(award, showName, story, night, theme == "Gold")
                    }
            }
        }
    Sheet(
        "Share streak",
        close,
        footer = {
            Button(
                {
                    val exact = image ?: return@Button
                    busy = true
                    scope.launch {
                        try {
                            val send =
                                withContext(Dispatchers.IO) { context.shareAwardIntent(exact) }
                            context.startActivity(Intent.createChooser(send, "Share streak"))
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            Toast.makeText(
                                    context,
                                    "Couldn’t share the award. Please try again.",
                                    Toast.LENGTH_SHORT,
                                )
                                .show()
                        } finally {
                            busy = false
                        }
                    }
                },
                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                enabled = image != null && !busy,
            ) {
                Text("Share image")
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().height(328.dp), contentAlignment = Alignment.Center) {
            image?.let {
                Image(
                    it.asImageBitmap(),
                    "${award.days} day streak award",
                    Modifier.fillMaxHeight(),
                )
            } ?: CircularProgressIndicator()
        }
        Choices(listOf("Daylight", "Midnight", "Gold"), theme) { theme = it }
        Choices(listOf("Post", "Story"), if (story) "Story" else "Post") { story = it == "Story" }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Include streak name", Modifier.weight(1f))
            Switch(showName, { showName = it }, enabled = !busy)
        }
    }
}
