@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.Normalizer

data class ProductGalleryImage(val url: String?, val label: String)

fun productGallery(p: JSONObject): List<ProductGalleryImage> {
    val out = mutableListOf<ProductGalleryImage>()
    val seen = mutableSetOf<String>()
    fun add(url: String?, label: String) {
        if (url.isNullOrBlank() || !seen.add(url)) return
        out.add(ProductGalleryImage(url, label))
    }
    add(p.s("image_url"), "Main")
    p.strArr("images").forEachIndexed { i, url -> add(url, if (i == 0) "Main" else "Photo ${i + 1}") }
    p.arr("image_items").forEach { add(it.s("image_url"), "Photo") }
    p.arr("variants").forEach { v ->
        if (v.s("image_path") != null) add(v.s("image_url"), v.s("variant_name") ?: "Variant")
    }
    if (out.isEmpty()) out.add(ProductGalleryImage(null, "Main"))
    return out
}

fun storeProductUrl(p: JSONObject): String {
    val name = p.s("name") ?: "item"
    val slugBase = Normalizer.normalize(name, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .ifBlank { "item" }
    val slug = "$slugBase-${p.i("id")}"
    // ERP store settings website wins if the API sends one; otherwise the
    // per-login app setting (More > Settings), default store.anysoft.lk.
    val fromApi = p.optJSONObject("store")?.let { st ->
        st.s("website_url") ?: st.s("store_website") ?: st.s("website")
    } ?: p.s("website_url")
    var base = (fromApi?.takeIf { it.isNotBlank() } ?: Prefs.storeWebsite).trim()
    if (base.contains("{slug}") || base.contains("{id}")) {
        return base.replace("{slug}", slug).replace("{id}", p.i("id").toString())
            .let { if (it.startsWith("http")) it else "https://$it" }
    }
    if (!base.startsWith("http://", true) && !base.startsWith("https://", true)) {
        base = "https://$base"
    }
    base = base.trimEnd('/')
    return when {
        base.endsWith("/product", true) -> "$base/$slug"
        base.contains("/product/") -> base // already a full product base
        else -> "$base/product/$slug"
    }
}

/** Approved design: swipe carousel, counter, arrows/dots, thumbnails, tap full view. */
@Composable
fun ProductGalleryCarousel(p: JSONObject) {
    val images = remember(p.toString()) { productGallery(p) }
    val pager = rememberPagerState(pageCount = { images.size })
    val scope = rememberCoroutineScope()
    var fullView by remember { mutableStateOf(false) }

    Column {
        Box(
            Modifier.fillMaxWidth().height(300.dp)
                .clip(RoundedCornerShape(20.dp)).background(BlueLight)
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                Box(Modifier.fillMaxSize().clickable { fullView = true }) {
                    NetworkImageFill(images[page].url, Modifier.fillMaxSize())
                }
            }
            p.s("brand_name")?.takeIf { it.isNotBlank() }?.let { brand ->
                Box(
                    Modifier.align(Alignment.TopStart).padding(14.dp)
                        .clip(RoundedCornerShape(50)).background(Color.White)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { Text("● $brand", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Ink) }
            }
            Box(
                Modifier.align(Alignment.TopEnd).padding(14.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0xCC14213A))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("${pager.currentPage + 1} / ${images.size}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            if (images.size > 1) {
                listOf(true to "‹", false to "›").forEach { (prev, arrow) ->
                    Box(
                        Modifier.align(if (prev) Alignment.CenterStart else Alignment.CenterEnd)
                            .padding(horizontal = 10.dp).size(40.dp)
                            .clip(CircleShape).background(Color.White)
                            .clickable {
                                val target = (pager.currentPage + if (prev) -1 else 1)
                                    .coerceIn(0, images.lastIndex)
                                scope.launch { pager.animateScrollToPage(target) }
                            },
                        contentAlignment = Alignment.Center
                    ) { Text(arrow, fontSize = 26.sp, color = Ink, fontWeight = FontWeight.Bold) }
                }
            }
        }
        if (images.size > 1) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                images.indices.forEach { i ->
                    Box(
                        Modifier.size(if (i == pager.currentPage) 22.dp else 8.dp, 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (i == pager.currentPage) Blue else GreyLight)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                images.forEachIndexed { i, img ->
                    val selected = i == pager.currentPage
                    Column(
                        Modifier.width(104.dp).clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .border(if (selected) 2.dp else 1.dp, if (selected) Blue else GreyLight, RoundedCornerShape(14.dp))
                            .clickable { scope.launch { pager.animateScrollToPage(i) } }
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        NetworkImageFill(img.url, Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(10.dp)))
                        Spacer(Modifier.height(5.dp))
                        Text(img.label, fontSize = 12.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("⇄  Swipe to view more", color = Grey, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }

    if (fullView) {
        Dialog(onDismissRequest = { fullView = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                val fullPager = rememberPagerState(initialPage = pager.currentPage, pageCount = { images.size })
                HorizontalPager(state = fullPager, modifier = Modifier.fillMaxSize()) { page ->
                    NetworkImageFill(images[page].url, Modifier.fillMaxSize(), crop = false)
                }
                IconButton(onClick = { fullView = false }, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
                Text(
                    "${fullPager.currentPage + 1} / ${images.size}  •  ${images[fullPager.currentPage].label}",
                    color = Color.White, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp)
                )
            }
        }
    }
}

private fun downloadBitmap(url: String?): Bitmap? {
    if (url.isNullOrBlank()) return null
    return try {
        Api.client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: return@use null
            if (resp.isSuccessful) BitmapFactory.decodeByteArray(bytes, 0, bytes.size) else null
        }
    } catch (e: Exception) { null }
}

private fun drawCover(canvas: Canvas, bmp: Bitmap, dst: RectF, radius: Float = 0f) {
    canvas.save()
    if (radius > 0) {
        val path = android.graphics.Path().apply {
            addRoundRect(dst, radius, radius, android.graphics.Path.Direction.CW)
        }
        canvas.clipPath(path)
    } else canvas.clipRect(dst)
    val scale = maxOf(dst.width() / bmp.width, dst.height() / bmp.height)
    val w = bmp.width * scale
    val h = bmp.height * scale
    val left = dst.centerX() - w / 2f
    val top = dst.centerY() - h / 2f
    canvas.drawBitmap(bmp, null, RectF(left, top, left + w, top + h),
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    canvas.restore()
}


/** WhatsApp share card templates the user picks before sharing (v2.8). */
enum class ShareTemplate(val label: String) {
    PremiumBlue("Premium Blue"),
    CleanWhite("Clean White"),
    DarkLuxury("Dark Luxury"),
    GreenOffer("Green Offer")
}

private data class SharePalette(
    val bgTop: Int, val bgBottom: Int, val accent: Int, val accentDark: Int,
    val title: Int, val sub: Int, val muted: Int, val badgeText: Int,
    val placeholderBg: Int, val photoStroke: Int,
    val pricePillBg: Int, val priceText: Int,
    val featureText: Int, val variantRowBg: Int, val variantRowStroke: Int,
    val variantName: Int, val variantPillBg: Int, val variantPrice: Int,
    val barBg: Int, val barAccent: Int, val barText: Int,
    val shopBg: Int, val shopText: Int, val footer: Int
)

private fun sharePalette(t: ShareTemplate): SharePalette {
    fun rgb(r: Int, g: Int, b: Int) = android.graphics.Color.rgb(r, g, b)
    val gold = rgb(245, 180, 60); val goldDark = rgb(190, 124, 12)
    val ink = rgb(16, 28, 52); val white = android.graphics.Color.WHITE
    return when (t) {
        ShareTemplate.PremiumBlue -> SharePalette(
            rgb(4, 24, 74), rgb(8, 62, 160), gold, goldDark, white, gold, rgb(190, 215, 255), white,
            android.graphics.Color.argb(46, 255, 255, 255), android.graphics.Color.argb(160, 245, 180, 60),
            rgb(6, 32, 92), gold, white, white, 0, ink, rgb(4, 24, 74), gold,
            rgb(8, 52, 140), gold, white, gold, ink, rgb(190, 215, 255)
        )
        ShareTemplate.CleanWhite -> SharePalette(
            white, rgb(232, 241, 255), rgb(11, 99, 229), rgb(8, 74, 173), ink, rgb(11, 99, 229),
            rgb(90, 110, 140), ink, rgb(227, 238, 253), rgb(170, 200, 245),
            rgb(11, 99, 229), white, ink, white, rgb(205, 222, 248), ink, rgb(11, 99, 229), white,
            rgb(8, 52, 140), gold, white, gold, ink, rgb(90, 110, 140)
        )
        ShareTemplate.DarkLuxury -> SharePalette(
            rgb(8, 8, 14), rgb(30, 30, 42), gold, goldDark, white, gold, rgb(200, 200, 215), white,
            android.graphics.Color.argb(46, 255, 255, 255), android.graphics.Color.argb(170, 245, 180, 60),
            rgb(10, 10, 16), gold, white, rgb(35, 35, 47), rgb(70, 70, 90), white, gold, ink,
            rgb(18, 18, 28), gold, white, gold, ink, rgb(190, 190, 205)
        )
        ShareTemplate.GreenOffer -> SharePalette(
            rgb(5, 52, 32), rgb(13, 122, 62), rgb(255, 210, 63), rgb(190, 140, 0), white, rgb(255, 210, 63),
            rgb(190, 240, 210), white, android.graphics.Color.argb(46, 255, 255, 255),
            android.graphics.Color.argb(170, 255, 210, 63), rgb(255, 210, 63), rgb(5, 52, 32),
            white, white, 0, ink, rgb(13, 122, 62), white,
            rgb(4, 42, 26), rgb(255, 210, 63), white, rgb(255, 210, 63), ink, rgb(190, 240, 210)
        )
    }
}

/**
 * WhatsApp product share template (v2.7 neat layout): navy + gold poster
 * with safe padding on every edge. Height is computed from the exact same
 * layout constants used to draw, so nothing can clip at the top (store
 * name / slogan) or bottom (last variant row / order bar), for 1 variant
 * or many. Product and variant photos are contained, never cropped.
 */
fun renderProductShareCard(
    p: JSONObject,
    mainPhoto: Bitmap?,
    variantPhotos: List<Bitmap?>,
    logo: Bitmap?,
    template: ShareTemplate = ShareTemplate.PremiumBlue
): Bitmap {
    val pal = sharePalette(template)
    val width = 1080
    val pad = 64f                       // safe padding, all edges
    val contentW = width - pad * 2
    val variants = p.arr("variants").take(4)
    val ink = android.graphics.Color.rgb(16, 28, 52)
    val white = android.graphics.Color.WHITE

    fun paint(size: Float, color: Int, bold: Boolean = false, italic: Boolean = false) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color
            typeface = Typeface.create(
                Typeface.DEFAULT,
                when { bold && italic -> Typeface.BOLD_ITALIC; bold -> Typeface.BOLD; italic -> Typeface.ITALIC; else -> Typeface.NORMAL }
            )
        }
    fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    fun stroke(color: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = w; this.color = color
    }
    fun wrap(text: String, pt: Paint, maxW: Float): List<String> {
        val lines = mutableListOf<String>(); var cur = ""
        text.split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { word ->
            val cand = if (cur.isEmpty()) word else "$cur $word"
            if (pt.measureText(cand) <= maxW || cur.isEmpty()) cur = cand
            else { lines.add(cur); cur = word }
        }
        if (cur.isNotEmpty()) lines.add(cur)
        return lines.ifEmpty { listOf("") }
    }
    fun fit(text: String, size: Float, maxW: Float, color: Int, bold: Boolean = true): Paint {
        var s = size; var pt = paint(s, color, bold = bold)
        while (s > 18f && pt.measureText(text) > maxW) { s -= 2f; pt = paint(s, color, bold = bold) }
        return pt
    }
    fun ellipsize(text: String, pt: Paint, maxW: Float): String {
        if (pt.measureText(text) <= maxW) return text
        var t = text
        while (t.isNotEmpty() && pt.measureText("$t…") > maxW) t = t.dropLast(1)
        return "$t…"
    }
    fun centred(canvas: Canvas, text: String, y: Float, pt: Paint) {
        canvas.drawText(text, (width - pt.measureText(text)) / 2f, y, pt)
    }
    fun drawContain(canvas: Canvas, bmp: Bitmap, dst: RectF, radius: Float) {
        canvas.save()
        val path = android.graphics.Path().apply {
            addRoundRect(dst, radius, radius, android.graphics.Path.Direction.CW)
        }
        canvas.clipPath(path)
        canvas.drawRect(dst, fill(white))
        val inset = 14f
        val box = RectF(dst.left + inset, dst.top + inset, dst.right - inset, dst.bottom - inset)
        val scale = minOf(box.width() / bmp.width, box.height() / bmp.height)
        val w = bmp.width * scale; val h = bmp.height * scale
        val left = box.centerX() - w / 2f; val top = box.centerY() - h / 2f
        canvas.drawBitmap(bmp, null, RectF(left, top, left + w, top + h),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
    }

    // ---- Layout constants (single source for height + drawing) ----
    val sloganRaw = p.optJSONObject("store")?.s("site_tagline")?.takeIf { it.isNotBlank() }
        ?: Prefs.user()?.s("site_tagline")?.takeIf { it.isNotBlank() }
    val sloganLines = sloganRaw?.let { wrap(it.uppercase(), paint(25f, pal.accent, bold = true), 512f).take(2) }
        ?: emptyList()
    val headerH = if (sloganLines.size > 1) 150f else 116f
    val gapAfterHeader = 30f
    val photoH = 440f
    val gapAfterPhoto = 42f
    val namePaint = paint(54f, pal.title, bold = true)
    val nameLines = wrap(p.s("name") ?: "-", namePaint, contentW - 24f).take(2)
    val nameLineH = 62f
    val sub = listOfNotNull(p.s("category_name"), p.s("brand_name"))
        .filter { it.isNotBlank() }.joinToString("  •  ")
    val subH = if (sub.isNotBlank()) 46f else 12f
    val gapBeforePrice = 34f // includes centred accent divider
    val pricePillH = 92f
    val gapAfterPrice = 30f
    val featuresH = 146f // icon + up to 2 label lines, clear of variant rows
    val variantRowH = 112f
    val variantGap = 14f
    val variantsHeadH = if (variants.isEmpty()) 0f else 46f
    val variantsH = if (variants.isEmpty()) 0f
        else variantsHeadH + variants.size * variantRowH + (variants.size - 1) * variantGap
    val gapBeforeBar = 30f
    val barH = 122f
    val footerH = 52f

    val height = (pad + headerH + gapAfterHeader + photoH + gapAfterPhoto +
        nameLines.size * nameLineH + subH + gapBeforePrice + pricePillH +
        gapAfterPrice + featuresH + variantsH + gapBeforeBar + barH + footerH + pad).toInt()

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, 0f, height.toFloat(), pal.bgTop, pal.bgBottom, Shader.TileMode.CLAMP)
    })

    var y = pad
    // ---- Header: logo, store name (top) + slogan (below), genuine badge ----
    val logoRect = RectF(pad, y + 6f, pad + 104f, y + 110f)
    if (logo != null) drawContain(canvas, logo, logoRect, 22f)
    else {
        canvas.drawRoundRect(logoRect, 22f, 22f, fill(pal.placeholderBg))
        canvas.drawRoundRect(logoRect, 22f, 22f, stroke(pal.accent, 3f))
        val ap = paint(52f, pal.accent, bold = true)
        canvas.drawText("A", logoRect.centerX() - ap.measureText("A") / 2f, logoRect.centerY() + 19f, ap)
    }
    val storeName = p.optJSONObject("store")?.s("store_name")?.takeIf { it.isNotBlank() }
        ?: Prefs.user()?.s("store_name")?.takeIf { it.isNotBlank() } ?: "Anysoft"
    val slogan = sloganRaw
    val badgeW = 252f
    val textX = pad + 128f
    val textMaxW = width - pad - badgeW - 28f - textX
    val storePaint = fit(storeName, 54f, textMaxW, pal.title)
    if (slogan != null) {
        canvas.drawText(ellipsize(storeName, storePaint, textMaxW), textX, y + 58f, storePaint)
        sloganLines.forEachIndexed { i, line ->
            canvas.drawText(line, textX + 2f, y + 100f + i * 34f, paint(25f, pal.accent, bold = true))
        }
    } else {
        // No slogan: name single line, vertically centred, no blank space.
        canvas.drawText(ellipsize(storeName, storePaint, textMaxW), textX, y + 76f, storePaint)
    }
    val badge = RectF(width - pad - badgeW, y + 14f, width - pad, y + 102f)
    canvas.drawRoundRect(badge, 22f, 22f, stroke(pal.accent, 3f))
    canvas.drawText("✓ GENUINE", badge.left + 36f, badge.top + 40f, paint(30f, pal.badgeText, bold = true))
    canvas.drawText("PRODUCTS", badge.left + 36f, badge.top + 76f, paint(30f, pal.badgeText, bold = true))
    y += headerH + gapAfterHeader

    // ---- Main photo (contained on white, brand chip) ----
    val photoRect = RectF(pad, y, width - pad, y + photoH)
    if (mainPhoto != null) drawContain(canvas, mainPhoto, photoRect, 32f)
    else {
        canvas.drawRoundRect(photoRect, 32f, 32f, fill(pal.placeholderBg))
        centred(canvas, "No photo", photoRect.centerY() + 12f, paint(36f, pal.muted, bold = true))
    }
    canvas.drawRoundRect(photoRect, 32f, 32f, stroke(pal.photoStroke, 3f))
    p.s("brand_name")?.takeIf { it.isNotBlank() }?.let { brand ->
        val bp = paint(28f, ink, bold = true)
        val label = brand.uppercase()
        val chip = RectF(pad + 24f, y + 24f, pad + 24f + bp.measureText(label) + 44f, y + 80f)
        canvas.drawRoundRect(chip, 28f, 28f, fill(white))
        canvas.drawText(label, chip.left + 22f, chip.centerY() + 10f, bp)
    }
    if (template == ShareTemplate.GreenOffer) {
        val op = paint(30f, ink, bold = true)
        val label = "★ SPECIAL OFFER"
        val chipW = op.measureText(label) + 52f
        val chip = RectF(width - pad - 24f - chipW, y + 24f, width - pad - 24f, y + 84f)
        canvas.drawRoundRect(chip, 30f, 30f, fill(pal.accent))
        canvas.drawText(label, chip.left + 26f, chip.centerY() + 11f, op)
    }
    y += photoH + gapAfterPhoto

    // ---- Name + category/brand ----
    nameLines.forEach { line ->
        y += nameLineH
        centred(canvas, line, y - 14f, namePaint)
    }
    if (sub.isNotBlank()) {
        y += subH
        val subText = sub.uppercase()
        val subPaint = fit(subText, 28f, contentW - 24f, pal.sub)
        centred(canvas, ellipsize(subText, subPaint, contentW - 24f), y - 10f, subPaint)
    } else y += subH

    // ---- Accent divider + price pill ----
    canvas.drawRoundRect(RectF(width / 2f - 60f, y + 12f, width / 2f + 60f, y + 17f), 3f, 3f, fill(pal.accent))
    y += gapBeforePrice
    val priceText = rs(p.d("price"))
    val pp = fit(priceText, 60f, contentW - 180f, pal.priceText)
    val pillW = pp.measureText(priceText) + 140f
    val pill = RectF((width - pillW) / 2f, y, (width + pillW) / 2f, y + pricePillH)
    canvas.drawRoundRect(pill, pricePillH / 2f, pricePillH / 2f, fill(pal.pricePillBg))
    canvas.drawRoundRect(pill, pricePillH / 2f, pricePillH / 2f, stroke(pal.accent, 4f))
    centred(canvas, priceText, pill.centerY() + 21f, pp)
    y += pricePillH + gapAfterPrice

    // ---- Feature row ----
    val features = listOf(
        "✓" to "100% Genuine", "★" to "Warranty",
        "➤" to "Island-wide Delivery", "●" to if (p.d("stock") > 0) "In Stock" else "Order Now"
    )
    canvas.drawRoundRect(RectF(pad, y, width - pad, y + featuresH), 26f, 26f, fill(pal.placeholderBg))
    val colW = contentW / features.size
    features.forEachIndexed { i, (icon, label) ->
        val cx = pad + colW * i + colW / 2f
        canvas.drawCircle(cx, y + 40f, 29f, stroke(pal.accent, 3f))
        val ip = paint(30f, pal.accent, bold = true)
        canvas.drawText(icon, cx - ip.measureText(icon) / 2f, y + 51f, ip)
        val lp = paint(23f, pal.featureText, bold = true)
        wrap(label, lp, colW - 14f).take(2).forEachIndexed { li, line ->
            canvas.drawText(line, cx - lp.measureText(line) / 2f, y + 102f + li * 30f, lp)
        }
    }
    y += featuresH

    // ---- Variant rows (photo, name, price — full width, never clipped) ----
    if (variants.isNotEmpty()) {
        canvas.drawText("VARIANTS", pad + 4f, y + 30f, paint(26f, pal.accent, bold = true))
        val count = "${variants.size} option${if (variants.size == 1) "" else "s"}"
        val cp = paint(26f, pal.muted)
        canvas.drawText(count, width - pad - 4f - cp.measureText(count), y + 30f, cp)
        y += variantsHeadH
    }
    variants.forEachIndexed { i, v ->
        val row = RectF(pad, y, width - pad, y + variantRowH)
        canvas.drawRoundRect(row, 26f, 26f, fill(pal.variantRowBg))
        if (pal.variantRowStroke != 0) canvas.drawRoundRect(row, 26f, 26f, stroke(pal.variantRowStroke, 2f))
        val thumb = RectF(pad + 18f, y + 14f, pad + 18f + 132f, y + variantRowH - 14f)
        val photo = variantPhotos.getOrNull(i) ?: mainPhoto
        if (photo != null) drawContain(canvas, photo, thumb, 18f)
        else {
            canvas.drawRoundRect(thumb, 18f, 18f, fill(android.graphics.Color.rgb(232, 240, 252)))
            val np = paint(34f, pal.accentDark, bold = true)
            val num = "%02d".format(i + 1)
            canvas.drawText(num, thumb.centerX() - np.measureText(num) / 2f, thumb.centerY() + 12f, np)
        }
        val vPrice = rs(v.d("price").takeIf { it > 0 } ?: v.d("selling_price"))
        val vpp = fit(vPrice, 36f, 300f, pal.variantPrice)
        val vPillW = vpp.measureText(vPrice) + 56f
        val vPill = RectF(row.right - 24f - vPillW, row.centerY() - 34f, row.right - 24f, row.centerY() + 34f)
        canvas.drawRoundRect(vPill, 34f, 34f, fill(pal.variantPillBg))
        canvas.drawText(vPrice, vPill.centerX() - vpp.measureText(vPrice) / 2f, vPill.centerY() + 13f, vpp)
        val nameX = thumb.right + 26f
        val nameMaxW = vPill.left - 24f - nameX
        val vp = fit(v.s("variant_name") ?: "Variant", 38f, nameMaxW, pal.variantName)
        canvas.drawText(
            ellipsize(v.s("variant_name") ?: "Variant", vp, nameMaxW),
            nameX, row.centerY() + 13f, vp
        )
        y += variantRowH + if (i < variants.lastIndex) variantGap else 0f
    }

    // ---- Order bar + footer ----
    y += gapBeforeBar
    val bar = RectF(pad, y, width - pad, y + barH)
    canvas.drawRoundRect(bar, 34f, 34f, fill(pal.barBg))
    canvas.drawRoundRect(bar, 34f, 34f, stroke(pal.accent, 4f))
    val site = storeProductUrl(p).removePrefix("https://").removePrefix("http://")
        .substringBefore("/product/")
    canvas.drawText("Order now:", bar.left + 40f, bar.top + 50f, paint(30f, pal.barAccent, italic = true))
    val sp = fit(site, 36f, 360f, pal.barText)
    canvas.drawText(ellipsize(site, sp, 360f), bar.left + 40f, bar.top + 98f, sp)
    canvas.drawCircle(bar.left + 462f, bar.centerY(), 32f, fill(android.graphics.Color.rgb(37, 211, 102)))
    val wa = paint(34f, white, bold = true)
    canvas.drawText("✆", bar.left + 462f - wa.measureText("✆") / 2f, bar.centerY() + 12f, wa)
    canvas.drawText("+94 75 456 7774", bar.left + 508f, bar.centerY() + 11f, paint(29f, pal.barText, bold = true))
    val shop = RectF(bar.right - 196f, bar.centerY() - 36f, bar.right - 24f, bar.centerY() + 36f)
    canvas.drawRoundRect(shop, 36f, 36f, fill(pal.shopBg))
    canvas.drawText("SHOP NOW ›", shop.left + 22f, shop.centerY() + 10f, paint(26f, pal.shopText, bold = true))
    y += barH
    val footer = "•  100% Genuine Product  •  Island-wide Delivery  •  Warranty Available  •"
    val fp = fit(footer, 27f, contentW, pal.footer, bold = false)
    centred(canvas, footer, y + 40f, fp)
    return bitmap
}

/** Downloads main/variant/logo photos once for picker + share. IO only. */
fun loadSharePhotos(context: Context, p: JSONObject): Triple<Bitmap?, List<Bitmap?>, Bitmap?> {
    val gallery = productGallery(p)
    val mainPhoto = downloadBitmap(gallery.firstOrNull()?.url)
    val variantPhotos = p.arr("variants").take(6).map { v ->
        if (v.s("image_path") != null) downloadBitmap(v.s("image_url")) else null
    }
    val storeLogoUrl = p.optJSONObject("store")?.s("logo_url")
        ?: Prefs.user()?.s("logo_url")
    val logo = downloadBitmap(
        storeLogoUrl?.let { raw ->
            if (raw.startsWith("http")) raw
            else Prefs.server.trimEnd('/') + "/" + raw.trimStart('/')
        }
    ) ?: try {
        BitmapFactory.decodeResource(context.resources, R.drawable.anysoft_logo)
    } catch (e: Exception) { null }
    return Triple(mainPhoto, variantPhotos, logo)
}

fun shareProductOnWhatsApp(
    context: Context,
    p: JSONObject,
    template: ShareTemplate = ShareTemplate.PremiumBlue,
    preRendered: Bitmap? = null
) {
    CoroutineScope(Dispatchers.IO).launch {
        try {
            val card = preRendered ?: run {
                val (mainPhoto, variantPhotos, logo) = loadSharePhotos(context, p)
                renderProductShareCard(p, mainPhoto, variantPhotos, logo, template)
            }
            val dir = File(context.cacheDir, "images").apply { mkdirs() }
            val file = File(dir, "product-${p.i("id")}-share-${template.name}.png")
            FileOutputStream(file).use { card.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val variantLines = p.arr("variants").joinToString("\n") { v ->
                "• ${v.s("variant_name") ?: "Variant"} — ${rs(v.d("price").takeIf { it > 0 } ?: v.d("selling_price"))}"
            }
            val caption = buildString {
                append("*${p.s("name") ?: "Product"}*\n")
                append("${rs(p.d("price"))}\n")
                if (variantLines.isNotBlank()) append("\nVariants:\n$variantLines\n")
                append("\n${storeProductUrl(p)}\n")
                append("Anysoft Store • Order: +94 75 456 7774")
            }
            fun intent(pkg: String?) = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                clipData = ClipData.newRawUri("Product", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (pkg != null) setPackage(pkg)
            }
            withContext(Dispatchers.Main) {
                try { context.startActivity(intent("com.whatsapp")) }
                catch (e: Exception) {
                    context.startActivity(Intent.createChooser(intent(null), "Share product")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Could not create the share image. Please try again.", Toast.LENGTH_LONG).show()
            }
        }
    }
}

/**
 * Template picker (v2.8): 4 template thumbnails, tap to select, full
 * preview below, then share the selected card image + caption/link.
 */
@Composable
fun ShareTemplatePicker(
    p: JSONObject,
    mainPhoto: Bitmap?,
    variantPhotos: List<Bitmap?>,
    logo: Bitmap?,
    onShare: (ShareTemplate, Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val cards = remember(p.toString()) {
        ShareTemplate.values().map { t ->
            t to renderProductShareCard(p, mainPhoto, variantPhotos, logo, t)
        }
    }
    var selected by remember { mutableStateOf(ShareTemplate.PremiumBlue) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Choose share template", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Ink)
        Text("Tap a template, preview it, then share on WhatsApp", color = Grey, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        cards.chunked(2).forEach { rowCards ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowCards.forEach { (template, bitmap) ->
                    val isSel = template == selected
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .background(if (isSel) BlueLight else Color.White)
                            .border(if (isSel) 3.dp else 1.dp, if (isSel) Blue else GreyLight, RoundedCornerShape(16.dp))
                            .clickable { selected = template }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = template.label,
                            modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            (if (isSel) "✓ " else "") + template.label,
                            fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            color = if (isSel) Blue else Ink, maxLines = 1
                        )
                    }
                }
                if (rowCards.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
        }
        Text("Preview — ${selected.label}", fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(8.dp))
        val preview = cards.first { it.first == selected }.second
        Image(
            bitmap = preview.asImageBitmap(),
            contentDescription = "Selected template preview",
            modifier = Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(16.dp))
                .background(BlueLight),
            contentScale = ContentScale.Fit
        )
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { onShare(selected, preview) },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White)
        ) {
            Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text("Share on WhatsApp", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text("Cancel")
        }
    }
}

@Composable
fun ProductWhatsAppShareButton(p: JSONObject) {
    val context = LocalContext.current
    var showPicker by remember { mutableStateOf(false) }
    var photos by remember { mutableStateOf<Triple<Bitmap?, List<Bitmap?>, Bitmap?>?>(null) }
    LaunchedEffect(showPicker) {
        if (showPicker && photos == null) {
            photos = withContext(Dispatchers.IO) { loadSharePhotos(context, p) }
        }
    }
    Button(
            onClick = { showPicker = true },
            modifier = Modifier.fillMaxWidth().height(58.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White)
        ) {
            Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Share on WhatsApp", fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                Text("Choose a template and send to customer", fontSize = 11.sp, maxLines = 1)
            }
    }
    if (showPicker) {
        Dialog(onDismissRequest = { showPicker = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(
                Modifier.fillMaxWidth(0.96f).fillMaxSize(0.94f)
                    .clip(RoundedCornerShape(24.dp)).background(Color.White)
            ) {
                val loaded = photos
                if (loaded == null) {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = Blue)
                        Spacer(Modifier.height(14.dp))
                        Text("Preparing templates…", color = Ink, fontWeight = FontWeight.Bold)
                    }
                } else {
                    ShareTemplatePicker(
                        p = p,
                        mainPhoto = loaded.first,
                        variantPhotos = loaded.second,
                        logo = loaded.third,
                        onShare = { template, bitmap ->
                            showPicker = false
                            shareProductOnWhatsApp(context, p, template, bitmap)
                        },
                        onDismiss = { showPicker = false }
                    )
                }
            }
        }
    }
}

@Composable
fun ProductWhatsAppShare(p: JSONObject) {
    val variants = p.arr("variants")
    Column {
        AppCard {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Chat, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("WhatsApp Share Preview", fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Text("Customer View", color = Grey, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row {
                    NetworkImage(productGallery(p).firstOrNull()?.url, 64.dp, 12.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.s("name") ?: "-", fontWeight = FontWeight.Bold, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        variants.firstOrNull()?.let { v ->
                            Text("Variant: ${v.s("variant_name") ?: "-"}", color = Grey, fontSize = 13.sp, maxLines = 1)
                        }
                        Text(rs(p.d("price")), color = Blue, fontWeight = FontWeight.ExtraBold)
                        Text(storeProductUrl(p), color = Blue, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Anysoft Store • Tap to view product", color = Grey, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
