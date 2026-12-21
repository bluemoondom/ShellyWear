package cz.shellywear.ui

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.SplitToggleChip
import androidx.wear.compose.material.Switch
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TitleCard
import androidx.wear.compose.material.ToggleChip
import cz.shellywear.R
import cz.shellywear.data.Device
import cz.shellywear.data.DeviceState
import cz.shellywear.data.Kind
import cz.shellywear.net.WifiState

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenLight: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val devices by vm.devices.collectAsState()
    val states by vm.states.collectAsState()
    val wifi by vm.wifi.collectAsState()

    val sensors = devices.filter { it.kind == Kind.SENSOR }
    val plugs = devices.filter { it.kind == Kind.SWITCH }
    val lights = devices.filter { it.kind == Kind.DIMMER || it.kind == Kind.COLOR_BULB }

    ListScreen {
        item { ListHeader { Text(stringResource(R.string.home_title)) } }

        if (wifi !is WifiState.Connected) {
            item { WifiBanner(wifi, onRetry = { vm.retryWifi() }) }
        }

        if (devices.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.home_empty),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Chip(
                    onClick = onOpenSettings,
                    label = { Text(stringResource(R.string.find_devices)) },
                    icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    colors = ChipDefaults.primaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        items(sensors, key = { it.id }) { d ->
            SensorCard(d, states[d.id], onClick = { vm.refresh(d) })
        }

        if (plugs.isNotEmpty()) item { ListHeader { Text(stringResource(R.string.header_plugs)) } }
        items(plugs, key = { it.id }) { d ->
            PlugChip(d, states[d.id], onToggle = { vm.setSwitch(d, it) })
        }

        if (lights.isNotEmpty()) item { ListHeader { Text(stringResource(R.string.header_lights)) } }
        items(lights, key = { it.id }) { d ->
            LightChip(
                d = d,
                s = states[d.id],
                onToggle = { vm.setLightOn(d, it) },
                onOpen = { onOpenLight(d.id) },
            )
        }

        if (devices.isNotEmpty()) {
            item {
                Chip(
                    onClick = { vm.refreshNow() },
                    label = { Text(stringResource(R.string.refresh)) },
                    icon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                    colors = ChipDefaults.secondaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Chip(
                onClick = onOpenSettings,
                label = { Text(stringResource(R.string.settings)) },
                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun WifiBanner(wifi: WifiState, onRetry: () -> Unit) {
    if (wifi == WifiState.Unavailable) {
        Chip(
            onClick = onRetry,
            label = { Text(stringResource(R.string.wifi_unavailable)) },
            secondaryLabel = { Text(stringResource(R.string.tap_retry)) },
            icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
            colors = ChipDefaults.secondaryChipColors(),
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.connecting_wifi), style = MaterialTheme.typography.caption1)
        }
    }
}

@Composable
private fun SensorCard(d: Device, s: DeviceState?, onClick: () -> Unit) {
    TitleCard(
        onClick = onClick,
        title = { Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        when (s) {
            is DeviceState.Climate -> {
                if (s.tempC == null && s.humidity == null) {
                    Text(stringResource(R.string.waiting_first), style = MaterialTheme.typography.caption2)
                } else {
                    val temp = s.tempC?.let { "${fmt1(it)}\u00A0°C" } ?: "–\u00A0°C"
                    val hum = s.humidity?.let { "${fmt0(it)}\u00A0%" } ?: "–\u00A0%"
                    Text("$temp   $hum", style = MaterialTheme.typography.title2)
                    val ago = ageText(s.ageSec)
                    val age = ago?.let { if (s.fromStore) stringResource(R.string.changed_ago, it) else it }
                    val battery = s.battery?.let { stringResource(R.string.battery, it) }
                    val extra = listOfNotNull(age, battery).joinToString(" · ")
                    if (extra.isNotEmpty()) {
                        Text(extra, style = MaterialTheme.typography.caption2)
                    }
                }
            }
            is DeviceState.Offline -> Text(
                if (d.direct) stringResource(R.string.sensor_asleep, d.name) else s.reason,
                style = MaterialTheme.typography.caption2,
            )
            else -> Text(stringResource(R.string.loading), style = MaterialTheme.typography.caption2)
        }
    }
}

@Composable
private fun PlugChip(d: Device, s: DeviceState?, onToggle: (Boolean) -> Unit) {
    val on = (s as? DeviceState.Plug)?.on == true
    ToggleChip(
        checked = on,
        onCheckedChange = onToggle,
        label = { Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        secondaryLabel = { Text(plugSubtitle(s), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        toggleControl = { Switch(checked = on) },
        appIcon = { Icon(painterResource(R.drawable.ic_plug), contentDescription = null) },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun LightChip(d: Device, s: DeviceState?, onToggle: (Boolean) -> Unit, onOpen: () -> Unit) {
    val lamp = s as? DeviceState.Lamp
    val on = lamp?.on == true
    SplitToggleChip(
        checked = on,
        onCheckedChange = onToggle,
        label = { Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        onClick = onOpen,
        toggleControl = { Switch(checked = on) },
        secondaryLabel = {
            if (lamp != null && lamp.on) {
                Text("● ", color = lamp.displayColor())
            }
            Text(lightSubtitle(s), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun plugSubtitle(s: DeviceState?): String = when (s) {
    is DeviceState.Plug -> when {
        !s.on -> stringResource(R.string.state_off)
        s.powerW != null -> stringResource(R.string.on_power, fmt0(s.powerW))
        else -> stringResource(R.string.state_on)
    }
    is DeviceState.Offline -> s.reason
    else -> "…"
}

@Composable
private fun lightSubtitle(s: DeviceState?): String = when (s) {
    is DeviceState.Lamp ->
        if (s.on) stringResource(R.string.brightness_pct, s.level) else stringResource(R.string.state_off)
    is DeviceState.Offline -> s.reason
    else -> "…"
}
