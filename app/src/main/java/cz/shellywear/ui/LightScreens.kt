package cz.shellywear.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.CompactButton
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.InlineSliderDefaults
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import cz.shellywear.R
import cz.shellywear.data.DeviceState
import cz.shellywear.data.Kind
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Detail světla: oblouk po okraji ukazuje jas, korunkou hodinek se jas mění.
 * Uprostřed zapnutí/vypnutí a u barevných žárovek volba barvy a bílé.
 */
@Composable
fun LightScreen(vm: MainViewModel, id: String, onColor: () -> Unit, onWhite: () -> Unit) {
    val devices by vm.devices.collectAsState()
    val states by vm.states.collectAsState()
    val d = devices.firstOrNull { it.id == id } ?: return
    val s = states[id]
    val lamp = s as? DeviceState.Lamp

    val focus = remember { FocusRequester() }
    var crown by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        vm.refreshId(id)
    }

    val on = lamp?.on == true
    val level = lamp?.level ?: 0
    val accent = lamp?.displayColor() ?: Color(0xFFFFC107)

    Scaffold(timeText = { TimeText() }) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .onRotaryScrollEvent { e ->
                    crown += e.verticalScrollPixels / CROWN_PX_PER_PERCENT
                    val step = crown.toInt()
                    if (step != 0) {
                        crown -= step
                        vm.adjustLevel(d, step)
                    }
                    true
                }
                .focusRequester(focus)
                .focusable(),
        ) {
            CircularProgressIndicator(
                progress = if (on) level / 100f else 0f,
                modifier = Modifier.fillMaxSize().padding(6.dp),
                // mezera v oblouku je nahoře, aby nepřekrýval čas
                startAngle = 295f,
                endAngle = 245f,
                indicatorColor = accent,
                strokeWidth = 8.dp,
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    d.name,
                    style = MaterialTheme.typography.caption1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 40.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CompactButton(
                        onClick = { vm.adjustLevel(d, -10) },
                        colors = ButtonDefaults.secondaryButtonColors(),
                    ) { Icon(InlineSliderDefaults.Decrease, contentDescription = stringResource(R.string.cd_dim)) }
                    Text(
                        when {
                            lamp == null -> "…"
                            !on -> stringResource(R.string.off_short)
                            else -> stringResource(R.string.level_pct, level)
                        },
                        style = MaterialTheme.typography.display3,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    CompactButton(
                        onClick = { vm.adjustLevel(d, 10) },
                        colors = ButtonDefaults.secondaryButtonColors(),
                    ) { Icon(InlineSliderDefaults.Increase, contentDescription = stringResource(R.string.cd_brighten)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.setLightOn(d, !on) },
                        modifier = Modifier.size(ButtonDefaults.SmallButtonSize),
                        colors = if (on) ButtonDefaults.primaryButtonColors() else ButtonDefaults.secondaryButtonColors(),
                    ) { Icon(painterResource(R.drawable.ic_power), contentDescription = stringResource(R.string.cd_power)) }
                    if (d.kind == Kind.COLOR_BULB) {
                        Button(
                            onClick = onColor,
                            modifier = Modifier.size(ButtonDefaults.SmallButtonSize),
                            colors = ButtonDefaults.secondaryButtonColors(),
                        ) { Icon(painterResource(R.drawable.ic_palette), contentDescription = stringResource(R.string.cd_color)) }
                        Button(
                            onClick = onWhite,
                            modifier = Modifier.size(ButtonDefaults.SmallButtonSize),
                            colors = ButtonDefaults.secondaryButtonColors(),
                        ) { Icon(painterResource(R.drawable.ic_bulb), contentDescription = stringResource(R.string.white_light)) }
                    }
                }
                if (s is DeviceState.Offline) {
                    Text(s.reason, style = MaterialTheme.typography.caption2, color = MaterialTheme.colors.error)
                }
            }
        }
    }
}

/** Barevné kolo po okraji displeje: klepnutím nebo korunkou se vybírá odstín. */
@Composable
fun ColorScreen(vm: MainViewModel, id: String) {
    val devices by vm.devices.collectAsState()
    val states by vm.states.collectAsState()
    val d = devices.firstOrNull { it.id == id } ?: return
    val lamp = states[id] as? DeviceState.Lamp

    var hue by remember(id) {
        mutableFloatStateOf(lamp?.takeIf { it.colorMode }?.hue() ?: 30f)
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun pick(h: Float) {
        hue = normalizeHue(h)
        vm.setHue(d, hue)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .onRotaryScrollEvent { e ->
                pick(hue + e.verticalScrollPixels / CROWN_PX_PER_DEGREE)
                true
            }
            .focusRequester(focus)
            .focusable(),
    ) {
        val hint = stringResource(R.string.color_hint)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = hint }
                .pointerInput(Unit) {
                    detectTapGestures { p ->
                        val dx = p.x - size.width / 2f
                        val dy = p.y - size.height / 2f
                        pick(Math.toDegrees(atan2(dy, dx).toDouble()).toFloat())
                    }
                },
        ) {
            val ring = size.minDimension * 0.15f
            val radius = size.minDimension / 2f - ring / 2f - 2f
            drawCircle(
                brush = Brush.sweepGradient(HUE_COLORS, center),
                radius = radius,
                center = center,
                style = Stroke(width = ring),
            )
            val a = Math.toRadians(hue.toDouble())
            val knob = center + Offset((radius * cos(a)).toFloat(), (radius * sin(a)).toFloat())
            drawCircle(Color.White, radius = ring * 0.62f, center = knob)
            drawCircle(Color.hsv(hue, 1f, 1f), radius = ring * 0.48f, center = knob)
            drawCircle(Color.hsv(hue, 1f, 1f), radius = size.minDimension * 0.17f, center = center)
        }
    }
}

/** Volba odstínu bílé u barevné žárovky. */
@Composable
fun WhiteScreen(vm: MainViewModel, id: String) {
    val devices by vm.devices.collectAsState()
    val states by vm.states.collectAsState()
    val d = devices.firstOrNull { it.id == id } ?: return
    val lamp = states[id] as? DeviceState.Lamp

    ListScreen {
        item { ListHeader { Text(stringResource(R.string.white_light)) } }
        items(WHITE_PRESETS) { (labelRes, k) ->
            val selected = lamp != null && lamp.on && !lamp.colorMode && abs(lamp.tempK - k) < 300
            Chip(
                onClick = { vm.setWhite(d, k) },
                label = { Text(stringResource(labelRes)) },
                secondaryLabel = { Text("$k K") },
                icon = {
                    Box(
                        Modifier
                            .size(24.dp)
                            .background(kelvinColor(k), CircleShape)
                    )
                },
                colors = if (selected) ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private val HUE_COLORS = List(13) { i -> Color.hsv((i * 30f).coerceAtMost(359.9f), 1f, 1f) }

private val WHITE_PRESETS = listOf(
    R.string.white_warm to 3000,
    R.string.white_neutral to 4000,
    R.string.white_day to 5000,
    R.string.white_cold to 6500,
)

/** Kolik pixelů otočení korunkou = 1 % jasu (větší číslo = jemnější). */
private const val CROWN_PX_PER_PERCENT = 12f

/** Kolik pixelů otočení korunkou = 1° na barevném kole. */
private const val CROWN_PX_PER_DEGREE = 4f
