package com.vknxworks.diagctrl.ui.tests

import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.data.diag.Detail
import com.vknxworks.diagctrl.data.diag.DeviceInfo
import com.vknxworks.diagctrl.data.diag.Fmt
import com.vknxworks.diagctrl.ui.diag.DetailGroup
import com.vknxworks.diagctrl.ui.diag.Explain
import com.vknxworks.diagctrl.ui.diag.JudgeButtons
import com.vknxworks.diagctrl.ui.diag.WidePrimary

/**
 * A screen-filling window over everything, system bars hidden, for the colour, touch and multi-touch tests.
 * [bright] turns the screen to full brightness while it shows. Back closes it.
 */
@Composable
fun FullScreen(onClose: () -> Unit, bright: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        DisposableEffect(window) {
            if (window != null) {
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                window.setDimAmount(0f)
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    if (bright) screenBrightness = 1f
                }
                WindowCompat.getInsetsController(window, view).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.systemBars())
                }
            }
            onDispose { }
        }
        BackHandler(onBack = onClose)
        Box(Modifier.fillMaxSize(), content = content)
    }
}

private val DISPLAY_COLOURS = listOf(
    Color.Red, Color.Green, Color.Blue, Color.White, Color.Black, Color(0xFF808080), Color(0xFF202020),
)

/**
 * Plain colours over the whole screen at full brightness, one per tap: dead or stuck pixels, lines, colour
 * tints and burn-in show up against them. Then a smooth grey gradient for banding.
 */
@Composable
fun DisplayTest(host: TestHost) {
    val context = LocalContext.current
    val texts = LocalResources.current
    var step by remember { mutableIntStateOf(-1) }
    var seen by remember { mutableStateOf(false) }
    val steps = DISPLAY_COLOURS.size + 1
    val details = remember {
        listOfNotNull(
            DeviceInfo.display(context)?.let { Detail(texts.getString(R.string.d_display), it) },
            DeviceInfo.refreshRates(context)?.let { Detail(texts.getString(R.string.d_refresh), it) },
        )
    }
    DetailGroup(null, details)
    if (step >= 0) {
        FullScreen(onClose = { step = -1; seen = true }, bright = true) {
            val modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    if (step + 1 >= steps) {
                        step = -1
                        seen = true
                    } else {
                        step++
                    }
                }
            }
            if (step < DISPLAY_COLOURS.size) {
                Box(modifier.background(DISPLAY_COLOURS[step]))
            } else {
                Box(modifier.background(Brush.horizontalGradient(listOf(Color.Black, Color.White))))
            }
        }
    }
    if (!seen) {
        Explain(stringResource(R.string.display_how))
        WidePrimary(stringResource(R.string.display_start), { step = 0 })
    } else {
        Explain(stringResource(R.string.ask_display))
        JudgeButtons(
            onPass = { host.pass(*details.toTypedArray()) },
            onFail = { host.fail(*details.toTypedArray()) },
            passLabel = stringResource(R.string.display_ok),
            failLabel = stringResource(R.string.display_problem),
        )
        WidePrimary(stringResource(R.string.display_again), { step = 0 })
    }
}

private const val GRID_COLS = 8
private const val GRID_ROWS = 15

/**
 * The touch grid: drag a finger over every square until the whole screen is green. A square that won't
 * turn green is a dead spot in the touch layer. Finishes by itself once every square is touched.
 */
@Composable
fun TouchTest(host: TestHost) {
    val texts = androidx.compose.ui.platform.LocalResources.current
    var open by remember { mutableStateOf(false) }
    val touched = remember { mutableStateMapOf<Int, Boolean>() }
    var tried by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val total = GRID_COLS * GRID_ROWS
    fun coverage() = Detail(texts.getString(R.string.v_coverage), Fmt.percent(touched.size.toDouble() / total))
    if (open) {
        FullScreen(onClose = { open = false; tried = true }) {
            Canvas(
                Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            val cw = size.width / GRID_COLS.toFloat()
                            val ch = size.height / GRID_ROWS.toFloat()
                            e.changes.forEach { ch2 ->
                                if (ch2.pressed) {
                                    val x = (ch2.position.x / cw).toInt().coerceIn(0, GRID_COLS - 1)
                                    val y = (ch2.position.y / ch).toInt().coerceIn(0, GRID_ROWS - 1)
                                    touched[y * GRID_COLS + x] = true
                                }
                                ch2.consume()
                            }
                            if (touched.size >= total && !finished) {
                                finished = true
                                open = false
                                host.pass(coverage())
                            }
                        }
                    }
                },
            ) {
                val cw = size.width / GRID_COLS
                val ch = size.height / GRID_ROWS
                for (i in 0 until total) {
                    val x = (i % GRID_COLS) * cw
                    val y = (i / GRID_COLS) * ch
                    if (touched[i] == true) drawRect(Color(0xFF22C55E), Offset(x + 1, y + 1), Size(cw - 2, ch - 2))
                    else drawRect(Color(0xFF3F3F46), Offset(x + 1, y + 1), Size(cw - 2, ch - 2), style = Stroke(2f))
                }
            }
        }
    }
    Explain(stringResource(R.string.touch_how))
    if (tried) {
        DetailGroup(null, listOf(coverage()))
        Explain(stringResource(R.string.ask_touch))
        JudgeButtons(onPass = { host.pass(coverage()) }, onFail = { host.fail(coverage()) })
    }
    WidePrimary(stringResource(if (tried) R.string.touch_again else R.string.touch_start), { open = true })
}

/** Shows a circle under every finger on the screen and counts the most at once. */
@Composable
fun MultiTouchTest(host: TestHost) {
    val texts = androidx.compose.ui.platform.LocalResources.current
    var open by remember { mutableStateOf(false) }
    var most by remember { mutableIntStateOf(0) }
    val points = remember { mutableStateListOf<Offset>() }
    fun detail() = Detail(texts.getString(R.string.v_most_fingers), most.toString())
    if (open) {
        FullScreen(onClose = { open = false }) {
            Canvas(
                Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
                    awaitPointerEventScope {
                        val down = HashMap<PointerId, Offset>()
                        while (true) {
                            val e = awaitPointerEvent()
                            e.changes.forEach { c ->
                                if (c.pressed) down[c.id] = c.position else down.remove(c.id)
                                c.consume()
                            }
                            points.clear()
                            points.addAll(down.values)
                            if (down.size > most) most = down.size
                        }
                    }
                },
            ) {
                points.forEach { p ->
                    drawCircle(Color(0xFF34D399).copy(alpha = 0.35f), 120f, p)
                    drawCircle(Color(0xFF34D399), 120f, p, style = Stroke(6f))
                }
            }
            Text(
                stringResource(R.string.multitouch_count, points.size, most),
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 64.dp),
            )
            TextButton(onClick = { open = false }, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp)) {
                Text(stringResource(R.string.done), color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    Explain(stringResource(R.string.multitouch_how))
    if (most > 0) {
        DetailGroup(null, listOf(detail()))
        JudgeButtons(onPass = { host.pass(detail()) }, onFail = { host.fail(detail()) })
    }
    WidePrimary(stringResource(R.string.multitouch_start), { open = true })
}
