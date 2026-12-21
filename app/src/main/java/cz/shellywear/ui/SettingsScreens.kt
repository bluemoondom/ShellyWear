package cz.shellywear.ui

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.wear.compose.material.CircularProgressIndicator
import cz.shellywear.R
import cz.shellywear.data.Kind

@Composable
fun SettingsScreen(vm: MainViewModel, onOpenDevice: (String) -> Unit) {
    val devices by vm.devices.collectAsState()
    val scan by vm.scan.collectAsState()
    val hasPassword by vm.hasPassword.collectAsState()

    val askIp = rememberTextInput(stringResource(R.string.input_ip)) { vm.addByIp(it) }
    val askPassword = rememberTextInput(stringResource(R.string.input_pw)) { vm.setPassword(it) }

    ListScreen {
        item { ListHeader { Text(stringResource(R.string.settings)) } }

        item {
            Chip(
                onClick = { vm.startScan() },
                enabled = scan !is ScanUi.Running,
                label = { Text(stringResource(R.string.scan_network)) },
                secondaryLabel = { Text(scanSubtitle(scan), maxLines = 1) },
                icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                colors = ChipDefaults.primaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val s = scan
        if (s is ScanUi.Done) {
            item {
                Text(
                    s.message,
                    style = MaterialTheme.typography.caption2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )
            }
        }

        item {
            Chip(
                onClick = askIp,
                label = { Text(stringResource(R.string.add_by_ip)) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Chip(
                onClick = askPassword,
                label = { Text(stringResource(R.string.device_password)) },
                secondaryLabel = { Text(stringResource(if (hasPassword) R.string.pw_set else R.string.pw_not_set)) },
                icon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (devices.isNotEmpty()) {
            item { ListHeader { Text(stringResource(R.string.devices_n, devices.size)) } }
        }
        items(devices, key = { it.id }) { d ->
            Chip(
                onClick = { onOpenDevice(d.id) },
                label = { Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                secondaryLabel = {
                    Text("${d.ip} · ${kindLabel(d.kind)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                icon = { Icon(painterResource(kindIcon(d.kind)), contentDescription = null) },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun scanSubtitle(s: ScanUi): String = when (s) {
    ScanUi.Idle -> stringResource(R.string.scan_idle)
    is ScanUi.Running -> s.progress?.let { stringResource(R.string.scan_progress, (it * 100).toInt()) }
        ?: stringResource(R.string.scan_details)
    is ScanUi.Done -> stringResource(R.string.done)
}

@Composable
fun DeviceScreen(vm: MainViewModel, id: String, onRemoved: () -> Unit, onLink: () -> Unit) {
    val devices by vm.devices.collectAsState()
    val d = devices.firstOrNull { it.id == id } ?: return
    var confirm by remember { mutableStateOf(false) }
    val askName = rememberTextInput(stringResource(R.string.input_name)) { vm.rename(id, it) }
    val store = d.storeId?.let { sid -> devices.firstOrNull { it.id == sid } }

    ListScreen {
        item {
            ListHeader {
                Text(d.name, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
            }
        }
        item {
            val info = if (d.kvsPrefix != null) {
                stringResource(R.string.linked_info, d.htIp ?: "?", store?.name ?: d.ip)
            } else {
                "${kindLabel(d.kind)}\n${d.ip} · Gen ${d.gen}"
            }
            Text(
                info,
                style = MaterialTheme.typography.caption2,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (d.kind == Kind.SENSOR && (d.direct || d.kvsPrefix != null)) {
            item {
                Chip(
                    onClick = onLink,
                    label = { Text(stringResource(if (d.kvsPrefix == null) R.string.store_in_plug else R.string.relink)) },
                    secondaryLabel = {
                        Text(
                            stringResource(if (d.kvsPrefix == null) R.string.store_in_plug_sub else R.string.relink_sub),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    icon = { Icon(painterResource(R.drawable.ic_thermo), contentDescription = null) },
                    colors = ChipDefaults.primaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Chip(
                onClick = askName,
                label = { Text(stringResource(R.string.rename)) },
                icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Chip(
                onClick = {
                    if (confirm) {
                        vm.remove(id)
                        onRemoved()
                    } else {
                        confirm = true
                    }
                },
                label = { Text(stringResource(if (confirm) R.string.confirm_remove else R.string.remove)) },
                icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                colors = if (confirm) {
                    ChipDefaults.primaryChipColors(backgroundColor = MaterialTheme.colors.error)
                } else {
                    ChipDefaults.secondaryChipColors()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Propojení Wi-Fi teploměru Plus H&T se zásuvkou: teploměr dostane webhooky,
 * které při každé změně zapíšou teplotu a vlhkost do paměti vybrané zásuvky.
 */
@Composable
fun LinkScreen(vm: MainViewModel, id: String, onDone: () -> Unit) {
    val devices by vm.devices.collectAsState()
    val link by vm.link.collectAsState()
    val ht = devices.firstOrNull { it.id == id } ?: return
    val plugs = devices.filter { it.kind == Kind.SWITCH && it.gen >= 2 }

    LaunchedEffect(Unit) { vm.resetLink() }

    ListScreen {
        item { ListHeader { Text(stringResource(R.string.where_store)) } }
        item {
            Text(
                stringResource(R.string.link_steps),
                style = MaterialTheme.typography.caption2,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
        }

        when (val l = link) {
            ScanUi.Idle -> Unit
            is ScanUi.Running -> item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.linking), style = MaterialTheme.typography.caption1)
                }
            }
            is ScanUi.Done -> {
                item {
                    Text(
                        l.message,
                        style = MaterialTheme.typography.caption1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (ht.kvsPrefix != null) {
                    item {
                        Chip(
                            onClick = onDone,
                            label = { Text(stringResource(R.string.done)) },
                            colors = ChipDefaults.primaryChipColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        if (plugs.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.no_gen2_plug),
                    style = MaterialTheme.typography.caption2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        items(plugs, key = { it.id }) { p ->
            Chip(
                onClick = { vm.linkHt(id, p.id) },
                enabled = link !is ScanUi.Running,
                label = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                secondaryLabel = { Text("${p.ip} · Gen ${p.gen}") },
                icon = { Icon(painterResource(R.drawable.ic_plug), contentDescription = null) },
                colors = if (p.id == ht.storeId) ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
