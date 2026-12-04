package com.example.blemidiusbbridge

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.blemidiusbbridge.ble.BleMidiServerManager
import com.example.blemidiusbbridge.midi.BleConnectionState
import com.example.blemidiusbbridge.midi.MidiBridgeRepository
import com.example.blemidiusbbridge.midi.MidiBridgeUiState
import com.example.blemidiusbbridge.midi.MidiLogEntry
import com.example.blemidiusbbridge.midi.UsbMidiHostBridge
import com.example.blemidiusbbridge.midi.UsbMidiPortState

class MainActivity : ComponentActivity() {

    private lateinit var bleMidiServerManager: BleMidiServerManager
    private lateinit var usbMidiHostBridge: UsbMidiHostBridge

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        bleMidiServerManager = BleMidiServerManager(applicationContext)
        usbMidiHostBridge = UsbMidiHostBridge(applicationContext)
        usbMidiHostBridge.start()

        setContent {
            val bridgeColorScheme = darkColorScheme(
                primary = Color(0xFF38BDF8),
                onPrimary = Color(0xFF082F49),
                surface = Color(0xFF111827),
                background = Color(0xFF0B0F17),
                onSurface = Color(0xFFF3F4F6),
                onBackground = Color(0xFFF3F4F6)
            )

            MaterialTheme(colorScheme = bridgeColorScheme) {
                val uiState by MidiBridgeRepository.uiState.collectAsState()
                BleUsbMidiBridgeScreen(
                    uiState = uiState,
                    onToggleBle = { enabled ->
                        if (enabled) {
                            bleMidiServerManager.start()
                        } else {
                            bleMidiServerManager.stop()
                        }
                    },
                    onClearLogs = { MidiBridgeRepository.clearLogs() }
                )
            }
        }
    }
    
    override fun onDestroy() {
        bleMidiServerManager.stop()
        usbMidiHostBridge.stop()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BleUsbMidiBridgeScreen(
    uiState: MidiBridgeUiState,
    onToggleBle: (Boolean) -> Unit,
    onClearLogs: () -> Unit
) {
    val context = LocalContext.current
    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            emptyArray()
        }
    }

    fun checkPermissionsGranted(): Boolean = requiredPermissions.all { permission ->
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    var permissionsGranted by remember { mutableStateOf(checkPermissionsGranted()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionsGranted = result.values.all { it } && checkPermissionsGranted()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "BLE → USB MIDI Bridge",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Real-time GATT Peripheral to USB MIDI Port",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9CA3AF)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0B0F17)
                )
            )
        },
        containerColor = Color(0xFF0B0F17)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PermissionCard(
                permissionsGranted = permissionsGranted,
                onRequestPermissions = {
                    if (requiredPermissions.isNotEmpty()) {
                        permissionLauncher.launch(requiredPermissions)
                    }
                }
            )
            BleControlCard(
                isBleActive = uiState.isBleActive,
                permissionsGranted = permissionsGranted,
                bleState = uiState.bleState,
                onToggleBle = onToggleBle
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatusCard(
                    modifier = Modifier.weight(1f),
                    title = "BLE Peripheral",
                    icon = if (uiState.bleState is BleConnectionState.Connected) {
                        Icons.Rounded.BluetoothConnected
                    } else {
                        Icons.Rounded.Bluetooth
                    },
                    statusText = when (val s = uiState.bleState) {
                        BleConnectionState.Idle -> "停止中"
                        is BleConnectionState.Advertising -> "待機中 (${s.deviceName})"
                        is BleConnectionState.Connected -> "接続: ${s.deviceName ?: s.deviceAddress}"
                        is BleConnectionState.Error -> s.message
                    },
                    accentColor = when (uiState.bleState) {
                        is BleConnectionState.Connected -> Color(0xFF22C55E)
                        is BleConnectionState.Advertising -> Color(0xFF38BDF8)
                        is BleConnectionState.Error -> Color(0xFFEF4444)
                        BleConnectionState.Idle -> Color(0xFF6B7280)
                    }
                )

                StatusCard(
                    modifier = Modifier.weight(1f),
                    title = "USB MIDI Output",
                    icon = Icons.Rounded.Usb,
                    statusText = when (val u = uiState.usbPortState) {
                        UsbMidiPortState.WaitingForUsb -> "USB MIDI接続待機"
                        is UsbMidiPortState.ServiceBound ->
                            if (u.hostOpenCount > 0) "PCポート接続 (${u.hostOpenCount})" else "Service起動済み (PC未オープン)"
                    },
                    accentColor = when (val u = uiState.usbPortState) {
                        is UsbMidiPortState.ServiceBound ->
                            if (u.hostOpenCount > 0) Color(0xFF22C55E) else Color(0xFFF59E0B)
                        UsbMidiPortState.WaitingForUsb -> Color(0xFF6B7280)
                    }
                )
            }

            LastMidiMessageCard(uiState = uiState)

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                border = BorderStroke(1.dp, Color(0xFF1F2937)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MIDI Thru Log (Hex)",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFD1D5DB)
                        )
                        IconButton(onClick = onClearLogs) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "ログをクリア",
                                tint = Color(0xFF9CA3AF)
                            )
                        }
                    }
                    HorizontalDivider(color = Color(0xFF1F2937))

                    if (uiState.logs.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "BLE MIDIパケットを受信すると16進数ログが表示されます",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF6B7280)
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(uiState.logs, key = { it.id }) { entry ->
                                MidiLogRow(entry = entry)
                                HorizontalDivider(color = Color(0xFF1A2230))
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun PermissionCard(
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (permissionsGranted) Color(0xFF0F1D19) else Color(0xFF1E1710)
        ),
        border = BorderStroke(
            1.dp,
            if (permissionsGranted) Color(0xFF166534) else Color(0xFF92400E)
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (permissionsGranted) "Bluetooth権限: 許可済み" else "Bluetooth権限が必要です (Android 12+)",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (permissionsGranted) Color(0xFF4ADE80) else Color(0xFFFBBF24)
                )
                Text(
                    text = "BLUETOOTH_ADVERTISE / BLUETOOTH_CONNECT",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Color(0xFF9CA3AF)
                )
            }
            if (!permissionsGranted) {
                Button(
                    onClick = onRequestPermissions,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
                ) {
                    Text(text = "権限を許可", color = Color(0xFF111827), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun BleControlCard(
    isBleActive: Boolean,
    permissionsGranted: Boolean,
    bleState: BleConnectionState,
    onToggleBle: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        border = BorderStroke(1.dp, Color(0xFF1F2937)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isBleActive) "BLE MIDI 待機中" else "BLE MIDI 待機停止",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFF9FAFB)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "UUID: 03B80E5A-EDE8-4B33-A751-6CE34EC4C700",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Color(0xFF9CA3AF),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (bleState is BleConnectionState.Error) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = bleState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFF87171)
                    )
                }
            }

            Switch(
                checked = isBleActive,
                enabled = permissionsGranted || isBleActive,
                onCheckedChange = onToggleBle
            )
        }
    }
}
@Composable
private fun StatusCard(
    modifier: Modifier = Modifier,
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    statusText: String,
    accentColor: Color
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        border = BorderStroke(1.dp, Color(0xFF1F2937)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF9CA3AF)
                )
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = accentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LastMidiMessageCard(uiState: MidiBridgeUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        border = BorderStroke(1.dp, Color(0xFF1F2937)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "最終受信 MIDI メッセージ (USB送信バイト列)",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF9CA3AF)
                )
                Text(
                    text = "転送数: ${uiState.forwardedPacketCount}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF38BDF8)
                )
            }

            Surface(
                color = Color(0xFF0B0F17),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFF1F2937)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = uiState.lastPureMidiHex,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${uiState.lastMidiSummary}  |  BLE Raw: ${uiState.lastRawBleHex}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = Color(0xFF9CA3AF),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MidiLogRow(entry: MidiLogEntry) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.pureMidiHex,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = Color(0xFFF3F4F6)
                )
                Text(
                    text = "(BLE: ${entry.rawBleHex})",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Color(0xFF6B7280)
                )
            }
            Text(
                text = entry.summary,
                fontSize = 11.sp,
                color = Color(0xFF9CA3AF),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = entry.timestamp,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = Color(0xFF6B7280)
            )
            Text(
                text = if (entry.sentToUsb) "USB TX" else "USB NO PORT",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = if (entry.sentToUsb) Color(0xFF4ADE80) else Color(0xFFFBBF24)
            )
        }
    }
}
