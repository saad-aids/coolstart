package com.zerocrank.coldstart

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val OledBlack = Color(0xFF000000)
val SurfaceContainerLow = Color(0xFF121214)
val SurfaceContainer = Color(0xFF1C1C1E)
val SurfaceContainerHigh = Color(0xFF2C2C2E)
val OutlineVariant = Color(0xFF2C2C2E)
val OnSurfaceVariant = Color(0xFF8E8E93)

val IceBlue = Color(0xFF38BDF8)
val OnIceBlue = Color(0xFF001429)
val Amber = Color(0xFFF59E0B)
val OnAmber = Color(0xFF1F1200)
val Crimson = Color(0xFFEF4444)
val OnCrimson = Color(0xFF290000)
val SuccessGreen = Color(0xFF30D158)
val OnSuccessGreen = Color(0xFF002109)

private val Colors = darkColorScheme(
    primary = IceBlue,
    onPrimary = OnIceBlue,
    secondary = Amber,
    onSecondary = OnAmber,
    background = OledBlack,
    onBackground = Color.White,
    surface = OledBlack,
    onSurface = Color.White,
    surfaceVariant = SurfaceContainer,
    onSurfaceVariant = OnSurfaceVariant,
    outline = OnSurfaceVariant,
    outlineVariant = OutlineVariant,
    error = Crimson,
    onError = OnCrimson,
)

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm.ensureLocalStores(applicationContext)
        handleSosIntent(intent)
        setContent {
            MaterialTheme(colorScheme = Colors) {
                var showSplash by remember { mutableStateOf(intent?.getBooleanExtra(ColdStartSosWidget.EXTRA_OPEN_SOS, false) != true) }
                Crossfade(
                    targetState = showSplash,
                    animationSpec = tween(420, easing = FastOutSlowInEasing),
                    label = "splashCrossfade",
                ) { isSplash ->
                    if (isSplash) {
                        CoolStartSplashScreen { showSplash = false }
                    } else {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(OledBlack)
                                .windowInsetsPadding(WindowInsets.systemBars),
                        ) {
                            AnimatedContent(
                                targetState = vm.tab,
                                transitionSpec = {
                                    fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                                        fadeOut(tween(160, easing = FastOutSlowInEasing))
                                },
                                modifier = Modifier.fillMaxSize().padding(bottom = 86.dp),
                                label = "tabTransition",
                            ) { currentTab ->
                                when (currentTab) {
                                    0 -> SimulatorScreen(vm)
                                    1 -> MechanicScreen(vm)
                                    2 -> SosScreen(vm)
                                    3 -> MapPlaceholderScreen(vm)
                                    5 -> if (vm.adminUnlocked) AdminScreen(vm) else SimulatorScreen(vm)
                                    else -> LogsPlaceholderScreen(vm)
                                }
                            }
                            FloatingDock(
                                selectedTab = vm.tab,
                                onSelect = { vm.tab = it },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                            if (vm.showAdminLogin) {
                                AdminLoginDialog(vm)
                            }
                            if (vm.showObdPicker) {
                                ObdDevicePickerDialog(vm)
                            }
                            if (vm.showClearDtcDialog) {
                                ClearDtcConfirmDialog(vm)
                            }
                            if (vm.showWifiDialog) {
                                WifiConnectDialog(vm)
                            }
                            if (vm.showImportReportDialog) {
                                ImportProReportDialog(vm)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSosIntent(intent)
    }

    private fun handleSosIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(ColdStartSosWidget.EXTRA_OPEN_SOS, false) == true) {
            vm.tab = 2
        }
    }
}

@Composable
private fun FloatingDock(selectedTab: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = SurfaceContainer.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, OutlineVariant),
        shadowElevation = 12.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DockItem(Icons.Outlined.Map, "Map", selectedTab == 3) { onSelect(3) }
            DockItem(Icons.Outlined.Build, "OBD2", selectedTab == 1) { onSelect(1) }
            Box(
                modifier = Modifier
                    .offset(y = (-6).dp)
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(Crimson)
                    .clickable { onSelect(2) },
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Transparent,
                    border = BorderStroke(2.dp, Color.White),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("SOS", color = OnCrimson, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            DockItem(Icons.Outlined.Timeline, "Gauges", selectedTab == 4) { onSelect(4) }
            DockItem(Icons.Outlined.DirectionsCar, "Scan", selectedTab == 0) { onSelect(0) }
        }
    }
}

@Composable
private fun DockItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) IceBlue else OnSurfaceVariant
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}
