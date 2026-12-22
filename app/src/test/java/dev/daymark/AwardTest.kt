package dev.daymark

import android.content.Intent
import android.graphics.BitmapFactory
import android.widget.FrameLayout
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AwardTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun sharesReadOnlyRenderedPng() {
        val a = ui.activity
        val award = Award("Personal routine", 17)
        val post = awardBitmap(award, false, false, false)
        assertTrue(post.sameAs(awardBitmap(award.copy(name = "Different"), false, false, false)))
        assertFalse(post.sameAs(awardBitmap(award, true, false, false)))
        assertEquals(1920, awardBitmap(award, false, true, true).height)
        val send = a.shareAwardIntent(post)
        val uri = send.clipData!!.getItemAt(0).uri!!
        assertEquals("content", uri.scheme)
        assertEquals(a.packageName + ".awards", uri.authority)
        assertEquals(uri, send.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java))
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/png", send.type)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, send.flags)
        val image = a.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) }
        assertEquals(1080, image.width)
        assertEquals(1350, image.height)
    }

    @Test
    fun fireShowsCurrentBestUnlessPrivate() {
        val a = ui.activity
        val data =
            History(emptyList(), emptyList(), 20)
                .card(
                    FireWidget::class.java,
                    listOf(
                        Counter(name = "Run", since = 3, best = 83),
                        Counter(name = "Read", since = 5),
                    ),
                )
        assertEquals("17", data.metric)
        ui.runOnIdle {
            fun description() =
                a.renderWidget(data, Tile.FIRE)
                    .apply(a, FrameLayout(a))
                    .contentDescription
                    .toString()
            assertEquals("Longest current streak, 17 days", description())
            try {
                a.preferences
                    .edit()
                    .putBoolean("lock", true)
                    .putString("widgetMode", "Private")
                    .apply()
                assertEquals("Open streaks", description())
            } finally {
                a.preferences.edit().remove("lock").remove("widgetMode").apply()
            }
        }
    }
}
