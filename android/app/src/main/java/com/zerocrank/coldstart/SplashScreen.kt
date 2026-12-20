package com.zerocrank.coldstart

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun CoolStartSplashScreen(onFinished: () -> Unit) {
    val logoScale = remember { Animatable(0.76f) }
    val logoAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(18f) }

    val infinite = rememberInfiniteTransition(label = "splash")
    val ringRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing)),
        label = "ringRotation",
    )
    val auraScale by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "auraScale",
    )
    val shimmerX by infinite.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing)),
        label = "shimmerX",
    )

    LaunchedEffect(Unit) {
        logoAlpha.animateTo(1f, tween(360))
        logoScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
        titleAlpha.animateTo(1f, tween(380))
        titleOffsetY.animateTo(0f, tween(380, easing = FastOutSlowInEasing))
        delay(850)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        // Dual-tone ambient OLED glow
        Canvas(Modifier.fillMaxSize().scale(auraScale)) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(IceBlue.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.42f, size.height * 0.45f),
                    radius = size.minDimension * 0.48f,
                ),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Amber.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.58f, size.height * 0.53f),
                    radius = size.minDimension * 0.42f,
                ),
            )
        }

        // Top OBD2 status pill
        Surface(
            modifier = Modifier.align(Alignment.TopCenter),
            shape = CircleShape,
            color = SurfaceContainerLow,
            border = BorderStroke(1.dp, OutlineVariant),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(IceBlue))
                Text(
                    "OBD2 · READY",
                    color = OnSurfaceVariant,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Center Squircle Logo + Rotating Gradient Ring + Wordmark
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(Modifier.size(168.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    rotate(ringRotation) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(IceBlue, IceBlue.copy(alpha = 0.12f), Amber, IceBlue),
                            ),
                            startAngle = 0f,
                            sweepAngle = 260f,
                            useCenter = false,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .size(120.dp)
                        .scale(logoScale.value)
                        .alpha(logoAlpha.value),
                    shape = RoundedCornerShape(28.dp),
                    color = SurfaceContainer,
                    border = BorderStroke(1.dp, OutlineVariant),
                    shadowElevation = 16.dp,
                ) {
                    CoolStartVectorLogo(Modifier.fillMaxSize().padding(22.dp))
                }
            }

            Column(
                modifier = Modifier
                    .offset(y = titleOffsetY.value.dp)
                    .alpha(titleAlpha.value),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "CoolStart",
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp,
                )
                Text(
                    "AI Vehicle Health & Roadside SOS",
                    color = OnSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }

        // Bottom shimmer bar
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .width(140.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(SurfaceContainerHigh),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val barW = size.width * 0.45f
                    val startX = shimmerX * size.width - barW * 0.5f
                    drawLine(
                        brush = Brush.horizontalGradient(listOf(Color.Transparent, IceBlue, Amber, Color.Transparent)),
                        start = Offset(startX, size.height / 2f),
                        end = Offset(startX + barW, size.height / 2f),
                        strokeWidth = size.height,
                        cap = StrokeCap.Round,
                    )
                }
            }
            Text("Powered by Amazon Bedrock · ap-south-1", color = OnSurfaceVariant, fontSize = 11.sp)
        }
    }
}

@Composable
fun CoolStartVectorLogo(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.44f
        val stroke = Stroke(width = size.minDimension * 0.08f, cap = StrokeCap.Round)

        // Snowflake / cold-start spokes in Ice Blue
        drawLine(IceBlue, Offset(cx, cy - r), Offset(cx, cy + r), stroke.width, StrokeCap.Round)
        val dx = r * 0.866f
        val dy = r * 0.5f
        drawLine(IceBlue, Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), stroke.width, StrokeCap.Round)
        drawLine(IceBlue, Offset(cx + dx, cy - dy), Offset(cx - dx, cy + dy), stroke.width, StrokeCap.Round)

        // Crank / ignition lightning bolt in Warm Amber
        val bolt = Path().apply {
            moveTo(cx + r * 0.14f, cy - r * 0.65f)
            lineTo(cx - r * 0.34f, cy + r * 0.06f)
            lineTo(cx + r * 0.04f, cy + r * 0.06f)
            lineTo(cx - r * 0.14f, cy + r * 0.68f)
            lineTo(cx + r * 0.38f, cy - r * 0.06f)
            lineTo(cx, cy - r * 0.06f)
            close()
        }
        drawPath(bolt, color = Amber)
    }
}
