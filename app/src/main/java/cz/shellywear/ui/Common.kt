package cz.shellywear.ui

import androidx.compose.ui.res.stringResource
import android.app.RemoteInput
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import androidx.wear.input.RemoteInputIntentHelper
import cz.shellywear.R
import cz.shellywear.data.DeviceState
import cz.shellywear.data.Kind
import java.util.Locale

/** Obrazovka se svislým seznamem přizpůsobeným kulatému displeji. */
@Composable
fun ListScreen(
    state: ScalingLazyListState = rememberScalingLazyListState(),
    content: ScalingLazyListScope.() -> Unit,
) {
    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = state) },
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            content = content,
        )
    }
}

private const val INPUT_KEY = "text"

/**
 * Zadání textu na hodinkách (systémová klávesnice / diktování).
 * Vrací funkci, která po zavolání otevře zadávání.
 */
@Composable
fun rememberTextInput(label: String, onResult: (String) -> Unit): () -> Unit {
    val callback by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data ?: return@rememberLauncherForActivityResult
        val text = RemoteInput.getResultsFromIntent(data)?.getCharSequence(INPUT_KEY)?.toString()
        if (text != null) callback(text)
    }
    return {
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        val inputs = listOf(RemoteInput.Builder(INPUT_KEY).setLabel(label).build())
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, inputs)
        launcher.launch(intent)
    }
}

/** Čísla s desetinnou čárkou/tečkou podle jazyka hodinek. */
fun fmt1(v: Double): String = String.format(Locale.getDefault(), "%.1f", v)
fun fmt0(v: Double): String = String.format(Locale.getDefault(), "%.0f", v)

/** Přibližná barva bílého světla podle teploty chromatičnosti. */
fun kelvinColor(k: Int): Color {
    val t = ((k - 2700f) / (6500f - 2700f)).coerceIn(0f, 1f)
    return lerp(Color(0xFFFFA94D), Color(0xFFE8F0FF), t)
}

fun DeviceState.Lamp.displayColor(): Color = when {
    colorMode -> Color(red, green, blue)
    supportsColor -> kelvinColor(tempK)
    else -> Color(0xFFFFC107)
}

fun DeviceState.Lamp.hue(): Float {
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(red, green, blue, hsv)
    return hsv[0]
}

fun normalizeHue(h: Float): Float = ((h % 360f) + 360f) % 360f

@Composable
fun kindLabel(k: Kind): String = stringResource(
    when (k) {
        Kind.SWITCH -> R.string.kind_switch
        Kind.DIMMER -> R.string.kind_dimmer
        Kind.COLOR_BULB -> R.string.kind_color
        Kind.SENSOR -> R.string.kind_sensor
    }
)

@DrawableRes
fun kindIcon(k: Kind): Int = when (k) {
    Kind.SWITCH -> R.drawable.ic_plug
    Kind.DIMMER, Kind.COLOR_BULB -> R.drawable.ic_bulb
    Kind.SENSOR -> R.drawable.ic_thermo
}

@Composable
fun ageText(sec: Long?): String? = when {
    sec == null -> null
    sec < 90 -> stringResource(R.string.just_now)
    sec < 3600 -> stringResource(R.string.min_ago, (sec / 60).toInt())
    else -> stringResource(R.string.h_ago, (sec / 3600).toInt())
}
