package com.example.blemidiusbbridge

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import java.util.Locale

enum class AppLanguage(val code: String, val label: String) {
    EN("en", "English"),
    JA("ja", "日本語"),
    ZH_CN("zh-CN", "简体中文"),
    ZH_TW("zh-TW", "繁體中文"),
    ES("es", "Español"),
    PT("pt", "Português"),
    DE("de", "Deutsch");

    companion object {
        fun fromCode(code: String?): AppLanguage {
            return entries.find { it.code.equals(code, ignoreCase = true) } ?: detectSystemLanguage()
        }

        fun detectSystemLanguage(): AppLanguage {
            val locale = Locale.getDefault()
            return when (locale.language.lowercase()) {
                "ja" -> JA
                "zh" -> if (locale.country.uppercase() in listOf("TW", "HK", "MO")) ZH_TW else ZH_CN
                "es" -> ES
                "pt" -> PT
                "de" -> DE
                else -> EN
            }
        }
    }
}

data class UiStrings(
    val subtitle: String,
    val permGranted: String,
    val permNeeded: String,
    val grantPerm: String,
    val bleActive: String,
    val bleStopped: String,
    val bleIdle: String,
    val bleAdvertising: (String) -> String,
    val bleConnected: (String) -> String,
    val usbWaiting: String,
    val usbConnected: (Int) -> String,
    val usbBoundNoHost: String,
    val lastMidiTitle: String,
    val packetCount: (Long) -> String,
    val devModeTitle: String,
    val devModeDesc: String,
    val testNoteBtn: String,
    val testCcBtn: String,
    val logTitle: String,
    val clearLogs: String,
    val emptyLogs: String
)

fun getStrings(lang: AppLanguage): UiStrings = when (lang) {
    AppLanguage.EN -> UiStrings(
        subtitle = "BLE Peripheral to USB MIDI Bridge",
        permGranted = "Bluetooth Permission: Granted",
        permNeeded = "Bluetooth Permission Required (Android 12+)",
        grantPerm = "Grant",
        bleActive = "BLE MIDI Advertising",
        bleStopped = "BLE MIDI Stopped",
        bleIdle = "Idle",
        bleAdvertising = { "Waiting ($it)" },
        bleConnected = { "Connected: $it" },
        usbWaiting = "Waiting for USB MIDI",
        usbConnected = { "PC Port Open ($it)" },
        usbBoundNoHost = "Service Ready (PC Not Open)",
        lastMidiTitle = "Last MIDI Message (USB TX)",
        packetCount = { "Packets: $it" },
        devModeTitle = "Developer / Test Mode",
        devModeDesc = "Show Hex packet logs & USB MIDI test triggers",
        testNoteBtn = "Send Test Note (C4)",
        testCcBtn = "Send Test CC#1",
        logTitle = "MIDI Thru Log (Hex)",
        clearLogs = "Clear Logs",
        emptyLogs = "Hex logs will appear here when BLE MIDI packets arrive"
    )
    AppLanguage.JA -> UiStrings(
        subtitle = "BLE → USB MIDI リアルタイム変換ブリッジ",
        permGranted = "Bluetooth権限: 許可済み",
        permNeeded = "Bluetooth権限が必要です (Android 12+)",
        grantPerm = "権限を許可",
        bleActive = "BLE MIDI 待機中",
        bleStopped = "BLE MIDI 待機停止",
        bleIdle = "停止中",
        bleAdvertising = { "待機中 ($it)" },
        bleConnected = { "接続: $it" },
        usbWaiting = "USB MIDI接続待機",
        usbConnected = { "PCポート接続 ($it)" },
        usbBoundNoHost = "Service起動済み (PC未オープン)",
        lastMidiTitle = "最終受信 MIDI メッセージ (USB送信バイト列)",
        packetCount = { "転送数: $it" },
        devModeTitle = "詳細・テストモード (マイナー向け)",
        devModeDesc = "16進数パケットログとUSB接続テストボタンを表示",
        testNoteBtn = "テスト音送信 (C4)",
        testCcBtn = "テストCC送信 (CC#1)",
        logTitle = "MIDI Thru Log (Hex)",
        clearLogs = "ログをクリア",
        emptyLogs = "BLE MIDIパケットを受信すると16進数ログが表示されます"
    )
    AppLanguage.ZH_CN -> UiStrings(
        subtitle = "BLE 外设到 USB MIDI 实时转换桥接",
        permGranted = "蓝牙权限：已授予",
        permNeeded = "需要蓝牙权限 (Android 12+)",
        grantPerm = "授权",
        bleActive = "BLE MIDI 广播中",
        bleStopped = "BLE MIDI 已停止",
        bleIdle = "空闲",
        bleAdvertising = { "等待连接 ($it)" },
        bleConnected = { "已连接: $it" },
        usbWaiting = "等待 USB MIDI 连接",
        usbConnected = { "PC 端口已打开 ($it)" },
        usbBoundNoHost = "服务已就绪 (PC 未打开端口)",
        lastMidiTitle = "最后接收的 MIDI 消息 (USB 发送)",
        packetCount = { "转发数: $it" },
        devModeTitle = "开发者 / 测试模式",
        devModeDesc = "显示十六进制数据包日志与 USB MIDI 测试按钮",
        testNoteBtn = "发送测试音符 (C4)",
        testCcBtn = "发送测试 CC#1",
        logTitle = "MIDI 直通日志 (Hex)",
        clearLogs = "清空日志",
        emptyLogs = "收到 BLE MIDI 数据包后将在此显示十六进制日志"
    )
    AppLanguage.ZH_TW -> UiStrings(
        subtitle = "BLE 週邊至 USB MIDI 即時轉換橋接",
        permGranted = "藍牙權限：已允許",
        permNeeded = "需要藍牙權限 (Android 12+)",
        grantPerm = "允許權限",
        bleActive = "BLE MIDI 廣播中",
        bleStopped = "BLE MIDI 已停止",
        bleIdle = "待機中",
        bleAdvertising = { "等待連線 ($it)" },
        bleConnected = { "已連線: $it" },
        usbWaiting = "等待 USB MIDI 連線",
        usbConnected = { "PC 連接埠已開啟 ($it)" },
        usbBoundNoHost = "服務已就緒 (PC 尚未開啟)",
        lastMidiTitle = "最後接收的 MIDI 訊息 (USB 傳送)",
        packetCount = { "轉發數: $it" },
        devModeTitle = "開發者 / 測試模式",
        devModeDesc = "顯示十六進位封包日誌與 USB MIDI 測試按鈕",
        testNoteBtn = "傳送測試音符 (C4)",
        testCcBtn = "傳送測試 CC#1",
        logTitle = "MIDI 直通日誌 (Hex)",
        clearLogs = "清除日誌",
        emptyLogs = "收到 BLE MIDI 封包後將在此顯示十六進位日誌"
    )
    AppLanguage.ES -> UiStrings(
        subtitle = "Puente BLE Periférico a USB MIDI",
        permGranted = "Permiso Bluetooth: Concedido",
        permNeeded = "Se requiere permiso Bluetooth (Android 12+)",
        grantPerm = "Conceder",
        bleActive = "BLE MIDI Activo",
        bleStopped = "BLE MIDI Detenido",
        bleIdle = "Inactivo",
        bleAdvertising = { "Esperando ($it)" },
        bleConnected = { "Conectado: $it" },
        usbWaiting = "Esperando USB MIDI",
        usbConnected = { "Puerto PC Abierto ($it)" },
        usbBoundNoHost = "Servicio Listo (PC Cerrado)",
        lastMidiTitle = "Último Mensaje MIDI (TX USB)",
        packetCount = { "Paquetes: $it" },
        devModeTitle = "Modo Desarrollador / Prueba",
        devModeDesc = "Mostrar registros Hex y botones de prueba USB MIDI",
        testNoteBtn = "Enviar Nota (C4)",
        testCcBtn = "Enviar CC#1",
        logTitle = "Registro MIDI Thru (Hex)",
        clearLogs = "Borrar registros",
        emptyLogs = "Los registros Hex aparecerán al recibir paquetes BLE MIDI"
    )
    AppLanguage.PT -> UiStrings(
        subtitle = "Ponte BLE Periférico para USB MIDI",
        permGranted = "Permissão Bluetooth: Concedida",
        permNeeded = "Permissão Bluetooth Necessária (Android 12+)",
        grantPerm = "Permitir",
        bleActive = "BLE MIDI Ativo",
        bleStopped = "BLE MIDI Parado",
        bleIdle = "Inativo",
        bleAdvertising = { "Aguardando ($it)" },
        bleConnected = { "Conectado: $it" },
        usbWaiting = "Aguardando USB MIDI",
        usbConnected = { "Porta PC Aberta ($it)" },
        usbBoundNoHost = "Serviço Pronto (PC Fechado)",
        lastMidiTitle = "Última Mensagem MIDI (TX USB)",
        packetCount = { "Pacotes: $it" },
        devModeTitle = "Modo Desenvolvedor / Teste",
        devModeDesc = "Mostrar logs Hex e botões de teste USB MIDI",
        testNoteBtn = "Enviar Nota (C4)",
        testCcBtn = "Enviar CC#1",
        logTitle = "Log MIDI Thru (Hex)",
        clearLogs = "Limpar logs",
        emptyLogs = "Os logs Hex aparecerão ao receber pacotes BLE MIDI"
    )
    AppLanguage.DE -> UiStrings(
        subtitle = "BLE-Peripherie zu USB-MIDI-Brücke",
        permGranted = "Bluetooth-Berechtigung: Erteilt",
        permNeeded = "Bluetooth-Berechtigung erforderlich (Android 12+)",
        grantPerm = "Erteilen",
        bleActive = "BLE MIDI Aktiv",
        bleStopped = "BLE MIDI Gestoppt",
        bleIdle = "Inaktiv",
        bleAdvertising = { "Wartet ($it)" },
        bleConnected = { "Verbunden: $it" },
        usbWaiting = "Warte auf USB-MIDI",
        usbConnected = { "PC-Port Offen ($it)" },
        usbBoundNoHost = "Dienst Bereit (PC Nicht Offen)",
        lastMidiTitle = "Letzte MIDI-Nachricht (USB TX)",
        packetCount = { "Pakete: $it" },
        devModeTitle = "Entwickler- / Testmodus",
        devModeDesc = "Hex-Paketprotokolle & USB-MIDI-Testtasten anzeigen",
        testNoteBtn = "Testnote senden (C4)",
        testCcBtn = "Test-CC#1 senden",
        logTitle = "MIDI-Thru-Protokoll (Hex)",
        clearLogs = "Protokoll löschen",
        emptyLogs = "Hex-Protokolle erscheinen beim Empfang von BLE-MIDI-Paketen"
    )
}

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
                    onSendTestMidi = { midiBytes, summary ->
                        usbMidiHostBridge.sendTestMidi(midiBytes, summary)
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
    onSendTestMidi: (ByteArray, String) -> Unit,
    onClearLogs: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("bridge_prefs", Context.MODE_PRIVATE) }

    var currentLang by remember {
        mutableStateOf(AppLanguage.fromCode(prefs.getString("app_lang", null)))
    }
    var isDevMode by remember {
        mutableStateOf(prefs.getBoolean("dev_mode", false))
    }
    var langMenuExpanded by remember { mutableStateOf(false) }

    val strings = remember(currentLang) { getStrings(currentLang) }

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
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = strings.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9CA3AF),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    Box {
                        TextButton(onClick = { langMenuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = "Language",
                                modifier = Modifier.size(18.dp),
                                tint = Color(0xFF38BDF8)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = currentLang.label,
                                color = Color(0xFFF3F4F6),
                                fontSize = 12.sp
                            )
                        }
                        DropdownMenu(
                            expanded = langMenuExpanded,
                            onDismissRequest = { langMenuExpanded = false },
                            modifier = Modifier.background(Color(0xFF1F2937))
                        ) {
                            AppLanguage.entries.forEach { lang ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = lang.label,
                                            color = if (lang == currentLang) Color(0xFF38BDF8) else Color(0xFFF3F4F6),
                                            fontWeight = if (lang == currentLang) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        currentLang = lang
                                        prefs.edit().putString("app_lang", lang.code).apply()
                                        langMenuExpanded = false
                                    }
                                )
                            }
                        }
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
                strings = strings,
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
                strings = strings,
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
                        BleConnectionState.Idle -> strings.bleIdle
                        is BleConnectionState.Advertising -> strings.bleAdvertising(s.deviceName)
                        is BleConnectionState.Connected -> strings.bleConnected(s.deviceName ?: s.deviceAddress)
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
                        UsbMidiPortState.WaitingForUsb -> strings.usbWaiting
                        is UsbMidiPortState.ServiceBound ->
                            if (u.hostOpenCount > 0) strings.usbConnected(u.hostOpenCount) else strings.usbBoundNoHost
                    },
                    accentColor = when (val u = uiState.usbPortState) {
                        is UsbMidiPortState.ServiceBound ->
                            if (u.hostOpenCount > 0) Color(0xFF22C55E) else Color(0xFFF59E0B)
                        UsbMidiPortState.WaitingForUsb -> Color(0xFF6B7280)
                    }
                )
            }

            LastMidiMessageCard(uiState = uiState, strings = strings)

            DeveloperModeCard(
                isDevMode = isDevMode,
                strings = strings,
                onToggleDevMode = { enabled ->
                    isDevMode = enabled
                    prefs.edit().putBoolean("dev_mode", enabled).apply()
                },
                onSendTestNote = {
                    onSendTestMidi(byteArrayOf(0x90.toByte(), 0x3C, 0x64), "Test Note On C4")
                    onSendTestMidi(byteArrayOf(0x80.toByte(), 0x3C, 0x00), "Test Note Off C4")
                },
                onSendTestCc = {
                    onSendTestMidi(byteArrayOf(0xB0.toByte(), 0x01, 0x40), "Test CC#1 Val=64")
                }
            )

            AnimatedVisibility(
                visible = isDevMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Card(
                    modifier = Modifier.fillMaxSize(),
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
                                text = strings.logTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFD1D5DB)
                            )
                            IconButton(onClick = onClearLogs) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = strings.clearLogs,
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
                                    text = strings.emptyLogs,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF6B7280),
                                    modifier = Modifier.padding(16.dp)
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
}

@Composable
private fun DeveloperModeCard(
    isDevMode: Boolean,
    strings: UiStrings,
    onToggleDevMode: (Boolean) -> Unit,
    onSendTestNote: () -> Unit,
    onSendTestCc: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        border = BorderStroke(1.dp, Color(0xFF1F2937)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = null,
                        tint = if (isDevMode) Color(0xFF38BDF8) else Color(0xFF6B7280),
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = strings.devModeTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFF9FAFB)
                        )
                        Text(
                            text = strings.devModeDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp
                        )
                    }
                }
                Switch(
                    checked = isDevMode,
                    onCheckedChange = onToggleDevMode
                )
            }

            AnimatedVisibility(visible = isDevMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSendTestNote,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = Color(0xFF38BDF8)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.testNoteBtn,
                            fontSize = 12.sp,
                            color = Color(0xFF38BDF8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onSendTestCc,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, Color(0xFF818CF8)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = strings.testCcBtn,
                            fontSize = 12.sp,
                            color = Color(0xFF818CF8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    permissionsGranted: Boolean,
    strings: UiStrings,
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
                    text = if (permissionsGranted) strings.permGranted else strings.permNeeded,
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
                    Text(text = strings.grantPerm, color = Color(0xFF111827), fontWeight = FontWeight.SemiBold)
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
    strings: UiStrings,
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
                    text = if (isBleActive) strings.bleActive else strings.bleStopped,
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
private fun LastMidiMessageCard(uiState: MidiBridgeUiState, strings: UiStrings) {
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
                    text = strings.lastMidiTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF9CA3AF),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = strings.packetCount(uiState.forwardedPacketCount),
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
                        maxLines = 2,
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
