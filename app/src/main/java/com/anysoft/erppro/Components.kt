@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

val Blue = Color(0xFF0B63E5)
val BlueDark = Color(0xFF084AAD)
val BlueLight = Color(0xFFE3EEFD)
val Bg = Color(0xFFF4F7FC)
val Green = Color(0xFF1B8C4A)
val GreenLight = Color(0xFFE2F4E9)
val Red = Color(0xFFD93025)
val RedLight = Color(0xFFFCE8E6)
val Amber = Color(0xFFB26A00)
val AmberLight = Color(0xFFFFF1D6)
val Grey = Color(0xFF5F6B7A)
val GreyLight = Color(0xFFE8EDF3)
val Ink = Color(0xFF14213A)
val WhatsAppGreen = Color(0xFF1FA855)
val WhatsAppGreenDark = Color(0xFF128C4B)

@Composable
fun Refreshable(onRefresh: suspend () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val state = rememberPullToRefreshState()
    // Key on isRefreshing itself: the old LaunchedEffect(state) could leave
    // the indicator spinning forever (grey circle stuck under the search
    // bar on Sales and every other list using this wrapper).
    LaunchedEffect(state.isRefreshing) {
        if (state.isRefreshing) {
            try {
                onRefresh()
            } finally {
                state.endRefresh()
            }
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .nestedScroll(state.nestedScrollConnection)
    ) {
        content()
        // Only render the indicator while actually refreshing; at rest the
        // container could stay visible as a stuck grey circle.
        if (state.isRefreshing) {
            PullToRefreshContainer(state = state, modifier = Modifier.align(Alignment.TopCenter))
        }
    }
}

@Composable
fun LoadingBox() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(BlueLight),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Blue, modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
            }
            Spacer(Modifier.height(14.dp))
            Text("Loading...", color = Grey, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun ErrorBox(message: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Something went wrong", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Ink)
            Spacer(Modifier.height(8.dp))
            Text(message, color = Grey, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Retry")
            }
        }
    }
}

@Composable
fun EmptyBox(message: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(BlueLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = Blue, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(message, color = Grey, textAlign = TextAlign.Center, fontSize = 14.sp)
        }
    }
}

/** Blue gradient header card used on dashboard / detail screens. */
@Composable
fun GradientHeaderCard(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(BlueDark, Blue)))
            .padding(18.dp)
    ) { content() }
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.width(4.dp).height(18.dp)
                .clip(RoundedCornerShape(2.dp)).background(Blue)
        )
        Spacer(Modifier.width(8.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
    }
}

@Composable
fun Badge(text: String, bg: Color, fg: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

fun statusColors(status: String?): Pair<Color, Color> = when (status?.lowercase()) {
    "paid", "completed", "complete", "delivered", "active", "available", "converted" -> GreenLight to Green
    "pending", "partial", "processing", "draft", "sent" -> AmberLight to Amber
    "cancelled", "canceled", "returned", "overdue", "unpaid", "void", "sold", "defective" -> RedLight to Red
    else -> BlueLight to Blue
}

@Composable
fun StatusBadge(status: String?) {
    if (status.isNullOrBlank()) return
    val (bg, fg) = statusColors(status)
    Badge(status.replaceFirstChar { it.uppercase() }, bg, fg)
}

@Composable
fun StockBadge(stock: Double) {
    when {
        stock <= 0 -> Badge("Out of stock", RedLight, Red)
        stock <= 5 -> Badge("Low: ${qty(stock)}", AmberLight, Amber)
        else -> Badge("Stock: ${qty(stock)}", GreenLight, Green)
    }
}

@Composable
fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(Modifier.padding(14.dp)) { content() }
    }
}

@Composable
fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Ink,
    sub: String? = null,
    icon: ImageVector? = null
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Box(
                        Modifier.size(26.dp).clip(RoundedCornerShape(9.dp)).background(BlueLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = Blue, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Text(label, color = Grey, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            // Shrink long amounts (e.g. Rs. 1,177,925.00) instead of
            // truncating them with an ellipsis.
            Text(
                value, color = valueColor, fontWeight = FontWeight.Bold,
                fontSize = when {
                    value.length >= 17 -> 12.sp
                    value.length >= 15 -> 13.sp
                    value.length >= 13 -> 15.sp
                    else -> 18.sp
                },
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
            if (sub != null) {
                Spacer(Modifier.height(2.dp))
                Text(sub, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Grey) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = "Clear", tint = Grey)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            focusedBorderColor = Blue,
            unfocusedBorderColor = GreyLight
        )
    )
}

@Composable
fun KeyValue(label: String, value: String, valueColor: Color = Ink, bold: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(label, color = Grey, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(
            value, color = valueColor, fontSize = 14.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.3f)
        )
    }
}

/** Simple bar chart drawn with Compose Canvas. labels under bars, values on top. */
@Composable
fun BarChart(data: List<Pair<String, Double>>, modifier: Modifier = Modifier, barColor: Color = Blue) {
    if (data.isEmpty()) {
        EmptyBox("No data for this period")
        return
    }
    val max = data.maxOf { it.second }.takeIf { it > 0 } ?: 1.0
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(130.dp)) {
            val n = data.size
            val slot = size.width / n
            val barW = slot * 0.55f
            data.forEachIndexed { idx, (_, v) ->
                val h = ((v / max).toFloat() * (size.height - 8f)).coerceAtLeast(3f)
                val x = slot * idx + (slot - barW) / 2f
                drawRoundRect(
                    color = if (v == max && max > 0) BlueDark else barColor,
                    topLeft = Offset(x, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
            drawLine(GreyLight, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 2f)
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            data.forEach { (label, _) ->
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 10.sp,
                    color = Grey,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ---- Minimal OkHttp bitmap loader (no extra image dependency) ----

private val bitmapCache = mutableMapOf<String, Bitmap>()

@Composable
fun NetworkImage(url: String?, size: Dp = 56.dp, corner: Dp = 12.dp) {
    var bitmap by remember(url) { mutableStateOf(url?.let { bitmapCache[it] }) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank() || bitmap != null) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder().url(url).build()
                Api.client.newCall(req).execute().use { resp ->
                    val bytes = resp.body?.bytes() ?: return@use null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }?.also { bitmapCache[url] = it }
            } catch (e: Exception) {
                null
            }
        }
    }
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(BlueLight),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(Icons.Filled.Image, contentDescription = null, tint = Blue, modifier = Modifier.size(size / 2))
        }
    }
}

@Composable
fun NetworkImageFill(url: String?, modifier: Modifier = Modifier, crop: Boolean = true) {
    var bitmap by remember(url) { mutableStateOf(url?.let { bitmapCache[it] }) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank() || bitmap != null) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder().url(url).build()
                Api.client.newCall(req).execute().use { resp ->
                    val bytes = resp.body?.bytes() ?: return@use null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }?.also { bitmapCache[url] = it }
            } catch (e: Exception) { null }
        }
    }
    Box(modifier.background(BlueLight), contentAlignment = Alignment.Center) {
        val bmp = bitmap
        if (bmp != null) {
            Image(bitmap = bmp.asImageBitmap(), contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
        } else {
            Icon(Icons.Filled.Image, contentDescription = null, tint = Blue, modifier = Modifier.size(48.dp))
        }
    }
}

@Composable
fun AvatarCircle(name: String?, size: Dp = 46.dp) {
    val initial = name?.trim()?.firstOrNull()?.uppercase() ?: "?"
    Box(
        Modifier.size(size).clip(CircleShape).background(BlueLight),
        contentAlignment = Alignment.Center
    ) {
        Text(initial, color = Blue, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}
