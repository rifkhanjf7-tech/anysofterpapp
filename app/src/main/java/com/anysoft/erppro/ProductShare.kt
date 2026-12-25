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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    logo: Bitmap?
): Bitmap {
    val width = 1080
    val pad = 64f                       // safe padding, all edges
    val contentW = width - pad * 2
    val variants = p.arr("variants").take(4)
    val navy = android.graphics.Color.rgb(4, 24, 74)
    val navy2 = android.graphics.Color.rgb(8, 62, 160)
    val ink = android.graphics.Color.rgb(16, 28, 52)
    val gold = android.graphics.Color.rgb(245, 180, 60)
    val goldDark = android.graphics.Color.rgb(190, 124, 12)
    val white = android.graphics.Color.WHITE
    val lightBlue = android.graphics.Color.rgb(190, 215, 255)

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
    val headerH = 116f
    val gapAfterHeader = 30f
    val photoH = 440f
    val gapAfterPhoto = 34f
    val namePaint = paint(56f, white, bold = true, italic = true)
    val nameLines = wrap(p.s("name") ?: "-", namePaint, contentW - 24f).take(2)
    val nameLineH = 66f
    val sub = listOfNotNull(p.s("category_name"), p.s("brand_name"))
        .filter { it.isNotBlank() }.joinToString("  •  ")
    val subH = if (sub.isNotBlank()) 50f else 12f
    val gapBeforePrice = 22f
    val pricePillH = 96f
    val gapAfterPrice = 26f
    val featuresH = 108f
    val variantRowH = 118f
    val variantGap = 16f
    val variantsH = if (variants.isEmpty()) 0f
        else variants.size * variantRowH + (variants.size - 1) * variantGap
    val gapBeforeBar = 30f
    val barH = 122f
    val footerH = 52f

    val height = (pad + headerH + gapAfterHeader + photoH + gapAfterPhoto +
        nameLines.size * nameLineH + subH + gapBeforePrice + pricePillH +
        gapAfterPrice + featuresH + variantsH + gapBeforeBar + barH + footerH + pad).toInt()

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, 0f, height.toFloat(), navy, navy2, Shader.TileMode.CLAMP)
    })
    // Subtle gold arcs kept inside the safe area
    canvas.drawArc(RectF(width - 520f, -300f, width + 180f, 340f), 90f, 130f, false,
        stroke(android.graphics.Color.argb(130, 245, 180, 60), 4f))
    canvas.drawArc(RectF(-380f, height - 520f, 300f, height + 160f), -70f, 120f, false,
        stroke(android.graphics.Color.argb(110, 245, 180, 60), 4f))

    var y = pad
    // ---- Header: logo, store name (top) + slogan (below), genuine badge ----
    val logoRect = RectF(pad, y + 6f, pad + 104f, y + 110f)
    if (logo != null) drawContain(canvas, logo, logoRect, 22f)
    else {
        canvas.drawRoundRect(logoRect, 22f, 22f, fill(android.graphics.Color.argb(46, 255, 255, 255)))
        canvas.drawRoundRect(logoRect, 22f, 22f, stroke(gold, 3f))
        val ap = paint(52f, gold, bold = true)
        canvas.drawText("A", logoRect.centerX() - ap.measureText("A") / 2f, logoRect.centerY() + 19f, ap)
    }
    val storeName = p.optJSONObject("store")?.s("store_name")?.takeIf { it.isNotBlank() }
        ?: Prefs.user()?.s("store_name")?.takeIf { it.isNotBlank() } ?: "Anysoft"
    val slogan = p.optJSONObject("store")?.s("site_tagline")?.takeIf { it.isNotBlank() }
        ?: Prefs.user()?.s("site_tagline")?.takeIf { it.isNotBlank() }
    val badgeW = 252f
    val textX = pad + 128f
    val textMaxW = width - pad - badgeW - 28f - textX
    val storePaint = fit(storeName, 54f, textMaxW, white)
    if (slogan != null) {
        canvas.drawText(ellipsize(storeName, storePaint, textMaxW), textX, y + 58f, storePaint)
        val sloganText = slogan.uppercase()
        val sloganPaint = fit(sloganText, 26f, textMaxW, gold)
        canvas.drawText(ellipsize(sloganText, sloganPaint, textMaxW), textX + 2f, y + 100f, sloganPaint)
    } else {
        // No slogan: name single line, vertically centred, no blank space.
        canvas.drawText(ellipsize(storeName, storePaint, textMaxW), textX, y + 76f, storePaint)
    }
    val badge = RectF(width - pad - badgeW, y + 14f, width - pad, y + 102f)
    canvas.drawRoundRect(badge, 22f, 22f, stroke(gold, 3f))
    canvas.drawText("✓ GENUINE", badge.left + 36f, badge.top + 40f, paint(30f, white, bold = true))
    canvas.drawText("PRODUCTS", badge.left + 36f, badge.top + 76f, paint(30f, white, bold = true))
    y += headerH + gapAfterHeader

    // ---- Main photo (contained on white, brand chip) ----
    val photoRect = RectF(pad, y, width - pad, y + photoH)
    if (mainPhoto != null) drawContain(canvas, mainPhoto, photoRect, 32f)
    else {
        canvas.drawRoundRect(photoRect, 32f, 32f, fill(android.graphics.Color.argb(46, 255, 255, 255)))
        centred(canvas, "No photo", photoRect.centerY() + 12f, paint(36f, lightBlue, bold = true))
    }
    canvas.drawRoundRect(photoRect, 32f, 32f, stroke(android.graphics.Color.argb(160, 245, 180, 60), 3f))
    p.s("brand_name")?.takeIf { it.isNotBlank() }?.let { brand ->
        val bp = paint(28f, ink, bold = true)
        val label = brand.uppercase()
        val chip = RectF(pad + 24f, y + 24f, pad + 24f + bp.measureText(label) + 44f, y + 80f)
        canvas.drawRoundRect(chip, 28f, 28f, fill(white))
        canvas.drawText(label, chip.left + 22f, chip.centerY() + 10f, bp)
    }
    y += photoH + gapAfterPhoto

    // ---- Name + category/brand ----
    nameLines.forEach { line ->
        y += nameLineH
        centred(canvas, line, y - 14f, namePaint)
    }
    if (sub.isNotBlank()) {
        y += subH
        val subPaint = fit(sub, 36f, contentW - 24f, gold, bold = false).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        }
        centred(canvas, ellipsize(sub, subPaint, contentW - 24f), y - 12f, subPaint)
    } else y += subH

    // ---- Gold price pill ----
    y += gapBeforePrice
    val priceText = rs(p.d("price"))
    val pp = fit(priceText, 60f, contentW - 180f, gold)
    val pillW = pp.measureText(priceText) + 140f
    val pill = RectF((width - pillW) / 2f, y, (width + pillW) / 2f, y + pricePillH)
    canvas.drawRoundRect(pill, pricePillH / 2f, pricePillH / 2f, fill(android.graphics.Color.rgb(6, 32, 92)))
    canvas.drawRoundRect(pill, pricePillH / 2f, pricePillH / 2f, stroke(gold, 4f))
    centred(canvas, priceText, pill.centerY() + 21f, pp)
    y += pricePillH + gapAfterPrice

    // ---- Feature row ----
    val features = listOf(
        "✓" to "100% Genuine", "★" to "Warranty",
        "➤" to "Island-wide Delivery", "●" to if (p.d("stock") > 0) "In Stock" else "Order Now"
    )
    val colW = contentW / features.size
    features.forEachIndexed { i, (icon, label) ->
        val cx = pad + colW * i + colW / 2f
        canvas.drawCircle(cx, y + 30f, 30f, stroke(gold, 3f))
        val ip = paint(30f, gold, bold = true)
        canvas.drawText(icon, cx - ip.measureText(icon) / 2f, y + 41f, ip)
        val lp = paint(24f, white, bold = true)
        wrap(label, lp, colW - 14f).take(2).forEachIndexed { li, line ->
            canvas.drawText(line, cx - lp.measureText(line) / 2f, y + 92f + li * 28f, lp)
        }
    }
    y += featuresH

    // ---- Variant rows (photo, name, price — full width, never clipped) ----
    variants.forEachIndexed { i, v ->
        val row = RectF(pad, y, width - pad, y + variantRowH)
        canvas.drawRoundRect(row, 26f, 26f, fill(white))
        val thumb = RectF(pad + 18f, y + 14f, pad + 18f + 132f, y + variantRowH - 14f)
        val photo = variantPhotos.getOrNull(i) ?: mainPhoto
        if (photo != null) drawContain(canvas, photo, thumb, 18f)
        else {
            canvas.drawRoundRect(thumb, 18f, 18f, fill(android.graphics.Color.rgb(232, 240, 252)))
            val np = paint(34f, goldDark, bold = true)
            val num = "%02d".format(i + 1)
            canvas.drawText(num, thumb.centerX() - np.measureText(num) / 2f, thumb.centerY() + 12f, np)
        }
        val vPrice = rs(v.d("price").takeIf { it > 0 } ?: v.d("selling_price"))
        val vpp = fit(vPrice, 36f, 300f, gold)
        val vPillW = vpp.measureText(vPrice) + 56f
        val vPill = RectF(row.right - 24f - vPillW, row.centerY() - 34f, row.right - 24f, row.centerY() + 34f)
        canvas.drawRoundRect(vPill, 34f, 34f, fill(navy))
        canvas.drawText(vPrice, vPill.centerX() - vpp.measureText(vPrice) / 2f, vPill.centerY() + 13f, vpp)
        val nameX = thumb.right + 26f
        val nameMaxW = vPill.left - 24f - nameX
        val vp = fit(v.s("variant_name") ?: "Variant", 38f, nameMaxW, ink)
        canvas.drawText(
            ellipsize(v.s("variant_name") ?: "Variant", vp, nameMaxW),
            nameX, row.centerY() + 13f, vp
        )
        y += variantRowH + if (i < variants.lastIndex) variantGap else 0f
    }

    // ---- Order bar + footer ----
    y += gapBeforeBar
    val bar = RectF(pad, y, width - pad, y + barH)
    canvas.drawRoundRect(bar, 34f, 34f, fill(android.graphics.Color.rgb(8, 52, 140)))
    canvas.drawRoundRect(bar, 34f, 34f, stroke(gold, 4f))
    val site = storeProductUrl(p).removePrefix("https://").removePrefix("http://")
        .substringBefore("/product/")
    canvas.drawText("Order now:", bar.left + 40f, bar.top + 50f, paint(30f, gold, italic = true))
    val sp = fit(site, 38f, 430f, white)
    canvas.drawText(ellipsize(site, sp, 430f), bar.left + 40f, bar.top + 98f, sp)
    canvas.drawCircle(bar.left + 528f, bar.centerY(), 34f, fill(android.graphics.Color.rgb(37, 211, 102)))
    val wa = paint(34f, white, bold = true)
    canvas.drawText("✆", bar.left + 528f - wa.measureText("✆") / 2f, bar.centerY() + 12f, wa)
    canvas.drawText("+94 75 456 7774", bar.left + 576f, bar.centerY() + 12f, paint(32f, white, bold = true))
    val shop = RectF(bar.right - 212f, bar.centerY() - 36f, bar.right - 28f, bar.centerY() + 36f)
    canvas.drawRoundRect(shop, 36f, 36f, fill(gold))
    canvas.drawText("SHOP NOW ›", shop.left + 28f, shop.centerY() + 11f, paint(28f, ink, bold = true))
    y += barH
    val footer = "•  100% Genuine Product  •  Island-wide Delivery  •  Warranty Available  •"
    val fp = fit(footer, 27f, contentW, lightBlue, bold = false)
    centred(canvas, footer, y + 40f, fp)
    return bitmap
}

fun shareProductOnWhatsApp(context: Context, p: JSONObject) {
    CoroutineScope(Dispatchers.IO).launch {
        try {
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
            val card = renderProductShareCard(p, mainPhoto, variantPhotos, logo)
            val dir = File(context.cacheDir, "images").apply { mkdirs() }
            val file = File(dir, "product-${p.i("id")}-share.png")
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

@Composable
fun ProductWhatsAppShareButton(p: JSONObject) {
    val context = LocalContext.current
    Button(
            onClick = { shareProductOnWhatsApp(context, p) },
            modifier = Modifier.fillMaxWidth().height(58.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White)
        ) {
            Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Share on WhatsApp", fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                Text("Send product details to customer", fontSize = 11.sp, maxLines = 1)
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
