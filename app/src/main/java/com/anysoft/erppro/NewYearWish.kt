package com.anysoft.erppro

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * New Year 2027 wish popup (v4.0).
 *
 * Shown once per day after login, only during the January period
 * 2027-01-01..2027-01-31 inclusive, using the device local date.
 * The last-shown date (yyyy-MM-dd) is kept in plain preferences
 * ([Prefs.newYearWishLastShownDate]); outside the period it never shows.
 */
const val NEW_YEAR_WISH_START = "2027-01-01"
const val NEW_YEAR_WISH_END = "2027-01-31"

/** Device local date as yyyy-MM-dd (lexicographic order = date order). */
fun newYearWishToday(): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

/** Pure date gate, kept separate so it is easy to verify/test. */
fun shouldShowNewYearWish(today: String, lastShownDate: String?): Boolean =
    today in NEW_YEAR_WISH_START..NEW_YEAR_WISH_END && lastShownDate != today

/**
 * Gate placed on the main (post-login) shell: decides once per entry
 * whether today's wish is due and marks it shown for today.
 */
@Composable
fun NewYearWishGate() {
    val today = remember { newYearWishToday() }
    var show by remember {
        mutableStateOf(shouldShowNewYearWish(today, Prefs.newYearWishLastShownDate))
    }
    if (show) {
        // Mark as shown for today as soon as it appears, so leaving /
        // killing the app does not bring it back again the same day.
        LaunchedEffect(today) { Prefs.newYearWishLastShownDate = today }
        NewYearWishDialog(onDismiss = { show = false })
    }
}

/**
 * The wish popup itself, with no date gating — screenshot tests render
 * this directly to force-show it on any date. Dismisses via the X
 * button, the Continue button, back press, or tapping outside.
 */
@Composable
fun NewYearWishDialog(onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        NewYearWishContent(onDismiss = onDismiss)
    }
}

@Composable
fun NewYearWishContent(onDismiss: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "new-year")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "new-year-progress"
    )

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF071B4D), Color(0xFF0B63E5), Color(0xFF062A66))
                    )
                )
        ) {
            // Animated fireworks + falling confetti behind the content.
            Canvas(Modifier.matchParentSize()) {
                drawNewYearFireworks(progress)
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = Color.White
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Blue Anysoft logo on a white circle so it stays readable
                // on the dark blue celebration background.
                Box(
                    Modifier
                        .size(132.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.anysoft_blue_logo),
                        contentDescription = "Anysoft logo",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "Happy New Year 2027",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Anysoft ERP Suite",
                    color = Color(0xFFFFD54F),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Wishing you a prosperous and successful year ahead. " +
                        "Thank you for growing your business with Anysoft!",
                    color = Color(0xFFE3EEFD),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Blue
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(50.dp)
                ) {
                    Text("Continue", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
    }
}

private val fireworkColors = listOf(
    Color(0xFFFFD54F), Color(0xFFFF5252), Color(0xFF69F0AE),
    Color(0xFF40C4FF), Color(0xFFE040FB), Color.White
)

// Fixed pseudo-random confetti seeds (x fraction, speed, size, color index)
// so the animation is stable and needs no extra dependency.
private val confettiSeeds = listOf(
    Triple(0.06f, 0.85f, 0), Triple(0.14f, 1.25f, 1),
    Triple(0.22f, 0.65f, 2), Triple(0.31f, 1.45f, 3),
    Triple(0.40f, 0.95f, 4), Triple(0.48f, 1.15f, 5),
    Triple(0.57f, 0.75f, 0), Triple(0.65f, 1.35f, 1),
    Triple(0.73f, 0.90f, 2), Triple(0.81f, 1.55f, 3),
    Triple(0.89f, 0.70f, 4), Triple(0.96f, 1.05f, 5),
    Triple(0.10f, 1.65f, 3), Triple(0.36f, 1.75f, 0),
    Triple(0.62f, 1.60f, 4), Triple(0.86f, 1.85f, 2)
)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNewYearFireworks(
    progress: Float
) {
    // Three staggered firework bursts.
    val bursts = listOf(
        Triple(0.20f, 0.16f, 0.00f),
        Triple(0.82f, 0.13f, 0.33f),
        Triple(0.52f, 0.08f, 0.66f)
    )
    bursts.forEachIndexed { burstIndex, (fx, fy, offset) ->
        val local = (progress + offset) % 1f
        val center = Offset(size.width * fx, size.height * fy)
        val maxRadius = size.minDimension * 0.30f
        val radius = maxRadius * local
        val alpha = (1f - local).coerceIn(0f, 1f)
        val rays = 18
        for (i in 0 until rays) {
            val angle = (2.0 * PI * i / rays).toFloat()
            val color = fireworkColors[(i + burstIndex * 2) % fireworkColors.size]
                .copy(alpha = alpha)
            val inner = Offset(
                center.x + cos(angle) * radius * 0.55f,
                center.y + sin(angle) * radius * 0.55f
            )
            val outer = Offset(
                center.x + cos(angle) * radius,
                center.y + sin(angle) * radius
            )
            drawLine(color, inner, outer, strokeWidth = 3.5f, cap = StrokeCap.Round)
            drawCircle(color, radius = 3.5f, center = outer)
        }
        drawCircle(
            Color.White.copy(alpha = alpha * 0.9f),
            radius = 4f + 3f * (1f - local),
            center = center
        )
    }

    // Falling confetti dots drifting side to side.
    confettiSeeds.forEachIndexed { index, (fx, speed, colorIndex) ->
        val fall = (progress * speed + index * 0.137f) % 1f
        val sway = sin((progress * 2f * PI + index).toFloat()) * size.width * 0.012f
        drawCircle(
            fireworkColors[colorIndex].copy(alpha = 0.9f),
            radius = 4f + (index % 3) * 1.6f,
            center = Offset(size.width * fx + sway, size.height * fall)
        )
    }
}
