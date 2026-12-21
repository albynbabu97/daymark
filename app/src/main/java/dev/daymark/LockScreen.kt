package dev.daymark

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlin.random.Random

@Composable
internal fun LockScreen(light: Boolean, unlock: ((String) -> Unit) -> Unit) {
    var message by remember { mutableStateOf("") }
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(1150, easing = FastOutSlowInEasing)) }
    val sky = if (light) Color(0xFFE4EAFF) else Color(0xFF09091A)
    val base = if (light) Color(0xFFF8F6FF) else Color(0xFF0B0914)
    val ink = if (light) Color(0xFF292144) else Color(0xFFFFF9F6)
    BoxWithConstraints(Modifier.fillMaxSize().background(base)) {
        val height = maxHeight
        val horizonHeight = minOf(height * .69f, maxWidth * 1.60f)
        Canvas(Modifier.fillMaxWidth().height(horizonHeight)) {
            landscape(light, sky, base, rise.value)
        }
        Column(
            Modifier.fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .heightIn(
                    min =
                        height -
                            WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() -
                            WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
                )
                .padding(horizontal = 26.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).background(Color(0xFF29203E), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painterResource(R.drawable.icon_mark),
                        null,
                        Modifier.size(36.dp).graphicsLayer {
                            scaleX = 1.26f
                            scaleY = 1.26f
                        },
                    )
                }
                Spacer(Modifier.width(9.dp))
                Text(
                    "Daymark",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-.8).sp,
                    color = ink,
                )
            }
            Spacer(Modifier.height((horizonHeight * .88f - 60.dp).coerceAtLeast(80.dp)))
            Spacer(Modifier.weight(1f))
            Column(
                Modifier.widthIn(max = 400.dp).fillMaxWidth().graphicsLayer {
                    translationY = (1 - rise.value) * 12.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "Welcome back",
                    fontSize = 37.sp,
                    lineHeight = 43.sp,
                    letterSpacing = (-1.55).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    message.ifEmpty { "Confirm your identity to continue." },
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = if (message.isEmpty()) muted else MaterialTheme.colorScheme.error,
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(32.dp))
                val gradient =
                    if (light) listOf(Color(0xFF6040AD), Color(0xFF403078))
                    else listOf(Color(0xFFE9DEFF), Color(0xFFC1ACFF))
                Button(
                    onClick = {
                        message = ""
                        unlock { message = it }
                    },
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = 62.dp)
                            .background(Brush.horizontalGradient(gradient), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = .34f), CircleShape),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = if (light) Color.White else Color(0xFF23163A),
                        ),
                ) {
                    Icon(Icons.Default.Lock, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Unlock Daymark", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

// Normalized coordinates keep the sun, ridge line and reflection aligned across screen sizes.
private fun DrawScope.landscape(light: Boolean, sky: Color, base: Color, rise: Float) {
    val w = size.width
    val h = size.height
    val unit = min(w, h)
    val c = Offset(w * .5f, h * .57f)
    val radius = unit * .176f
    val sun = c + Offset(0f, (1 - rise) * radius * .7f)
    val horizon = h * .698f
    val stars = Random(73)
    val gold = if (light) Color(0xFFFF8D52) else Color(0xFFFF8752)
    val veil = if (light) Color.White else Color(0xFFFFE2BD)
    drawRect(
        Brush.verticalGradient(
            0f to sky,
            .32f to if (light) Color(0xFFB3C6F5) else Color(0xFF27204C),
            .54f to if (light) Color(0xFFFFC9C2) else Color(0xFF935886),
            .7f to Color(0xFFFFB076),
            1f to base,
        )
    )
    drawRect(
        Brush.radialGradient(listOf(gold.copy(alpha = .88f), Color.Transparent), sun, unit * .5f)
    )
    repeat(86) {
        val p = Offset(stars.nextFloat() * w, stars.nextFloat() * h * .54f)
        val r = (.35f + stars.nextFloat() * .7f).dp.toPx()
        drawCircle(veil.copy(alpha = .2f + stars.nextFloat() * .6f), r, p)
    }
    for (scale in listOf(.295f, .406f)) {
        drawCircle(veil.copy(alpha = .29f), unit * scale, c, style = Stroke(.6.dp.toPx()))
    }
    for (i in 0..40) {
        val angle = PI * i / 40
        val v = Offset(-cos(angle).toFloat(), -sin(angle).toFloat())
        drawLine(
            veil.copy(alpha = if (i % 5 == 0) .78f else .32f),
            c + v * unit * .406f,
            c + v * unit * (if (i % 5 == 0) .385f else .398f),
            .8.dp.toPx(),
        )
    }
    val beacon = c + Offset(.7071f, -.7071f) * unit * .295f
    drawCircle(veil.copy(alpha = .22f), 7.dp.toPx(), beacon)
    drawCircle(veil, 3.dp.toPx(), beacon)
    drawCircle(
        Brush.verticalGradient(
            listOf(Color(0xFFFFFBE1), Color(0xFFFFCE70), gold),
            sun.y - radius,
            sun.y + radius,
        ),
        radius,
        sun,
    )
    fun ridge(path: Path, day: Long, night: Long) {
        path.lineTo(w, horizon)
        path.lineTo(0f, horizon)
        path.close()
        drawPath(path, Color(if (light) day else night))
    }
    ridge(
        Path().apply {
            moveTo(0f, h * .58f)
            cubicTo(w * .21f, h * .43f, w * .30f, h * .69f, w * .56f, h * .59f)
            cubicTo(w * .74f, h * .53f, w * .84f, h * .42f, w, h * .49f)
        },
        0xFFBC95B3,
        0xFF8E4B70,
    )
    ridge(
        Path().apply {
            moveTo(0f, h * .49f)
            cubicTo(w * .20f, h * .52f, w * .26f, h * .62f, w * .48f, h * .64f)
            cubicTo(w * .72f, h * .67f, w * .80f, h * .53f, w, h * .54f)
        },
        0xFF9688B5,
        0xFF543463,
    )
    ridge(
        Path().apply {
            moveTo(0f, h * .56f)
            cubicTo(w * .2f, h * .59f, w * .28f, h * .694f, w * .61f, h * .682f)
            cubicTo(w * .74f, h * .68f, w * .9f, h * .61f, w, h * .6f)
        },
        0xFF726FA2,
        0xFF302246,
    )
    drawRect(
        Brush.verticalGradient(
            listOf(
                if (light) Color(0xFFFFD4BF) else Color(0xFFC47D88),
                if (light) Color(0xFFA79FC9) else Color(0xFF453360),
                base,
            ),
            horizon,
            h,
        ),
        Offset(0f, horizon),
    )
    repeat(96) {
        val t = stars.nextFloat()
        val x = w * (.5f + (stars.nextFloat() - .5f) * (.13f + t * .24f))
        val y = horizon + t * h * .21f
        val length = w * (.004f + stars.nextFloat() * .055f)
        drawLine(
            veil.copy(alpha = (1 - t) * .75f),
            Offset(x - length, y),
            Offset(x + length, y),
            (.5f + stars.nextFloat()).dp.toPx(),
            StrokeCap.Round,
        )
    }
    val shore = if (light) Color(0xFF655F94) else Color(0xFF17142F)
    drawPath(
        Path().apply {
            moveTo(0f, h * .61f)
            quadraticBezierTo(w * .19f, h * .69f, w * .40f, h * .702f)
            lineTo(0f, h * .75f)
            close()
            moveTo(w, h * .555f)
            cubicTo(w * .85f, h * .58f, w * .79f, h * .68f, w * .59f, h * .715f)
            lineTo(w, h * .774f)
            close()
        },
        shore,
    )
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, base), h * .756f, h))
}
