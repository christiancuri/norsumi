package com.norsumi.app.store

import android.Manifest
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Insets
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.WindowInsets
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.work.Configuration
import androidx.work.WorkManager
import com.norsumi.app.MainActivity
import com.norsumi.app.NorsumiApplication
import com.norsumi.app.R
import com.norsumi.app.data.settings.ThemeMode
import java.io.File
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Robolectric does not run the initializer that WorkManager declares in the manifest. */
class StoreApplication : NorsumiApplication() {
    override fun onCreate() {
        WorkManager.initialize(this, Configuration.Builder().build())
        super.onCreate()
    }
}

/**
 * Makes every picture of the Play listing. The screens are the app's own, run by Robolectric in demo mode, whose content
 * is invented. Only the status bar and the gesture bar are drawn here, since those belong to Android and not to the app.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// 432 x 768 dp at 400 dpi is exactly 1080 x 1920.
@Config(sdk = [35], application = StoreApplication::class, qualifiers = "en-rUS-w432dp-h768dp-notnight-400dpi")
class StoreGraphicsTest {
    private val container get() = (RuntimeEnvironment.getApplication() as NorsumiApplication).container
    private val out = File(System.getProperty("store.out")!!)

    private val demo = object : ExternalResource() {
        override fun before() = runBlocking {
            shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
            container.settings.setDemoMode(true)
            container.settings.setPermissionsOnboarded(true)
            container.settings.setTheme(ThemeMode.Light)
            Unit
        }
    }
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(demo).around(rule)

    @Test
    fun listings() {
        val shots = linkedMapOf<String, Bitmap>()
        repeat(3) { settle() }
        // Twice: a picture often shows only the second time its screen is drawn. The second round replaces the first.
        repeat(2) {
            runBlocking { container.settings.setTheme(ThemeMode.Light) }
            tap("Library")
            shots["1-library"] = capture()
            tap("Forno Aurora: wood-fired pizza")
            shots["2-details"] = capture(dark = true) // The picture sits on black in both themes.
            back()
            tap("Settings")
            // Scrolled into view it can still be under the tab bar, so no touch.
            rule.onNode(hasText("Clean up screenshots")).performSemanticsAction(SemanticsActions.OnClick)
            repeat(2) { settle() }
            shots["3-clean-up"] = capture()
            back()
            tap("Categories")
            shots["4-categories"] = capture()
            tap("Search")
            rule.onNode(hasSetTextAction()).performTextReplacement("pizza")
            shots["5-search"] = capture()
            tap("Library")
            runBlocking { container.settings.setTheme(ThemeMode.Dark) }
            shots["6-library-dark"] = capture(dark = true)
        }

        // A screen that did not open leaves the one before in its place.
        assertEquals("Two shots show the same screen", shots.size, shots.values.distinctBy { it.pixels().contentHashCode() }.size)
        // Until its picture loads, a card is one block of a strong color.
        for ((name, shot) in shots) {
            val block = shot.pixels().toList().groupingBy { it }.eachCount()
                .filterKeys { maxOf(Color.red(it), Color.green(it), Color.blue(it)) - minOf(Color.red(it), Color.green(it), Color.blue(it)) > 120 }
                .values.maxOrNull() ?: 0
            assertTrue("A picture did not load in $name", block < 1080 * 1920 / 10)
        }
        for (language in listOf("en-US", "pt-BR")) shots.forEach { (name, shot) -> save(shot, "$language/screenshots/$name.png", 1080, 1920) }
        val library = shots.getValue("1-library")
        save(feature(library, "Every screenshot,", "remembered.", "Named, filed and easy to find again."), "en-US/feature-graphic.png", 1024, 500)
        save(feature(library, "Todo print,", "lembrado.", "Com título, organizado e fácil de achar."), "pt-BR/feature-graphic.png", 1024, 500)
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun tap(text: String) {
        rule.onAllNodesWithText(text).onFirst().performClick()
        settle()
    }

    /** The demo content comes through background threads, so real time has to pass as well. */
    private fun settle() = repeat(20) {
        Thread.sleep(60)
        rule.mainClock.advanceTimeBy(100)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
    }

    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    private fun capture(dark: Boolean = false): Bitmap {
        val activity = rule.activity
        val dp = activity.resources.displayMetrics.density
        rule.runOnUiThread {
            activity.window.decorView.dispatchApplyWindowInsets(
                WindowInsets.Builder()
                    .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, (28 * dp).toInt(), 0, 0))
                    .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, (24 * dp).toInt()))
                    .build(),
            )
        }
        settle()
        val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(activity.window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(PixelCopy.SUCCESS, result)
        systemBars(activity, Canvas(bitmap), dark)
        return bitmap
    }

    /** What Android shows around the app: the time, the signal, a full battery and the gesture bar. */
    private fun systemBars(activity: Activity, canvas: Canvas, dark: Boolean) {
        val dp = activity.resources.displayMetrics.density
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) 0xFFF2F3F7.toInt() else 0xFF14161F.toInt() }
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.textSize = 14 * dp
        val time = "9:41"
        canvas.drawText(time, 20 * dp, 19f * dp, paint)
        val right = 432 * dp - 20 * dp
        canvas.drawRoundRect(RectF(right - 8 * dp, 7 * dp, right, 19 * dp), 1.5f * dp, 1.5f * dp, paint)
        canvas.drawRect(right - 5.5f * dp, 5.5f * dp, right - 2.5f * dp, 7.5f * dp, paint)
        canvas.drawPath(Path().apply {
            moveTo(right - 13 * dp, 7 * dp); lineTo(right - 13 * dp, 19 * dp); lineTo(right - 25 * dp, 19 * dp); close()
        }, paint)
        canvas.drawArc(RectF(right - 47 * dp, 7 * dp, right - 23 * dp, 31 * dp), 232f, 76f, true, paint)
        val middle = 216 * dp
        val bottom = 768 * dp
        canvas.drawRoundRect(RectF(middle - 54 * dp, bottom - 12 * dp, middle + 54 * dp, bottom - 8 * dp), 2 * dp, 2 * dp, paint)
    }

    private fun feature(screen: Bitmap, line1: String, line2: String, small: String): Bitmap {
        val context = RuntimeEnvironment.getApplication()
        val bitmap = Bitmap.createBitmap(1024, 500, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.shader = LinearGradient(0f, 0f, 1024f, 500f, 0xFF4F8CFF.toInt(), 0xFF1B4FE0.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 1024f, 500f, paint)
        paint.shader = null

        context.getDrawable(R.drawable.ic_elephant_mark)!!.apply { setBounds(52, 44, 140, 132); draw(canvas) }
        fun text(value: String, y: Float, size: Float, font: Int, color: Int = Color.WHITE, x: Float = 64f) {
            paint.typeface = context.resources.getFont(font)
            paint.textSize = size
            paint.color = color
            canvas.drawText(value, x, y, paint)
        }
        text("norsumi", 100f, 36f, R.font.geist_semibold, x = 152f)
        text(line1, 238f, 72f, R.font.instrument_serif_regular)
        text(line2, 312f, 72f, R.font.instrument_serif_italic)
        text(small, 368f, 23f, R.font.geist_regular, 0xFFE3ECFF.toInt())

        // The phone runs off the bottom edge, so the part that shows stays large enough to read.
        val width = 268f
        val phone = RectF(692f, 58f, 692f + width, 58f + width * 1920 / 1080)
        val frame = RectF(phone).apply { inset(-9f, -9f) }
        paint.color = 0xFF0B0E1A.toInt()
        paint.setShadowLayer(36f, 0f, 14f, 0x55000000)
        canvas.drawRoundRect(frame, 39f, 39f, paint)
        paint.clearShadowLayer()
        canvas.clipPath(Path().apply { addRoundRect(phone, 30f, 30f, Path.Direction.CW) })
        canvas.drawBitmap(smaller(screen, 4), null, phone, paint)
        return bitmap
    }

    /** Halving first keeps small text clean. */
    private fun smaller(bitmap: Bitmap, times: Int): Bitmap =
        if (times <= 2) bitmap.scaled(2) else smaller(bitmap.scaled(2), times / 2)
    private fun Bitmap.scaled(by: Int) = Bitmap.createScaledBitmap(this, width / by, height / by, true)


    /** Google wants no transparency here. */
    private fun save(bitmap: Bitmap, name: String, width: Int, height: Int) {
        assertEquals(width to height, bitmap.width to bitmap.height)
        bitmap.setHasAlpha(false)
        File(out, name).apply { parentFile!!.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
