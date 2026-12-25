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
 * WhatsApp product share template, matching the approved sample: dark navy
 * + gold poster, logo header, genuine badge, big product photo, centred
 * name, gold price pill, feature row, variant cards with photos/prices,
 * order bar with website + WhatsApp number + SHOP NOW.
 */
fun renderProductShareCard(
    p: JSONObject,
    mainPhoto: Bitmap?,
    variantPhotos: List<Bitmap?>,
    logo: Bitmap?
): Bitmap {
    val width = 1080
    val margin = 56f
    val contentW = width - margin * 2
    val variants = p.arr("variants").take(4)
    val navy = android.graphics.Color.rgb(4, 24, 74)
    val navy2 = android.graphics.Color.rgb(8, 62, 160)
    val ink = android.graphics.Color.rgb(16, 28, 52)
    val grey = android.graphics.Color.rgb(95, 107, 122)
    val gold = android.graphics.Color.rgb(245, 180, 60)
    val goldDark = android.graphics.Color.rgb(214, 144, 20)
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
    fun centred(canvas: Canvas, text: String, y: Float, pt: Paint) {
        canvas.drawText(text, (width - pt.measureText(text)) / 2f, y, pt)
    }

    val namePaint = paint(58f, white, bold = true, italic = true)
    val nameLines = wrap(p.s("name") ?: "-", namePaint, contentW - 40f).take(2)
    val variantRows = (variants.size + 1) / 2
    var height = 170f + 600f + nameLines.size * 68f + 56f + 110f + 96f
    if (variants.isNotEmpty()) height += variantRows * 330f + 24f
    height += 150f + 64f
    val bitmap = Bitmap.createBitmap(width, height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawRect(0f, 0f, width.toFloat(), height, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, width.toFloat(), height, navy, navy2, Shader.TileMode.CLAMP)
    })
    // Gold swoosh arcs
    val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 4f
        color = android.graphics.Color.argb(170, 245, 180, 60)
    }
    canvas.drawArc(RectF(width - 560f, -260f, width + 220f, 420f), 90f, 150f, false, arc)
    canvas.drawArc(RectF(-420f, height - 620f, 360f, height + 180f), -70f, 140f, false, arc)
    canvas.drawCircle(width - 120f, 120f, 190f, fill(android.graphics.Color.argb(36, 90, 160, 255)))

    // Header: logo + Anysoft Technologies | Genuine badge
    val logoRect = RectF(margin, 36f, margin + 104f, 140f)
    if (logo != null) drawCover(canvas, logo, logoRect, 20f)
    val storeName = p.optJSONObject("store")?.s("store_name")?.takeIf { it.isNotBlank() }
        ?: Prefs.user()?.s("store_name")?.takeIf { it.isNotBlank() } ?: "Anysoft"
    val slogan = p.optJSONObject("store")?.s("site_tagline")?.takeIf { it.isNotBlank() }
        ?: Prefs.user()?.s("site_tagline")?.takeIf { it.isNotBlank() }
    var nameSize = 56f
    var namePaint2 = paint(nameSize, white, bold = true)
    while (nameSize > 30f && namePaint2.measureText(storeName) > 520f) {
        nameSize -= 4f; namePaint2 = paint(nameSize, white, bold = true)
    }
    if (slogan != null) {
        canvas.drawText(storeName, margin + 126f, 92f, namePaint2)
        canvas.drawText(slogan.uppercase(), margin + 128f, 132f, paint(25f, gold, bold = true))
    } else {
        // No slogan: store name single line, vertically centred, no blank space.
        canvas.drawText(storeName, margin + 126f, 112f, namePaint2)
    }
    val badge = RectF(width - margin - 268f, 44f, width - margin, 126f)
    canvas.drawRoundRect(badge, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3f; color = gold
    })
    canvas.drawText("✓ GENUINE", badge.left + 34f, 82f, paint(30f, white, bold = true))
    canvas.drawText("PRODUCTS", badge.left + 34f, 116f, paint(30f, white, bold = true))

    // Brand + main photo with glow ring
    var y = 170f
    p.s("brand_name")?.takeIf { it.isNotBlank() }?.let {
        canvas.drawText(it.uppercase(), margin + 30f, y + 54f, paint(34f, white, bold = true))
    }
    val photoRect = RectF(margin + 70f, y + 24f, width - margin - 70f, y + 24f + 552f)
    canvas.drawOval(
        RectF(photoRect.left + 60f, photoRect.bottom - 66f, photoRect.right - 60f, photoRect.bottom + 26f),
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 6f
            color = android.graphics.Color.argb(200, 245, 180, 60)
        }
    )
    if (mainPhoto != null) drawCover(canvas, mainPhoto, photoRect, 30f)
    else {
        canvas.drawRoundRect(photoRect, 30f, 30f, fill(android.graphics.Color.argb(50, 255, 255, 255)))
        centred(canvas, "No photo", photoRect.centerY(), paint(36f, lightBlue, bold = true))
    }
    y = photoRect.bottom + 30f

    nameLines.forEach { line -> y += 68f; centred(canvas, line, y - 12f, namePaint) }
    val sub = listOfNotNull(p.s("category_name"), p.s("brand_name")).joinToString("  •  ")
    if (sub.isNotBlank()) {
        y += 56f
        centred(canvas, sub, y - 10f, paint(36f, gold, italic = true))
    } else y += 20f

    // Gold price pill
    y += 24f
    val priceText = rs(p.d("price"))
    val pp = paint(62f, gold, bold = true)
    val pillW = pp.measureText(priceText) + 130f
    val pill = RectF((width - pillW) / 2f, y, (width + pillW) / 2f, y + 102f)
    canvas.drawRoundRect(pill, 51f, 51f, fill(android.graphics.Color.rgb(6, 32, 92)))
    canvas.drawRoundRect(pill, 51f, 51f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 4f; color = gold
    })
    centred(canvas, priceText, pill.centerY() + 22f, pp)
    y = pill.bottom + 28f

    // Feature row
    val features = listOf(
        "✓" to "100% Genuine", "🛡" to "Warranty",
        "🚚" to "Island-wide Delivery", "●" to if (p.d("stock") > 0) "In Stock" else "Order Now"
    )
    val colW = contentW / features.size
    features.forEachIndexed { i, (icon, label) ->
        val cx = margin + colW * i + colW / 2f
        canvas.drawCircle(cx, y + 30f, 30f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 3f; color = gold
        })
        val ip = paint(30f, gold, bold = true)
        canvas.drawText(icon, cx - ip.measureText(icon) / 2f, y + 41f, ip)
        val lp = paint(24f, white, bold = true)
        wrap(label, lp, colW - 16f).take(2).forEachIndexed { li, line ->
            canvas.drawText(line, cx - lp.measureText(line) / 2f, y + 92f + li * 28f, lp)
        }
    }
    y += 150f

    // Variant cards (2 per row)
    if (variants.isNotEmpty()) {
        val gap = 24f
        val cardW = (contentW - gap) / 2f
        variants.forEachIndexed { i, v ->
            val col = i % 2
            val row = i / 2
            val left = margin + col * (cardW + gap)
            val top = y + row * 330f
            val card = RectF(left, top, left + cardW, top + 306f)
            canvas.drawRoundRect(card, 24f, 24f, fill(white))
            canvas.drawText("%02d".format(i + 1), left + 22f, top + 42f, paint(28f, goldDark, bold = true))
            val imgRect = RectF(left + 56f, top + 22f, left + cardW - 56f, top + 182f)
            variantPhotos.getOrNull(i)?.let { drawCover(canvas, it, imgRect, 16f) }
                ?: mainPhoto?.let { drawCover(canvas, it, imgRect, 16f) }
            val vName = v.s("variant_name") ?: "Variant"
            val vp = paint(30f, ink, bold = true)
            val vLines = wrap(vName, vp, cardW - 36f).take(1)
            canvas.drawText(vLines[0], left + (cardW - vp.measureText(vLines[0])) / 2f, top + 222f, vp)
            val vPrice = rs(v.d("price").takeIf { it > 0 } ?: v.d("selling_price"))
            val vpp = paint(32f, gold, bold = true)
            val vPillW = vpp.measureText(vPrice) + 64f
            val vPill = RectF(left + (cardW - vPillW) / 2f, top + 238f, left + (cardW + vPillW) / 2f, top + 292f)
            canvas.drawRoundRect(vPill, 27f, 27f, fill(navy))
            canvas.drawText(vPrice, left + (cardW - vpp.measureText(vPrice)) / 2f, vPill.centerY() + 11f, vpp)
        }
        y += variantRows * 330f + 24f
    }

    // Order bar
    val bar = RectF(margin - 14f, y + 10f, width - margin + 14f, y + 126f)
    canvas.drawRoundRect(bar, 58f, 58f, fill(android.graphics.Color.rgb(8, 52, 140)))
    canvas.drawRoundRect(bar, 58f, 58f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 4f; color = gold
    })
    val site = storeProductUrl(p).removePrefix("https://").removePrefix("http://")
        .substringBefore("/product/")
    canvas.drawText("Order now:", bar.left + 44f, bar.top + 48f, paint(30f, gold, italic = true))
    val sitePaint = paint(38f, white, bold = true)
    var siteSize = 38f
    var sp = sitePaint
    while (siteSize > 22f && sp.measureText(site) > 400f) { siteSize -= 2f; sp = paint(siteSize, white, bold = true) }
    canvas.drawText(site, bar.left + 44f, bar.top + 96f, sp)
    canvas.drawCircle(bar.left + 500f, bar.centerY(), 34f, fill(android.graphics.Color.rgb(37, 211, 102)))
    val wa = paint(34f, white, bold = true)
    canvas.drawText("✆", bar.left + 500f - wa.measureText("✆") / 2f, bar.centerY() + 12f, wa)
    canvas.drawText("+94 75 456 7774", bar.left + 544f, bar.centerY() + 12f, paint(31f, white, bold = true))
    val shop = RectF(bar.right - 196f, bar.centerY() - 34f, bar.right - 26f, bar.centerY() + 34f)
    canvas.drawRoundRect(shop, 34f, 34f, fill(gold))
    canvas.drawText("SHOP NOW ›", shop.left + 26f, shop.centerY() + 11f, paint(28f, ink, bold = true))
    y = bar.bottom + 18f
    centred(
        canvas, "• 100% Genuine Product  •  Island-wide Delivery  •  Warranty Available •",
        y + 36f, paint(26f, lightBlue)
    )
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
fun ProductWhatsAppShare(p: JSONObject) {
    val context = LocalContext.current
    val variants = p.arr("variants")
    Column {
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
        Spacer(Modifier.height(12.dp))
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
