package com.zerocrank.coldstart

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import java.util.Locale
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val TabularMono = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum")
private val TabularSans = TextStyle(fontFeatureSettings = "tnum")
private val FUEL_DTCS = setOf("P0171", "P0172", "P0174", "P0175", "P0087")

@Composable
private fun ColdStartHeader(vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = CircleShape,
                color = SurfaceContainer,
                border = BorderStroke(1.dp, OutlineVariant),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CoolStartVectorLogo(Modifier.size(18.dp))
                    Text(
                        "CoolStart · ${vm.temp.roundToInt()}°C",
                        color = Color.White,
                        fontSize = 14.sp,
                        style = TabularSans,
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = SurfaceContainer,
                border = BorderStroke(1.dp, OutlineVariant),
                modifier = Modifier.clip(CircleShape).clickable { vm.hindi = !vm.hindi },
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "EN",
                        color = if (!vm.hindi) IceBlue else OnSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text("|", color = OnSurfaceVariant, fontSize = 11.sp)
                    Text(
                        "हिं",
                        color = if (vm.hindi) IceBlue else OnSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = SurfaceContainer,
                border = BorderStroke(1.dp, if (vm.adminUnlocked) IceBlue else OutlineVariant),
                modifier = Modifier.clip(CircleShape).clickable {
                    if (vm.adminUnlocked) vm.tab = 5 else vm.showAdminLogin = true
                },
            ) {
                Box(Modifier.padding(9.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        if (vm.adminUnlocked) Icons.Outlined.AdminPanelSettings else Icons.Outlined.Lock,
                        contentDescription = "Admin",
                        tint = if (vm.adminUnlocked) IceBlue else OnSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        val context = LocalContext.current
        var pendingBle by remember { mutableStateOf(false) }
        val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            if (grants.values.all { it }) {
                if (pendingBle) vm.onSelectBle(context) else vm.onSelectLiveObd2(context)
            } else {
                vm.switchToSimulator("Bluetooth permission denied — using Cold Simulator.")
            }
        }

        fun launchBluetooth(isBle: Boolean) {
            pendingBle = isBle
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val needed = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
                val missing = needed.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                if (missing) btLauncher.launch(needed)
                else if (isBle) vm.onSelectBle(context) else vm.onSelectLiveObd2(context)
            } else {
                if (isBle) vm.onSelectBle(context) else vm.onSelectLiveObd2(context)
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ModePill(
                label = "Auto / BT Classic",
                icon = Icons.Outlined.Bluetooth,
                selected = !vm.simulatedMode && vm.connectionMode == ObdConnectionMode.AUTO_CLASSIC,
                selectedBg = IceBlue,
                selectedFg = OnIceBlue,
            ) { launchBluetooth(isBle = false) }
            ModePill(
                label = "BLE",
                icon = Icons.Outlined.BluetoothSearching,
                selected = !vm.simulatedMode && vm.connectionMode == ObdConnectionMode.BLE,
                selectedBg = IceBlue,
                selectedFg = OnIceBlue,
            ) { launchBluetooth(isBle = true) }
            ModePill(
                label = "Wi-Fi",
                icon = Icons.Outlined.Wifi,
                selected = !vm.simulatedMode && vm.connectionMode == ObdConnectionMode.WIFI,
                selectedBg = IceBlue,
                selectedFg = OnIceBlue,
            ) { vm.showWifiDialog = true }
            ModePill(
                label = "Simulator",
                icon = Icons.Outlined.AcUnit,
                selected = vm.simulatedMode,
                selectedBg = Amber,
                selectedFg = OnAmber,
            ) { vm.switchToSimulator() }
        }
        Text(
            "Pro tablets (Autel/Launch/Bosch) are closed ecosystems — use Import Report to analyze their scan codes in CoolStart.",
            color = OnSurfaceVariant,
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )

        Surface(
            shape = CircleShape,
            color = SurfaceContainer,
            border = BorderStroke(1.dp, OutlineVariant),
        ) {
            Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ModePill(
                    label = "Battery / Cold Start",
                    icon = Icons.Outlined.BatteryAlert,
                    selected = !vm.fuelEmptyMode,
                    selectedBg = IceBlue,
                    selectedFg = OnIceBlue,
                    modifier = Modifier.weight(1f),
                ) { vm.fuelEmptyMode = false }
                ModePill(
                    label = "Fuel Empty",
                    icon = Icons.Outlined.LocalGasStation,
                    selected = vm.fuelEmptyMode,
                    selectedBg = Crimson,
                    selectedFg = Color.White,
                    modifier = Modifier.weight(1f),
                ) { vm.fuelEmptyMode = true }
            }
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    selectedBg: Color,
    selectedFg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clip(CircleShape).clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) selectedBg else Color.Transparent,
    ) {
        Row(
            Modifier.padding(vertical = 7.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = if (selected) selectedFg else OnSurfaceVariant, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                color = if (selected) selectedFg else OnSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun Page(vm: MainViewModel, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ColdStartHeader(vm)
        if (vm.temp >= 100f) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Crimson.copy(alpha = 0.2f),
                border = BorderStroke(1.dp, Crimson),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = Crimson, modifier = Modifier.size(20.dp))
                    Text(
                        if (vm.hindi) "इंजन अधिक गर्म हो रहा है — सुरक्षित रूप से गाड़ी रोकें"
                        else "Engine Overheating — Pull over safely",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        val fuelDtc = vm.codes.firstOrNull { it in FUEL_DTCS }
        if (fuelDtc != null && !vm.fuelEmptyMode) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Amber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, Amber.copy(alpha = 0.6f)),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Fuel DTC $fuelDtc detected",
                        color = Amber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { vm.fuelEmptyMode = true; vm.tab = 2 },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Crimson, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text("Fuel Empty SOS", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        if (vm.loading) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth().clip(CircleShape),
                color = IceBlue,
                trackColor = SurfaceContainerHigh,
            )
        }
        vm.error?.let {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Crimson.copy(alpha = 0.15f),
                border = BorderStroke(1.dp, Crimson.copy(alpha = 0.5f)),
            ) {
                Text(it, color = Crimson, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
            }
        }
        content()
    }
}

@Composable
private fun DarkCard(
    borderColor: Color = OutlineVariant,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = SurfaceContainer,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun PillBadge(text: String, bg: Color, fg: Color) {
    Surface(shape = CircleShape, color = bg) {
        Text(
            text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            style = TabularMono,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun SourceBadge(source: String) =
    if (source == "nova") PillBadge("Nova", SuccessGreen, OnSuccessGreen)
    else PillBadge("Fallback", Amber, OnAmber)

@Composable
fun SimulatorScreen(vm: MainViewModel) = Page(vm) {
    DarkCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (vm.hindi) "कोल्ड-स्टार्ट स्कैन" else "Cold-Start Scan",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    vm.obdStatus ?: if (vm.simulatedMode) {
                        if (vm.hindi) "जोखिम स्कोरिंग जांचने के लिए मान बदलें।"
                        else "Adjust winter telemetry inputs to test risk scoring."
                    } else {
                        "Polling live ATRV (voltage) & 0105 (coolant) via Bluetooth SPP."
                    },
                    color = if (vm.obdConnectedDevice != null) SuccessGreen else OnSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (vm.simulatedMode) PillBadge("SIMULATED", Amber, OnAmber)
            else PillBadge("LIVE OBD2", SuccessGreen, OnSuccessGreen)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val (badgeBg, badgeFg) = when {
                vm.adapterBadge.startsWith("Genuine") -> SuccessGreen.copy(alpha = 0.2f) to SuccessGreen
                vm.adapterBadge.startsWith("V2.1") -> Amber.copy(alpha = 0.2f) to Amber
                else -> SurfaceContainerHigh to OnSurfaceVariant
            }
            PillBadge(vm.adapterBadge, badgeBg, badgeFg)
            Text(
                "VIN: ${vm.vin ?: "Unavailable"}",
                color = OnSurfaceVariant,
                fontSize = 11.sp,
                style = TabularMono,
            )
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PresetChip("Dead battery") { vm.setReadings(11.3f, 4f, setOf("P0562")) }
        PresetChip("Weak + misfire") { vm.setReadings(12.2f, 6f, setOf("P0300")) }
        PresetChip("Healthy") { vm.setReadings(12.7f, 22f, emptySet()) }
    }

    DarkCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.BatteryAlert, null, tint = Amber, modifier = Modifier.size(18.dp))
                Text("Battery Voltage", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("%.1f V".format(vm.voltage), color = Amber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = TabularMono)
        }
        Slider(
            value = vm.voltage,
            onValueChange = { vm.setReadings(v = it) },
            valueRange = 10f..13.2f,
            colors = SliderDefaults.colors(thumbColor = IceBlue, activeTrackColor = IceBlue, inactiveTrackColor = SurfaceContainerHigh),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("10.0 V (Dead)", color = OnSurfaceVariant, fontSize = 12.sp, style = TabularMono)
            Text("12.6 V (Healthy)", color = OnSurfaceVariant, fontSize = 12.sp, style = TabularMono)
        }

        HorizontalDivider(color = OutlineVariant)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Thermostat, null, tint = IceBlue, modifier = Modifier.size(18.dp))
                Text("Coolant Temp", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("${vm.temp.roundToInt()}°C", color = IceBlue, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = TabularMono)
        }
        Slider(
            value = vm.temp,
            onValueChange = { vm.setReadings(t = it) },
            valueRange = -10f..120f,
            colors = SliderDefaults.colors(thumbColor = IceBlue, activeTrackColor = IceBlue, inactiveTrackColor = SurfaceContainerHigh),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("-10°C (Freezing)", color = OnSurfaceVariant, fontSize = 12.sp, style = TabularMono)
            Text("120°C (Hot)", color = OnSurfaceVariant, fontSize = 12.sp, style = TabularMono)
        }

        HorizontalDivider(color = OutlineVariant)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.WarningAmber, null, tint = Crimson, modifier = Modifier.size(18.dp))
                Text("Fault Code", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            val desc = when {
                "P0562" in vm.codes -> "Low System Voltage"
                "P0300" in vm.codes -> "Random Misfire"
                "P0171" in vm.codes -> "System Too Lean (Fuel)"
                vm.codes.isNotEmpty() -> "${vm.codes.size} Active DTC"
                else -> "No active fault codes"
            }
            Text(desc, color = OnSurfaceVariant, fontSize = 12.sp)
        }
        val displayedCodes = (listOf("P0562", "P0300", "P0171") + vm.codes.sorted()).distinct()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            displayedCodes.take(4).forEach { code ->
                val on = code in vm.codes
                Surface(
                    shape = CircleShape,
                    color = SurfaceContainerHigh,
                    border = BorderStroke(1.dp, if (on) IceBlue else OutlineVariant),
                    modifier = Modifier.clip(CircleShape).clickable {
                        vm.setReadings(c = if (on) vm.codes - code else vm.codes + code)
                    },
                ) {
                    Text(
                        code,
                        color = if (on) Color.White else OnSurfaceVariant,
                        fontSize = 12.sp,
                        style = TabularMono,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }
            val noneSelected = vm.codes.isEmpty()
            Surface(
                shape = CircleShape,
                color = SurfaceContainerHigh,
                border = BorderStroke(1.dp, if (noneSelected) IceBlue else OutlineVariant),
                modifier = Modifier.clip(CircleShape).clickable { vm.setReadings(c = emptySet()) },
            ) {
                Text(
                    "NONE",
                    color = if (noneSelected) Color.White else OnSurfaceVariant,
                    fontSize = 12.sp,
                    style = TabularMono,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                )
            }
        }

        Button(
            onClick = vm::analyze,
            enabled = !vm.loading,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
        ) {
            Icon(Icons.Outlined.Analytics, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (vm.hindi) "जोखिम का विश्लेषण करें" else "Analyze Risk",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        val liveConnected = !vm.simulatedMode && vm.obdConnectedDevice != null
        OutlinedButton(
            onClick = { vm.showClearDtcDialog = true },
            enabled = liveConnected,
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            border = BorderStroke(1.dp, if (liveConnected) Crimson.copy(alpha = 0.7f) else OutlineVariant),
        ) {
            Icon(Icons.Outlined.DeleteSweep, null, tint = if (liveConnected) Crimson else OnSurfaceVariant, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (liveConnected) "Clear Fault Codes (Mode 04)" else "Clear Fault Codes (Connect Live OBD2)",
                color = if (liveConnected) Crimson else OnSurfaceVariant,
                fontSize = 13.sp,
            )
        }
        vm.clearDtcMessage?.let { Text(it, color = Amber, fontSize = 12.sp) }
    }

    DarkCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Import Pro Report / Manual DTC", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Paste Autel / Launch / Bosch scan output or comma-separated DTCs.", color = OnSurfaceVariant, fontSize = 12.sp)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = { vm.showImportReportDialog = true },
                shape = CircleShape,
                border = BorderStroke(1.dp, IceBlue.copy(alpha = 0.7f)),
            ) { Text("Import", color = IceBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }
    }

    Obd2PortGuideCard(vm)
}

@Composable
private fun Obd2PortGuideCard(vm: MainViewModel) {
    var expanded by remember { mutableStateOf(false) }
    DarkCard {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.HelpOutline, null, tint = IceBlue, modifier = Modifier.size(18.dp))
                Text(
                    if (vm.hindi) "मेरा OBD2 पोर्ट कहाँ है?" else "Where is my OBD2 Port?",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(if (expanded) "Hide" else "Guide", color = IceBlue, fontSize = 12.sp)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(150)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val steps = if (vm.hindi) {
                    listOf(
                        "1. स्टीयरिंग व्हील के नीचे (ड्राइवर साइड): अधिकांश भारतीय कारों (Maruti, Hyundai, Tata) में स्टीयरिंग के नीचे 16-पिन पोर्ट होता है।",
                        "2. केबिन फ्यूज़ बॉक्स के पास: डैशबोर्ड के निचले कोने में छोटा प्लास्टिक कवर खोलकर देखें।",
                        "3. निचला डैशबोर्ड पैनल / सेंटर कंसोल: कुछ मॉडलों में हैंडब्रेक या ग्लवबॉक्स के पास पोर्ट होता है।",
                    )
                } else {
                    listOf(
                        "1. Under Driver Steering Column: Most Indian cars (Maruti, Hyundai, Tata) place the 16-pin D-shaped port just above the pedals.",
                        "2. Near Cabin Fuse Box: Check behind the small removable cover on the lower right/left dashboard edge.",
                        "3. Lower Dashboard Panel: Some models place it behind a small flap near the center console or glovebox.",
                    )
                }
                steps.forEach { line ->
                    Text(line, color = OnSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
        }
    }
}

@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = SurfaceContainer,
        border = BorderStroke(1.dp, OutlineVariant),
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick),
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
    }
}

@Composable
fun MechanicScreen(vm: MainViewModel) = Page(vm) {
    val context = LocalContext.current
    var selectedDtc by remember(vm.codes) { mutableStateOf(vm.codes.sorted().firstOrNull() ?: "P0300") }
    var dtcExpanded by remember { mutableStateOf(true) }
    val correlation = remember(vm.codes, vm.selectedBrand) {
        DtcRepository.correlate(context, vm.codes, vm.selectedBrand)
    }

    val a = vm.analysis
    if (a == null) {
        DarkCard {
            Text("No Scan Result Yet", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("Set telemetry in Cold Simulator and tap Analyze Risk.", color = OnSurfaceVariant, fontSize = 14.sp)
            Button(
                onClick = { vm.tab = 0 },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
            ) { Text("Open Cold Simulator", fontWeight = FontWeight.SemiBold) }
        }
        correlation?.let {
            MultiCodeCorrelationCard(vm, it) { code -> selectedDtc = code; dtcExpanded = true }
        }
        DtcDictionaryCard(
            vm = vm,
            selectedCode = selectedDtc,
            expanded = dtcExpanded,
            onToggleExpand = { dtcExpanded = !dtcExpanded },
            onSelectCode = { selectedDtc = it; dtcExpanded = true },
        )
        MechanicVoiceChatSection(vm)
        return@Page
    }

    val riskColor = when (a.level) {
        "HIGH" -> Crimson
        "MEDIUM" -> Amber
        else -> IceBlue
    }
    val segmentColors = listOf(Amber, IceBlue, Crimson, SuccessGreen)

    DarkCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val animatedSweep by animateFloatAsState(
                targetValue = (a.score.coerceIn(0, 100) / 100f) * 360f,
                animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                label = "riskSweep",
            )
            Box(Modifier.size(108.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(SurfaceContainerHigh, -90f, 360f, false, style = stroke)
                    drawArc(riskColor, -90f, animatedSweep, false, style = stroke)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${a.score}/100", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, style = TabularSans)
                    Text(a.level, color = riskColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReadoutRow("Battery", "%.1fV".format(vm.voltage), Amber)
                ReadoutRow("Coolant", "${vm.temp.roundToInt()}°C", IceBlue)
                ReadoutRow("Fault DTC", vm.codes.joinToString(",").ifEmpty { "NONE" }, Crimson)
                ReadoutRow("VIN", vm.vin ?: "Unavailable", OnSurfaceVariant)
            }
        }

        HorizontalDivider(color = OutlineVariant)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("SCORE BREAKDOWN", color = OnSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            val eq = if (a.breakdown.isEmpty()) "0/100" else a.breakdown.joinToString(" + ") { "${it.points}" } + " = ${a.score}/100"
            Text(eq, color = Color.White, fontSize = 12.sp, style = TabularMono)
        }

        Row(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(SurfaceContainerHigh),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            a.breakdown.forEachIndexed { idx, item ->
                if (item.points > 0) {
                    Box(
                        Modifier
                            .weight(item.points.toFloat())
                            .fillMaxHeight()
                            .background(segmentColors[idx % segmentColors.size]),
                    )
                }
            }
        }

        if (a.breakdown.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                a.breakdown.forEachIndexed { idx, item ->
                    val dotColor = segmentColors[idx % segmentColors.size]
                    val shortLabel = when {
                        item.reason.contains("battery", ignoreCase = true) || item.reason.contains("charging", ignoreCase = true) ->
                            "%.1fV: +%d".format(vm.voltage, item.points)
                        item.reason.contains("coolant", ignoreCase = true) ->
                            "${vm.temp.roundToInt()}°C: +${item.points}"
                        item.reason.contains("P0562") -> "P0562: +${item.points}"
                        item.reason.contains("P030") -> "P030x: +${item.points}"
                        else -> "+${item.points}"
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        color = SurfaceContainerHigh,
                        border = BorderStroke(1.dp, OutlineVariant),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                            Spacer(Modifier.width(5.dp))
                            Text(shortLabel, color = Color.White, fontSize = 11.sp, style = TabularMono)
                        }
                    }
                }
            }
        }
    }

    var ttsReady by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var ttsNote by remember { mutableStateOf<String?>(null) }
    val tts = remember(context) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                instance?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) { speaking = true }
                    override fun onDone(utteranceId: String?) { speaking = false }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { speaking = false }
                })
            }
        }
        instance
    }
    DisposableEffect(tts) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    DarkCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = IceBlue, modifier = Modifier.size(18.dp))
                Text(
                    if (vm.hindi) "AI मैकेनिक निदान" else "AI Mechanic Diagnosis",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            SourceBadge(a.source)
        }

        Button(
            onClick = {
                if (!ttsReady) {
                    ttsNote = "Voice engine is still initializing or unavailable on this device."
                    return@Button
                }
                if (speaking) {
                    tts.stop()
                    speaking = false
                    return@Button
                }
                ttsNote = null
                val hiLocale = Locale("hi", "IN")
                var useHindi = vm.hindi
                if (useHindi) {
                    val res = tts.setLanguage(hiLocale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        useHindi = false
                        ttsNote = "Hindi voice data is not installed; reading diagnosis in English."
                        tts.setLanguage(Locale.US)
                    }
                } else {
                    val res = tts.setLanguage(Locale.US)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        ttsNote = "Text-to-speech voice data is not available on this device."
                        return@Button
                    }
                }
                val dtcList = vm.codes.sorted()
                val dictCode = dtcList.firstOrNull() ?: selectedDtc.takeIf { it.isNotBlank() }
                val dictEntry = dictCode?.let { DtcRepository.lookup(context, it, vm.selectedBrand) }
                val overheatEn = if (vm.temp >= 100f) "Warning: Engine overheating! Pull over safely. " else ""
                val overheatHi = if (vm.temp >= 100f) "चेतावनी: इंजन अधिक गर्म हो रहा है! सुरक्षित रूप से गाड़ी रोकें। " else ""
                val corrEn = correlation?.let { "${it.titleEn}. ${it.summaryEn} " } ?: ""
                val corrHi = correlation?.let { "${it.titleHi}. ${it.summaryHi} " } ?: ""
                val dtcEn = when {
                    dtcList.isEmpty() -> "No active fault codes. "
                    dictEntry != null -> "Fault code ${dictEntry.code}: ${dictEntry.titleEn}. ${dictEntry.actionEn} "
                    else -> "Detected fault codes: ${dtcList.joinToString(", ")}. "
                }
                val dtcHi = when {
                    dtcList.isEmpty() -> "कोई सक्रिय फॉल्ट कोड नहीं है। "
                    dictEntry != null -> "फॉल्ट कोड ${dictEntry.code}: ${dictEntry.titleHi}. ${dictEntry.actionHi} "
                    else -> "मिले फॉल्ट कोड: ${dtcList.joinToString(", ")}। "
                }
                val script = if (useHindi) {
                    "${overheatHi}${corrHi}जोखिम स्कोर 100 में से ${a.score}. ${dtcHi}${a.summary.hi}. " +
                        a.steps.mapIndexed { i, s -> "कदम ${i + 1}: ${s.hi}" }.joinToString(". ")
                } else {
                    "${overheatEn}${corrEn}Risk score ${a.score} out of 100. ${dtcEn}${a.summary.en}. " +
                        a.steps.mapIndexed { i, s -> "Step ${i + 1}: ${s.en}" }.joinToString(". ")
                }
                speaking = true
                tts.speak(script, TextToSpeech.QUEUE_FLUSH, null, "coldstart_diag")
            },
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (speaking) Amber else IceBlue,
                contentColor = if (speaking) OnAmber else OnIceBlue,
            ),
        ) {
            Icon(
                if (speaking) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.VolumeUp,
                null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (speaking) (if (vm.hindi) "रोकें" else "Stop")
                else (if (vm.hindi) "🔊 सुनें" else "🔊 Listen"),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        ttsNote?.let { Text(it, color = Amber, fontSize = 12.sp) }

        val activeDtcs = vm.codes.sorted()
        if (activeDtcs.isEmpty()) {
            Text(
                if (vm.hindi) "कोई सक्रिय फॉल्ट कोड नहीं है" else "No active fault codes",
                color = OnSurfaceVariant,
                fontSize = 12.sp,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activeDtcs.forEach { code ->
                    Surface(
                        shape = CircleShape,
                        color = Crimson.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, if (selectedDtc == code) IceBlue else Color.Transparent),
                        modifier = Modifier.clip(CircleShape).clickable {
                            selectedDtc = code
                            dtcExpanded = true
                        },
                    ) {
                        Text(
                            code,
                            color = Crimson,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularMono,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        Text(a.summary.get(vm.hindi), color = OnSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp)

        val checked = remember(a) { mutableStateListOf(*Array(a.steps.size) { false }) }
        a.steps.forEachIndexed { idx, step ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SurfaceContainerHigh,
                border = BorderStroke(1.dp, OutlineVariant),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable {
                    checked[idx] = !checked[idx]
                },
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Checkbox(
                        checked = checked[idx],
                        onCheckedChange = { checked[idx] = it },
                        colors = CheckboxDefaults.colors(checkedColor = IceBlue, uncheckedColor = OnSurfaceVariant),
                    )
                    Text("${idx + 1}. ${step.get(vm.hindi)}", color = Color.White, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        }
    }

    correlation?.let {
        MultiCodeCorrelationCard(vm, it) { code -> selectedDtc = code; dtcExpanded = true }
    }

    DtcDictionaryCard(
        vm = vm,
        selectedCode = selectedDtc,
        expanded = dtcExpanded,
        onToggleExpand = { dtcExpanded = !dtcExpanded },
        onSelectCode = { selectedDtc = it; dtcExpanded = true },
    )

    MechanicVoiceChatSection(vm)

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { shareDiagnosticReport(context, vm, a) },
            modifier = Modifier.weight(1f).height(50.dp),
            shape = CircleShape,
            border = BorderStroke(1.dp, IceBlue.copy(alpha = 0.7f)),
        ) {
            Icon(Icons.Outlined.Share, null, tint = IceBlue, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Share Report", color = IceBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Button(
            onClick = { vm.tab = 2 },
            modifier = Modifier.weight(1f).height(50.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Crimson, contentColor = Color.White),
        ) {
            Icon(Icons.Outlined.Sos, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("SOS Dispatch", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MechanicVoiceChatSection(vm: MainViewModel) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var triggerSosOnSend by remember { mutableStateOf(false) }
    var voiceError by remember { mutableStateOf<String?>(null) }

    val voiceManager = remember(context) {
        var mgr: MechanicVoiceManager? = null
        mgr = MechanicVoiceManager(
            context = context,
            onTranscript = { spoken ->
                draft = spoken
                vm.sendMechanicChat(
                    context = context,
                    userMessage = spoken,
                    triggerSos = triggerSosOnSend,
                    onOfflineError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
                    onReply = { reply -> mgr?.speak(reply, vm.hindi) },
                )
            },
            onListeningChanged = { listening = it },
            onError = { err -> voiceError = err },
        )
        mgr
    }

    DisposableEffect(voiceManager) {
        onDispose { voiceManager.release() }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            voiceError = null
            voiceManager.startListening(vm.hindi)
        } else {
            voiceError = "Microphone permission is required for voice input."
        }
    }

    DarkCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.RecordVoiceOver, null, tint = IceBlue, modifier = Modifier.size(18.dp))
                Text(
                    if (vm.hindi) "लाइव AI मैकेनिक चैट" else "Live AI Mechanic Voice",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            PillBadge(
                if (vm.hindi) "hi-IN" else "en-IN",
                IceBlue.copy(alpha = 0.2f),
                IceBlue,
            )
        }

        // 3 Live Status Cards
        val activeCode = vm.codes.sorted().firstOrNull() ?: "NONE"
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusMiniCard("Garage /ack", vm.chatGarageStatus, SuccessGreen, Modifier.weight(1f))
            StatusMiniCard("Family Alert", vm.chatSnsStatus, Amber, Modifier.weight(1f))
            StatusMiniCard("Fault $activeCode", vm.chatSeverity, Crimson, Modifier.weight(1f))
        }

        // Scrolling Chat Transcript
        if (vm.chatMessages.isEmpty()) {
            Text(
                if (vm.hindi) "माइक दबाकर या टाइप करके AI मैकेनिक से पूछें।"
                else "Tap Mic or type below to talk to CoolStart Mechanic (Amazon Bedrock).",
                color = OnSurfaceVariant,
                fontSize = 12.sp,
            )
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                vm.chatMessages.forEach { msg ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (msg.isUser) IceBlue.copy(alpha = 0.22f) else SurfaceContainerHigh,
                            border = BorderStroke(1.dp, if (msg.isUser) IceBlue.copy(alpha = 0.5f) else OutlineVariant),
                            modifier = Modifier.widthIn(max = 280.dp),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    if (msg.isUser) "You · ${msg.timestamp}" else "CoolStart Mechanic · ${msg.timestamp}",
                                    color = if (msg.isUser) IceBlue else SuccessGreen,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(msg.text, color = Color.White, fontSize = 13.sp, lineHeight = 18.sp)
                            }
                        }
                    }
                }
            }
        }

        if (vm.chatLoading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape), color = IceBlue, trackColor = SurfaceContainerHigh)
        }
        voiceError?.let { Text(it, color = Amber, fontSize = 12.sp) }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text(if (vm.hindi) "सवाल लिखें..." else "Ask mechanic...", fontSize = 12.sp, color = OnSurfaceVariant) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = IceBlue,
                    unfocusedBorderColor = OutlineVariant,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                ),
            )
            IconButton(
                onClick = {
                    if (listening) {
                        voiceManager.stopListening()
                    } else {
                        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            voiceError = null
                            voiceManager.startListening(vm.hindi)
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                },
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (listening) Crimson else IceBlue.copy(alpha = 0.2f)),
            ) {
                Icon(
                    if (listening) Icons.Outlined.Stop else Icons.Outlined.Mic,
                    contentDescription = "Voice Input",
                    tint = if (listening) Color.White else IceBlue,
                )
            }
            Button(
                onClick = {
                    val text = draft
                    draft = ""
                    vm.sendMechanicChat(
                        context = context,
                        userMessage = text,
                        triggerSos = triggerSosOnSend,
                        onOfflineError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
                        onReply = { reply -> voiceManager.speak(reply, vm.hindi) },
                    )
                },
                enabled = draft.isNotBlank() && !vm.chatLoading,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
            ) { Text("Send", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = triggerSosOnSend,
                onClick = { triggerSosOnSend = !triggerSosOnSend },
                label = { Text("Trigger SNS SOS on reply", fontSize = 11.sp) },
            )
        }

        // Compact Bottom Timeline
        HorizontalDivider(color = OutlineVariant)
        val faultDetected = vm.codes.isNotEmpty() || vm.analysis != null
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TimelineStep("Fault Detected", faultDetected, Modifier.weight(1f))
            Text("→", color = OnSurfaceVariant, fontSize = 12.sp)
            TimelineStep("Mechanic Live", vm.chatLiveActive, Modifier.weight(1f))
            Text("→", color = OnSurfaceVariant, fontSize = 12.sp)
            TimelineStep("SNS Alert Sent", vm.chatSnsSent, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatusMiniCard(title: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = SurfaceContainerHigh,
        border = BorderStroke(1.dp, OutlineVariant),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = OnSurfaceVariant, fontSize = 10.sp)
            Text(value, color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun TimelineStep(label: String, active: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(if (active) SuccessGreen else SurfaceContainerHigh),
        )
        Text(
            label,
            color = if (active) Color.White else OnSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun MultiCodeCorrelationCard(
    vm: MainViewModel,
    correlation: DtcCorrelation,
    onInspectCode: (String) -> Unit,
) {
    DarkCard(borderColor = Amber.copy(alpha = 0.7f)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Hub, null, tint = Amber, modifier = Modifier.size(18.dp))
                Text(
                    if (vm.hindi) "पहले क्या जाँचें" else "What to Check First",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            PillBadge("Check: ${correlation.checkFirstCode}", Amber, OnAmber)
        }
        Text(
            if (vm.hindi) correlation.titleHi else correlation.titleEn,
            color = Amber,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            if (vm.hindi) correlation.summaryHi else correlation.summaryEn,
            color = Color.White,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
        TextButton(onClick = { onInspectCode(correlation.checkFirstCode) }) {
            Text("Inspect ${correlation.checkFirstCode} in Dictionary", color = IceBlue, fontSize = 12.sp)
        }
    }
}

@Composable
private fun DtcDictionaryCard(
    vm: MainViewModel,
    selectedCode: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelectCode: (String) -> Unit,
) {
    val context = LocalContext.current
    var query by remember(selectedCode) { mutableStateOf(selectedCode) }
    val normalized = query.trim().uppercase()
    val entry = remember(normalized, vm.selectedBrand) {
        if (normalized.length >= 4) DtcRepository.lookup(context, normalized, vm.selectedBrand) else null
    }

    LaunchedEffect(entry?.code, entry?.isKnown) {
        if (entry != null && !entry.isKnown) {
            vm.lookupDtcWithAi(entry.code)
        }
    }

    DarkCard {
        Row(
            Modifier.fillMaxWidth().clickable { onToggleExpand() },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.MenuBook, null, tint = IceBlue, modifier = Modifier.size(18.dp))
                Text(
                    if (vm.hindi) "ऑफ़लाइन DTC शब्दकोश" else "OBD2 Fault Code Dictionary",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(if (expanded) "Hide" else "Show", color = IceBlue, fontSize = 12.sp)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    val up = it.uppercase().take(6)
                    query = up
                    if (up.length == 5) onSelectCode(up)
                },
                placeholder = { Text("Search code like P0300", fontSize = 12.sp, color = OnSurfaceVariant) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                textStyle = TabularMono.copy(color = Color.White, fontSize = 14.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = IceBlue,
                    unfocusedBorderColor = OutlineVariant,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                ),
            )
            Button(
                onClick = { if (normalized.isNotBlank()) onSelectCode(normalized) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
            ) { Text("Lookup", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DtcRepository.supportedBrands.forEach { brand ->
                val selected = vm.selectedBrand == brand
                Surface(
                    shape = CircleShape,
                    color = if (selected) IceBlue.copy(alpha = 0.2f) else SurfaceContainerHigh,
                    border = BorderStroke(1.dp, if (selected) IceBlue else OutlineVariant),
                    modifier = Modifier.clip(CircleShape).clickable { vm.selectedBrand = brand },
                ) {
                    Text(
                        brand,
                        color = if (selected) IceBlue else OnSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = expanded && entry != null,
            enter = expandVertically(tween(220)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(150)),
        ) {
            entry?.let { item ->
                val (sevBg, sevFg) = when (item.severity) {
                    "HIGH" -> Crimson.copy(alpha = 0.2f) to Crimson
                    "LOW" -> IceBlue.copy(alpha = 0.2f) to IceBlue
                    else -> Amber.copy(alpha = 0.2f) to Amber
                }
                val aiExtra = vm.aiDtcExplanations[item.code]
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceContainerHigh,
                    border = BorderStroke(1.dp, OutlineVariant),
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                PillBadge(item.code, IceBlue.copy(alpha = 0.2f), IceBlue)
                                item.brand?.let { PillBadge(it, SurfaceContainer, OnSurfaceVariant) }
                            }
                            PillBadge(item.severity, sevBg, sevFg)
                        }
                        Text(item.title(vm.hindi), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(item.action(vm.hindi), color = OnSurfaceVariant, fontSize = 13.sp, lineHeight = 19.sp)
                        if (!item.isKnown) {
                            if (aiExtra != null) {
                                HorizontalDivider(color = OutlineVariant)
                                PillBadge("AI Mechanic (${aiExtra.source})", SuccessGreen.copy(alpha = 0.2f), SuccessGreen)
                                Text(aiExtra.summary.get(vm.hindi), color = Color.White, fontSize = 13.sp, lineHeight = 18.sp)
                                aiExtra.steps.forEachIndexed { i, st ->
                                    Text("${i + 1}. ${st.get(vm.hindi)}", color = OnSurfaceVariant, fontSize = 12.sp)
                                }
                            } else if (vm.aiDtcLoading) {
                                Text("Asking AI Mechanic...", color = IceBlue, fontSize = 12.sp)
                            } else {
                                OutlinedButton(
                                    onClick = { vm.lookupDtcWithAi(item.code) },
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, IceBlue.copy(alpha = 0.6f)),
                                ) { Text("Retry AI Lookup", color = IceBlue, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadoutRow(label: String, value: String, valueColor: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = OnSurfaceVariant, fontSize = 12.sp)
        Text(value, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = TabularMono)
    }
}

@Composable
fun SosScreen(vm: MainViewModel) = Page(vm) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.ensureLocalStores(context) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) sendWithLocation(context, vm) else vm.sendSos(null, null)
    }

    Button(
        onClick = {
            val granted = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) sendWithLocation(context, vm)
            else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        },
        modifier = Modifier.fillMaxWidth().height(58.dp),
        enabled = !vm.loading,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Crimson, contentColor = Color.White),
    ) {
        Icon(Icons.Outlined.EmergencyShare, null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("SEND SOS", fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }

    val s = vm.sos
    if (s == null) {
        DarkCard {
            Text("Ready for Auto-Dispatch", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Tap SEND SOS to alert your mechanic with your GPS pin and OBD2 readings, then wait for confirmation.",
                color = OnSurfaceVariant,
                fontSize = 13.sp,
            )
        }
    } else {
        val st = vm.status
        val confirmed = st?.confirmed == true
        DarkCard(borderColor = if (confirmed) SuccessGreen.copy(alpha = 0.6f) else Amber.copy(alpha = 0.6f)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background((if (confirmed) SuccessGreen else Amber).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (confirmed) Icons.Outlined.CheckCircle else Icons.Outlined.HourglassTop,
                            null,
                            tint = if (confirmed) SuccessGreen else Amber,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            if (confirmed) "Mechanic confirmed · ${st?.eta.orEmpty()}" else "Waiting for mechanic...",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularSans,
                        )
                        Text(
                            if (confirmed) "Live ETA confirmed via /ack" else if (s.notified) "Broadcast sent · Awaiting /ack" else "SNS alert not delivered",
                            color = OnSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
                if (confirmed) PillBadge("Confirmed", SuccessGreen, OnSuccessGreen)
                else PillBadge("Pending", Amber, OnAmber)
            }
            if (!confirmed) {
                if (vm.polling) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape), color = Amber, trackColor = SurfaceContainerHigh)
                } else {
                    TextButton(onClick = vm::startPolling) { Text("Poll status again", color = IceBlue) }
                }
            }
        }

        DarkCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.EmergencyShare, null, tint = IceBlue, modifier = Modifier.size(18.dp))
                    Text("AI Dispatch Draft", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                SourceBadge(s.source)
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = IceBlue.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, IceBlue.copy(alpha = 0.35f)),
            ) {
                Text(s.mechanicMessage, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(14.dp))
            }

            Text("Delay note: ${s.delayNote}", color = OnSurfaceVariant, fontSize = 13.sp, lineHeight = 19.sp)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AttachmentChip("GPS Pin Attached")
                AttachmentChip("OBD2 Snapshot")
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { shareWhatsApp(context, s.mechanicMessage) },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = OnSuccessGreen),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Chat, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("WhatsApp", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { shareSms(context, s.mechanicMessage) },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
                ) {
                    Icon(Icons.Outlined.Sms, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("SMS", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    EmergencyContactCard(vm)
    NearestGaragesSection(vm)
}

@Composable
private fun EmergencyContactCard(vm: MainViewModel) {
    val context = LocalContext.current
    val saved = vm.emergencyContact
    var editing by remember { mutableStateOf(!saved.hasAny) }
    var name by remember(saved) { mutableStateOf(saved.name) }
    var email by remember(saved) { mutableStateOf(saved.email) }
    var phone by remember(saved) { mutableStateOf(saved.phone) }
    var justSaved by remember { mutableStateOf(false) }

    DarkCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.ContactPhone, null, tint = IceBlue, modifier = Modifier.size(18.dp))
                Text("Emergency Contact", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = { editing = !editing; justSaved = false }) {
                Text(if (editing) "Done" else "Edit", color = IceBlue, fontSize = 12.sp)
            }
        }

        if (editing) {
            DarkInputField(name, { name = it; justSaved = false }, "Name (e.g. Mom / Friend)")
            DarkInputField(email, { email = it; justSaved = false }, "Email (optional, included in SOS)")
            DarkInputField(phone, { phone = it; justSaved = false }, "Phone (e.g. +9198...)")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (justSaved) PillBadge("Saved Locally", SuccessGreen, OnSuccessGreen) else Spacer(Modifier.width(1.dp))
                Button(
                    onClick = {
                        vm.saveEmergencyContact(context, EmergencyContact(name, email, phone))
                        justSaved = true
                        editing = false
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
                ) { Text("Save Contact", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            }
        } else if (saved.hasAny) {
            Text(
                "${saved.name.ifBlank { "Family / Friend" }} · ${saved.phone.ifBlank { "No phone" }}",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            if (saved.email.isNotBlank()) {
                Text("Email: ${saved.email}", color = OnSurfaceVariant, fontSize = 12.sp)
            }
            if (saved.hasPhone) {
                val gpsLink = vm.lastLocation?.let { "https://maps.google.com/?q=${it.first},${it.second}" }
                val familyMsg = buildString {
                    if (vm.fuelEmptyMode) {
                        append("Hi ${saved.name.ifBlank { "there" }}, my car is out of fuel (${vm.voltage} V, ${vm.temp.roundToInt()}°C) and needs emergency fuel.")
                    } else {
                        append("Hi ${saved.name.ifBlank { "there" }}, my car has a cold-start issue (${vm.voltage} V, ${vm.temp.roundToInt()}°C).")
                    }
                    if (gpsLink != null) append(" My location: $gpsLink")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { dialPhone(context, saved.phone) },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, OutlineVariant),
                    ) { Text("Call Family", color = Color.White, fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { shareSms(context, familyMsg, saved.phone) },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, IceBlue.copy(alpha = 0.6f)),
                    ) { Text("SMS Family", color = IceBlue, fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { shareWhatsApp(context, familyMsg) },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.6f)),
                    ) { Text("WhatsApp", color = SuccessGreen, fontSize = 12.sp) }
                }
            }
        } else {
            Text("No emergency contact saved yet. Tap Edit to add one.", color = OnSurfaceVariant, fontSize = 13.sp)
        }
    }
}

@Composable
private fun DarkInputField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = IceBlue,
            unfocusedBorderColor = OutlineVariant,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedLabelColor = IceBlue,
            unfocusedLabelColor = OnSurfaceVariant,
        ),
    )
}

@Composable
private fun NearestGaragesSection(vm: MainViewModel) {
    val context = LocalContext.current
    val locPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) fetchLocationOnly(context, vm)
    }

    DarkCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (vm.fuelEmptyMode) Icons.Outlined.LocalGasStation else Icons.Outlined.CarRepair,
                    null,
                    tint = if (vm.fuelEmptyMode) Crimson else Amber,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    if (vm.fuelEmptyMode) "Fuel-Support Garages (<= 10 km)" else "Nearest Garages (<= 10 km)",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            TextButton(onClick = {
                val granted = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) fetchLocationOnly(context, vm)
                else locPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }) { Text(if (vm.lastLocation == null) "Detect GPS" else "Refresh", color = IceBlue, fontSize = 12.sp) }
        }

        val loc = vm.lastLocation
        if (loc == null) {
            Text(
                "Tap Detect GPS (or SEND SOS) to find the closest 3 garages within 10 km using Haversine distance.",
                color = OnSurfaceVariant,
                fontSize = 13.sp,
            )
        } else {
            val nearby = remember(loc, vm.allAvailableGarages, vm.fuelEmptyMode) {
                GarageRepository.nearestGarages(loc.first, loc.second, vm.allAvailableGarages, requireFuel = vm.fuelEmptyMode)
            }
            val gpsLink = "https://maps.google.com/?q=${loc.first},${loc.second}"
            if (nearby.isEmpty()) {
                Text(
                    if (vm.fuelEmptyMode) "No fuel-support garages found within 10 km of your current GPS coordinates."
                    else "No garages found within 10 km of your current GPS coordinates.",
                    color = OnSurfaceVariant,
                    fontSize = 13.sp,
                )
            } else {
                nearby.forEach { item ->
                    val g = item.garage
                    val msg = if (vm.fuelEmptyMode) {
                        "CoolStart FUEL EMERGENCY: My car is out of fuel (%.1f V, ${vm.temp.roundToInt()}°C). Need emergency fuel delivery. Location: $gpsLink".format(vm.voltage)
                    } else {
                        "CoolStart SOS: My car won't start (%.1f V, ${vm.temp.roundToInt()}°C). Location: $gpsLink".format(vm.voltage)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceContainerHigh,
                        border = BorderStroke(1.dp, OutlineVariant),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(g.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(g.area, color = OnSurfaceVariant, fontSize = 12.sp)
                                }
                                PillBadge("%.1f km".format(item.distanceKm), IceBlue.copy(alpha = 0.2f), IceBlue)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (g.supportsJumpStart) AttachmentChip("Jump-Start")
                                if (g.supportsFuel) AttachmentChip("Fuel")
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val hasPhone = g.phone.isNotBlank()
                                OutlinedButton(
                                    onClick = { dialPhone(context, g.phone) },
                                    enabled = hasPhone,
                                    modifier = Modifier.weight(1f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, OutlineVariant),
                                ) { Text(if (hasPhone) "Call" else "No Phone", color = if (hasPhone) Color.White else OnSurfaceVariant, fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = { shareSms(context, msg, g.phone) },
                                    enabled = hasPhone,
                                    modifier = Modifier.weight(1f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, if (hasPhone) IceBlue.copy(alpha = 0.6f) else OutlineVariant),
                                ) { Text("SMS", color = if (hasPhone) IceBlue else OnSurfaceVariant, fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = { shareWhatsApp(context, msg) },
                                    modifier = Modifier.weight(1f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.6f)),
                                ) { Text("WhatsApp", color = SuccessGreen, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentChip(label: String) {
    Surface(shape = CircleShape, color = SurfaceContainerHigh, border = BorderStroke(1.dp, OutlineVariant)) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Outlined.CheckCircle, null, tint = IceBlue, modifier = Modifier.size(14.dp))
            Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun MapPlaceholderScreen(vm: MainViewModel) = Page(vm) {
    DarkCard {
        Text("Mechanic Finder", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Uses Haversine distance to match only the nearest 3 garages within 10 km of your GPS location.",
            color = OnSurfaceVariant,
            fontSize = 14.sp,
        )
        Button(
            onClick = { vm.tab = 2 },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
        ) { Text("Open SOS Auto-Dispatch", fontWeight = FontWeight.SemiBold) }
    }
    ParkingSpotCard(vm)
    NearestGaragesSection(vm)
}

@Composable
private fun ParkingSpotCard(vm: MainViewModel) {
    val context = LocalContext.current
    var note by remember { mutableStateOf(vm.parkingSpot?.note ?: "") }
    var lockingGps by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    fun lockAndSave() {
        lockingGps = true
        statusMsg = null
        fetchHighAccuracyParkingFix(context) { loc ->
            lockingGps = false
            if (loc != null) {
                vm.updateLocation(loc.latitude, loc.longitude)
                vm.saveParkingSpot(context, loc.latitude, loc.longitude, loc.accuracy, note)
            } else {
                statusMsg = "GPS signal unavailable — step closer to open sky and tap to retry."
            }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            lockAndSave()
        } else {
            statusMsg = "Precise location permission is required for accurate parking pin."
        }
    }

    fun requestAndPin() {
        val fineGranted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (fineGranted) {
            lockAndSave()
        } else {
            permLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    DarkCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.LocalParking, null, tint = IceBlue, modifier = Modifier.size(18.dp))
                Text("Parking Location Pin", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            val spot = vm.parkingSpot
            if (spot != null) {
                val acc = spot.accuracyMeters.roundToInt()
                val weak = spot.accuracyMeters > 25f
                PillBadge(
                    "Saved · ±$acc m",
                    if (weak) Amber.copy(alpha = 0.2f) else SuccessGreen,
                    if (weak) Amber else OnSuccessGreen,
                )
            }
        }

        if (lockingGps) {
            Text("Locking accurate GPS...", color = IceBlue, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape), color = IceBlue, trackColor = SurfaceContainerHigh)
        }

        val spot = vm.parkingSpot
        if (spot == null) {
            DarkInputField(note, { note = it }, "Optional note (e.g. Basement B2 / Pillar 4)")
            Button(
                onClick = ::requestAndPin,
                enabled = !lockingGps,
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
            ) { Text(if (lockingGps) "Locking GPS..." else "Save Parking Spot", fontWeight = FontWeight.SemiBold) }
            statusMsg?.let { Text(it, color = Amber, fontSize = 12.sp) }
        } else {
            Text(
                if (spot.note.isNotBlank()) "${spot.note} · ${spot.timestamp}" else "Saved at ${spot.timestamp}",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                "%.5f, %.5f".format(spot.lat, spot.lon),
                color = OnSurfaceVariant,
                fontSize = 12.sp,
                style = TabularMono,
            )
            if (spot.accuracyMeters > 25f) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Amber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Amber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { requestAndPin() },
                ) {
                    Text(
                        "Weak GPS (±${spot.accuracyMeters.roundToInt()}m) — step closer to open sky or tap to retry",
                        color = Amber,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val uri = Uri.parse(
                            "https://www.google.com/maps/dir/?api=1&destination=${spot.lat},${spot.lon}&travelmode=walking",
                        )
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                    },
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
                ) { Text("Navigate to Car", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                OutlinedButton(
                    onClick = { vm.clearParkingSpot(context) },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Crimson.copy(alpha = 0.6f)),
                ) { Text("Clear Pin", color = Crimson, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
fun LogsPlaceholderScreen(vm: MainViewModel) = Page(vm) {
    var selectedCategory by remember { mutableStateOf<PidCategory?>(null) }

    LaunchedEffect(vm.simulatedMode) {
        if (vm.simulatedMode) {
            var tick = 0
            while (true) {
                vm.simulateTelemetryTick(tick++)
                kotlinx.coroutines.delay(1_000)
            }
        }
    }

    DarkCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Live Gauges & Graphs", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text("${ObdPidRegistry.all.size} Mode 01 PIDs registered", color = OnSurfaceVariant, fontSize = 12.sp)
            }
            if (vm.simulatedMode) PillBadge("SIMULATED", Amber, OnAmber)
            else PillBadge("LIVE OBD2", SuccessGreen, OnSuccessGreen)
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterPill("All", selectedCategory == null) { selectedCategory = null }
            PidCategory.entries.forEach { cat ->
                FilterPill(cat.label, selectedCategory == cat) { selectedCategory = cat }
            }
        }
    }

    val pids = remember(selectedCategory) {
        if (selectedCategory == null) ObdPidRegistry.dashboardPids
        else ObdPidRegistry.all.filter { it.category == selectedCategory }
    }

    pids.forEach { pid ->
        val value = vm.livePidValues[pid.pidHex]
        val history = vm.pidHistory[pid.pidHex].orEmpty()
        val lineColor = when (pid.category) {
            PidCategory.ENGINE -> IceBlue
            PidCategory.FUEL -> Amber
            PidCategory.TEMP -> Crimson
            PidCategory.ELECTRICAL -> SuccessGreen
        }
        DarkCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(pid.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("PID ${pid.pidHex} · ${pid.category.label}", color = OnSurfaceVariant, fontSize = 11.sp, style = TabularMono)
                }
                val formatted = if (value == null) "N/A" else if (value >= 100f) "${value.roundToInt()} ${pid.unit}" else "%.1f ${pid.unit}".format(value)
                Text(formatted, color = if (value == null) OnSurfaceVariant else lineColor, fontSize = 16.sp, fontWeight = FontWeight.Bold, style = TabularMono)
            }
            SparklineChart(
                values = history,
                minVal = pid.min,
                maxVal = pid.max,
                lineColor = lineColor,
            )
        }
    }

    val context = LocalContext.current
    DarkCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Morning Logs (${vm.morningLogs.size})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            OutlinedButton(
                onClick = { exportMorningLogsCsv(context, vm) },
                shape = CircleShape,
                border = BorderStroke(1.dp, IceBlue.copy(alpha = 0.7f)),
            ) {
                Icon(Icons.Outlined.Download, null, tint = IceBlue, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("Export CSV", color = IceBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        ReadoutRow("Voltage", "%.1f V".format(vm.voltage), Amber)
        ReadoutRow("Coolant", "${vm.temp.roundToInt()}°C", IceBlue)
        ReadoutRow("Faults", vm.codes.joinToString(",").ifEmpty { "NONE" }, Crimson)
        vm.analysis?.let { ReadoutRow("Last Risk", "${it.score}/100 (${it.source})", SuccessGreen) }
        vm.sos?.let { ReadoutRow("Last SOS", it.sosId, IceBlue) }
    }

    ServiceRemindersCard(vm)
}

@Composable
private fun ServiceRemindersCard(vm: MainViewModel) {
    val context = LocalContext.current
    var editingItem by remember { mutableStateOf<ServiceReminder?>(null) }

    DarkCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.BuildCircle, null, tint = Amber, modifier = Modifier.size(18.dp))
            Text("Service Reminders", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        vm.serviceReminders.forEach { item ->
            val st = item.status()
            val (bg, fg) = when (st) {
                "Overdue" -> Crimson.copy(alpha = 0.2f) to Crimson
                "Due Soon" -> Amber.copy(alpha = 0.2f) to Amber
                else -> SuccessGreen.copy(alpha = 0.2f) to SuccessGreen
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SurfaceContainerHigh,
                border = BorderStroke(1.dp, OutlineVariant),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { editingItem = item },
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Last: ${item.lastDate} · ${(item.currentKm - item.lastKm).coerceAtLeast(0)} / ${item.intervalKm} km",
                            color = OnSurfaceVariant,
                            fontSize = 11.sp,
                            style = TabularMono,
                        )
                    }
                    PillBadge(st, bg, fg)
                }
            }
        }
    }

    editingItem?.let { target ->
        var lastDate by remember(target) { mutableStateOf(target.lastDate) }
        var lastKmText by remember(target) { mutableStateOf(target.lastKm.toString()) }
        var currentKmText by remember(target) { mutableStateOf(target.currentKm.toString()) }
        AlertDialog(
            onDismissRequest = { editingItem = null },
            containerColor = SurfaceContainer,
            titleContentColor = Color.White,
            textContentColor = OnSurfaceVariant,
            title = { Text("Update ${target.name}", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DarkInputField(lastDate, { lastDate = it }, "Last Service Date (YYYY-MM-DD)")
                    DarkInputField(lastKmText, { lastKmText = it }, "Last Service Odometer (km)")
                    DarkInputField(currentKmText, { currentKmText = it }, "Current Odometer (km)")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val lKm = lastKmText.toIntOrNull() ?: target.lastKm
                        val cKm = currentKmText.toIntOrNull() ?: target.currentKm
                        vm.updateServiceReminder(context, target.id, lastDate, lKm, cKm)
                        editingItem = null
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
                ) { Text("Save", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) { Text("Cancel", color = OnSurfaceVariant) }
            },
        )
    }
}

private fun exportMorningLogsCsv(context: Context, vm: MainViewModel) {
    val rows = vm.morningLogs.ifEmpty {
        listOf(
            MorningLogEntry(
                timestamp = "current",
                voltage = Math.round(vm.voltage * 10) / 10.0,
                coolantTemp = vm.temp.roundToInt(),
                riskScore = vm.analysis?.score ?: 0,
                faultCodes = vm.codes.sorted().joinToString(";"),
            ),
        )
    }
    val csv = buildString {
        appendLine("timestamp,voltage,coolant_temp_c,risk_score,active_dtcs")
        rows.forEach { r ->
            appendLine("\"${r.timestamp}\",${r.voltage},${r.coolantTemp},${r.riskScore},\"${r.faultCodes}\"")
        }
    }
    val outFile = File(context.cacheDir, "coolstart_morning_logs.csv")
    outFile.writeText(csv)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    val share = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_SUBJECT, "CoolStart Morning Logs CSV")
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(share, "Export Morning Logs CSV"))
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = if (selected) IceBlue else SurfaceContainerHigh,
        border = BorderStroke(1.dp, if (selected) IceBlue else OutlineVariant),
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick),
    ) {
        Text(
            label,
            color = if (selected) OnIceBlue else OnSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SparklineChart(values: List<Float>, minVal: Float, maxVal: Float, lineColor: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceContainerHigh)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        if (values.size < 2) {
            Text(
                if (values.isEmpty()) "Waiting for samples..." else "Collecting samples...",
                color = OnSurfaceVariant,
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.CenterStart),
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val lo = minOf(minVal, values.min())
                val hi = maxOf(maxVal, values.max())
                val span = (hi - lo).takeIf { it > 0.001f } ?: 1f
                val stepX = size.width / (values.size - 1).coerceAtLeast(1)
                val path = Path()
                values.forEachIndexed { i, v ->
                    val x = i * stepX
                    val norm = ((v - lo) / span).coerceIn(0f, 1f)
                    val y = size.height - (norm * size.height)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                val lastNorm = ((values.last() - lo) / span).coerceIn(0f, 1f)
                drawCircle(
                    color = lineColor,
                    radius = 4.dp.toPx(),
                    center = Offset(size.width, size.height - (lastNorm * size.height)),
                )
            }
        }
    }
}

@Composable
fun AdminLoginDialog(vm: MainViewModel) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { vm.showAdminLogin = false },
        containerColor = SurfaceContainer,
        titleContentColor = Color.White,
        textContentColor = OnSurfaceVariant,
        title = { Text("Admin Login", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Enter the Admin PIN to manage garages and view local SOS logs.", fontSize = 13.sp)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it; wrong = false },
                    label = { Text("Admin PIN", fontSize = 12.sp) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IceBlue,
                        unfocusedBorderColor = OutlineVariant,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = IceBlue,
                        unfocusedLabelColor = OnSurfaceVariant,
                    ),
                )
                if (wrong) Text("Invalid PIN. Try again.", color = Crimson, fontSize = 12.sp)
            }
        },
        confirmButton = {
            Button(
                onClick = { if (!vm.tryAdminLogin(pin)) wrong = true },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
            ) { Text("Unlock", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = { vm.showAdminLogin = false }) { Text("Cancel", color = OnSurfaceVariant) }
        },
    )
}

@SuppressLint("MissingPermission")
@Composable
fun ObdDevicePickerDialog(vm: MainViewModel) {
    AlertDialog(
        onDismissRequest = { vm.switchToSimulator() },
        containerColor = SurfaceContainer,
        titleContentColor = Color.White,
        textContentColor = OnSurfaceVariant,
        title = { Text("Select OBD2 Adapter", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose a paired Bluetooth SPP adapter:", fontSize = 13.sp)
                vm.obdPairedDevices.forEach { device ->
                    val label = device.name?.takeIf { it.isNotBlank() } ?: "Bluetooth Device"
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceContainerHigh,
                        border = BorderStroke(1.dp, OutlineVariant),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                            vm.connectObdDevice(device)
                        },
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(device.address, color = OnSurfaceVariant, fontSize = 11.sp, style = TabularMono)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { vm.switchToSimulator("Using Cold Simulator.") }) {
                Text("Use Cold Simulator", color = Amber)
            }
        },
    )
}

@Composable
fun ClearDtcConfirmDialog(vm: MainViewModel) {
    AlertDialog(
        onDismissRequest = { vm.showClearDtcDialog = false },
        containerColor = SurfaceContainer,
        titleContentColor = Color.White,
        textContentColor = OnSurfaceVariant,
        title = { Text("Clear Fault Codes?", fontWeight = FontWeight.SemiBold) },
        text = {
            Text(
                "Only clear fault codes after fixing the underlying issue. Clearing codes via Mode 04 resets ECU readiness monitors and turns off the Check Engine Light.",
                fontSize = 13.sp,
            )
        },
        confirmButton = {
            Button(
                onClick = vm::clearFaultCodes,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Crimson, contentColor = Color.White),
            ) { Text("Clear Codes", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = { vm.showClearDtcDialog = false }) { Text("Cancel", color = OnSurfaceVariant) }
        },
    )
}

@Composable
fun WifiConnectDialog(vm: MainViewModel) {
    var host by remember(vm.wifiHost) { mutableStateOf(vm.wifiHost) }
    var port by remember(vm.wifiPort) { mutableStateOf(vm.wifiPort) }

    AlertDialog(
        onDismissRequest = { vm.showWifiDialog = false },
        containerColor = SurfaceContainer,
        titleContentColor = Color.White,
        textContentColor = OnSurfaceVariant,
        title = { Text("Connect via Wi-Fi OBD2", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter your Wi-Fi ELM327 dongle IP and TCP port (default 192.168.0.10:35000).", fontSize = 12.sp)
                DarkInputField(host, { host = it }, "IP Address")
                DarkInputField(port, { port = it }, "Port")
            }
        },
        confirmButton = {
            Button(
                onClick = { vm.connectWifi(host, port) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
            ) { Text("Connect", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = { vm.showWifiDialog = false }) { Text("Cancel", color = OnSurfaceVariant) }
        },
    )
}

@Composable
fun ImportProReportDialog(vm: MainViewModel) {
    var rawText by remember { mutableStateOf("") }
    var voltText by remember { mutableStateOf("%.1f".format(vm.voltage)) }
    var tempText by remember { mutableStateOf("${vm.temp.roundToInt()}") }
    val preview = remember(rawText) {
        Regex("""\b[PCBU][0-9A-Fa-f]{4}\b""").findAll(rawText).map { it.value.uppercase() }.distinct().toList()
    }

    AlertDialog(
        onDismissRequest = { vm.showImportReportDialog = false },
        containerColor = SurfaceContainer,
        titleContentColor = Color.White,
        textContentColor = OnSurfaceVariant,
        title = { Text("Import Pro Report / DTCs", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Paste workshop scan text/CSV or enter codes like P0300, P0171, U0100.", fontSize = 12.sp)
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Scan Report / DTCs", fontSize = 12.sp) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IceBlue,
                        unfocusedBorderColor = OutlineVariant,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = IceBlue,
                        unfocusedLabelColor = OnSurfaceVariant,
                    ),
                )
                Text(
                    if (preview.isEmpty()) "Detected DTCs: None yet"
                    else "Detected (${preview.size}): ${preview.joinToString(", ")}",
                    color = if (preview.isEmpty()) OnSurfaceVariant else SuccessGreen,
                    fontSize = 12.sp,
                    style = TabularMono,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { DarkInputField(voltText, { voltText = it }, "Voltage (V)") }
                    Box(Modifier.weight(1f)) { DarkInputField(tempText, { tempText = it }, "Coolant (°C)") }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    vm.importProReport(rawText, voltText.toFloatOrNull(), tempText.toFloatOrNull())
                },
                enabled = preview.isNotEmpty(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
            ) { Text("Analyze Codes", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = { vm.showImportReportDialog = false }) { Text("Cancel", color = OnSurfaceVariant) }
        },
    )
}

private fun shareDiagnosticReport(context: Context, vm: MainViewModel, analysis: Analysis?) {
    val gps = vm.lastLocation?.let { "https://maps.google.com/?q=${it.first},${it.second}" } ?: "Not detected"
    val dtcs = vm.codes.sorted().joinToString(", ").ifEmpty { "None" }
    val riskLine = analysis?.let { "${it.score}/100 (${it.level} · ${it.cause})" } ?: "Not analyzed"
    val report = buildString {
        appendLine("CoolStart Diagnostic Summary")
        appendLine("Risk Score: $riskLine")
        appendLine("Battery Voltage: %.1f V".format(vm.voltage))
        appendLine("Coolant Temp: ${vm.temp.roundToInt()}°C")
        appendLine("VIN: ${vm.vin ?: "Unavailable (ECU/Simulator)"}")
        appendLine("Active DTCs: $dtcs")
        appendLine("Adapter: ${vm.adapterBadge}")
        append("GPS Location: $gps")
    }
    val intent = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "CoolStart Vehicle Diagnostic Report")
        .putExtra(Intent.EXTRA_TEXT, report)
    context.startActivity(Intent.createChooser(intent, "Share Diagnostic Report"))
}

@Composable
fun AdminScreen(vm: MainViewModel) = Page(vm) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var latText by remember { mutableStateOf("18.5204") }
    var lonText by remember { mutableStateOf("73.8567") }
    var jumpStart by remember { mutableStateOf(true) }
    var fuel by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    DarkCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.AdminPanelSettings, null, tint = IceBlue, modifier = Modifier.size(20.dp))
                Text("Admin Dashboard", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = vm::logoutAdmin,
                shape = CircleShape,
                border = BorderStroke(1.dp, Crimson.copy(alpha = 0.6f)),
            ) { Text("Logout", color = Crimson, fontSize = 12.sp) }
        }
    }

    DarkCard {
        Text("SOS Summary (Local)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        val total = vm.sosHistory.size
        val confirmedCount = vm.sosHistory.count { it.status == "Confirmed" }
        val waitingCount = total - confirmedCount
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillBadge("Total: $total", SurfaceContainerHigh, Color.White)
            PillBadge("Waiting: $waitingCount", Amber.copy(alpha = 0.2f), Amber)
            PillBadge("Confirmed: $confirmedCount", SuccessGreen.copy(alpha = 0.2f), SuccessGreen)
        }
        if (vm.sosHistory.isEmpty()) {
            Text("No local SOS events recorded on this device yet.", color = OnSurfaceVariant, fontSize = 13.sp)
        } else {
            vm.sosHistory.take(5).forEach { e ->
                val isConf = e.status == "Confirmed"
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceContainerHigh,
                    border = BorderStroke(1.dp, OutlineVariant),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${e.timestamp} · Risk ${e.riskScore}/100", color = Color.White, fontSize = 13.sp, style = TabularSans)
                            Text("ID: ${e.sosId.take(10)}...", color = OnSurfaceVariant, fontSize = 11.sp, style = TabularMono)
                        }
                        PillBadge(
                            if (isConf && e.eta.isNotBlank()) "Confirmed · ${e.eta}" else e.status,
                            if (isConf) SuccessGreen else Amber,
                            if (isConf) OnSuccessGreen else OnAmber,
                        )
                    }
                }
            }
        }
    }

    DarkCard {
        Text("Add Garage", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        DarkInputField(name, { name = it; formError = null }, "Garage Name")
        DarkInputField(area, { area = it; formError = null }, "Area (e.g. Aundh)")
        DarkInputField(phone, { phone = it; formError = null }, "Phone (e.g. +9198...)")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { DarkInputField(latText, { latText = it; formError = null }, "Lat") }
            Box(Modifier.weight(1f)) { DarkInputField(lonText, { lonText = it; formError = null }, "Lon") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = jumpStart,
                onClick = { jumpStart = !jumpStart },
                label = { Text("Jump-Start") },
            )
            FilterChip(
                selected = fuel,
                onClick = { fuel = !fuel },
                label = { Text("Fuel") },
            )
        }
        formError?.let { Text(it, color = Crimson, fontSize = 12.sp) }
        Button(
            onClick = {
                val lat = latText.trim().toDoubleOrNull()
                val lon = lonText.trim().toDoubleOrNull()
                if (name.isBlank() || phone.isBlank() || lat == null || lon == null) {
                    formError = "Enter valid Name, Phone, Lat, and Lon."
                } else {
                    vm.addGarage(
                        context,
                        Garage(name.trim(), area.trim().ifBlank { "Pune" }, phone.trim(), lat, lon, jumpStart, fuel, active = true),
                    )
                    name = ""; area = ""; phone = ""; formError = null
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = OnIceBlue),
        ) { Text("Add Garage", fontWeight = FontWeight.SemiBold) }
    }

    DarkCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Manage Garages (${vm.garages.size})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            PillBadge("Loaded ${vm.districtGarages.size} Pune district garages", IceBlue.copy(alpha = 0.2f), IceBlue)
        }
        vm.garages.forEachIndexed { idx, g ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SurfaceContainerHigh,
                border = BorderStroke(1.dp, OutlineVariant),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(g.name, color = if (g.active) Color.White else OnSurfaceVariant, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("${g.area} · ${g.phone}", color = OnSurfaceVariant, fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = if (g.active) SuccessGreen.copy(alpha = 0.2f) else SurfaceContainer,
                            modifier = Modifier.clip(CircleShape).clickable { vm.toggleGarageActive(context, idx) },
                        ) {
                            Text(
                                if (g.active) "Active" else "Off",
                                color = if (g.active) SuccessGreen else OnSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                        IconButton(onClick = { vm.deleteGarage(context, idx) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = Crimson, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun dialPhone(context: Context, phone: String) {
    val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${phone.trim()}"))
    context.startActivity(dial)
}

private fun shareWhatsApp(context: Context, message: String) {
    val wa = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message).setPackage("com.whatsapp")
    if (wa.resolveActivity(context.packageManager) != null) {
        context.startActivity(wa)
    } else {
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message), "Share via"))
    }
}

private fun shareSms(context: Context, message: String, phone: String = "") {
    val target = if (phone.isNotBlank()) "smsto:${phone.trim()}" else "smsto:"
    val sms = Intent(Intent.ACTION_SENDTO, Uri.parse(target)).putExtra("sms_body", message)
    if (sms.resolveActivity(context.packageManager) != null) {
        context.startActivity(sms)
    } else {
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message), "Send SMS"))
    }
}

@SuppressLint("MissingPermission")
private fun fetchHighAccuracyParkingFix(context: Context, onDone: (Location?) -> Unit) {
    val fused = LocationServices.getFusedLocationProviderClient(context)
    val cts = CancellationTokenSource()
    val handler = Handler(Looper.getMainLooper())
    var best: Location? = null
    var finished = false
    lateinit var callback: LocationCallback

    fun finish(result: Location?) {
        if (finished) return
        finished = true
        handler.removeCallbacksAndMessages(null)
        cts.cancel()
        runCatching { fused.removeLocationUpdates(callback) }
        onDone(result)
    }

    fun consider(loc: Location?) {
        if (loc == null) return
        val cur = best
        if (cur == null || loc.accuracy < cur.accuracy) {
            best = loc
        }
        if (loc.accuracy <= 15f) {
            finish(best)
        }
    }

    callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach(::consider)
        }
    }

    val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 800L)
        .setMinUpdateIntervalMillis(400L)
        .setDurationMillis(5_000L)
        .build()

    runCatching {
        fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
        fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
            .addOnSuccessListener { consider(it) }
    }.onFailure {
        finish(null)
        return
    }

    handler.postDelayed({ finish(best) }, 5_000L)
}

@SuppressLint("MissingPermission")
private fun readCurrentLocation(context: Context, onResult: (Location?) -> Unit) {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    fun lastKnown() = manager.getProviders(true)
        .mapNotNull { manager.getLastKnownLocation(it) }
        .maxByOrNull { it.time }

    if (Build.VERSION.SDK_INT >= 30 && manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
        manager.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, context.mainExecutor) {
            onResult(it ?: lastKnown())
        }
    } else {
        onResult(lastKnown())
    }
}

private fun sendWithLocation(context: Context, vm: MainViewModel) =
    readCurrentLocation(context) { vm.sendSos(it?.latitude, it?.longitude) }

private fun fetchLocationOnly(context: Context, vm: MainViewModel) =
    readCurrentLocation(context) { vm.updateLocation(it?.latitude, it?.longitude) }
