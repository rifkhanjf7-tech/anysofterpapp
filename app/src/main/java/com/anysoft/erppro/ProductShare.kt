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
    return "https://store.anysoft.lk/product/$slugBase-${p.i("id")}"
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
 * Beautiful WhatsApp share template card: navy header + logo, main photo,
 * product name/price, variant photos + prices, store link and CTA.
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
    val variants = p.arr("variants")
    val navy = android.graphics.Color.rgb(6, 42, 110)
    val navy2 = android.graphics.Color.rgb(10, 92, 210)
    val blue = android.graphics.Color.rgb(11, 87, 208)
    val ink = android.graphics.Color.rgb(16, 28, 52)
    val grey = android.graphics.Color.rgb(95, 107, 122)
    val lightBg = android.graphics.Color.rgb(238, 244, 252)
    val green = android.graphics.Color.rgb(22, 140, 74)
    val gold = android.graphics.Color.rgb(245, 166, 35)
    val white = android.graphics.Color.WHITE

    fun paint(size: Float, color: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color
        typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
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

    val nameLines = wrap(p.s("name") ?: "-", paint(46f, ink, true), contentW)
    val variantRows = variants.take(6)
    var height = 150f + 560f + 36f + nameLines.size * 56f + 70f
    if (variantRows.isNotEmpty()) height += 54f + variantRows.size * 118f + 20f
    height += 190f
    val bitmap = Bitmap.createBitmap(width, height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(white)

    // Header
    canvas.drawRect(0f, 0f, width.toFloat(), 150f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, width.toFloat(), 150f, navy, navy2, Shader.TileMode.CLAMP)
    })
    canvas.drawRect(0f, 150f, width.toFloat(), 158f, fill(gold))
    val logoRect = RectF(margin, 28f, margin + 94f, 122f)
    canvas.drawRoundRect(logoRect, 18f, 18f, fill(white))
    if (logo != null) drawCover(canvas, logo, RectF(logoRect.left + 4f, logoRect.top + 4f, logoRect.right - 4f, logoRect.bottom - 4f), 15f)
    canvas.drawText("ANYSOFT STORE", margin + 120f, 82f, paint(40f, white, true))
    canvas.drawText("Quality products • Best prices • Islandwide delivery", margin + 120f, 122f, paint(26f, android.graphics.Color.rgb(207, 226, 252)))

    // Main photo
    var y = 158f
    val photoRect = RectF(margin, y + 28f, width - margin, y + 28f + 532f)
    canvas.drawRoundRect(photoRect, 26f, 26f, fill(lightBg))
    if (mainPhoto != null) drawCover(canvas, mainPhoto, photoRect, 26f)
    else canvas.drawText("No photo", width / 2f - 70f, photoRect.centerY(), paint(34f, grey, true))
    val stock = p.d("stock")
    val badgeText = if (stock > 0) "✓ In Stock • ${qty(stock)} units" else "Out of Stock"
    val bp = paint(27f, if (stock > 0) green else android.graphics.Color.rgb(217, 48, 37), true)
    val bw = bp.measureText(badgeText) + 44f
    val badge = RectF(width - margin - bw - 18f, photoRect.top + 18f, width - margin - 18f, photoRect.top + 76f)
    canvas.drawRoundRect(badge, 29f, 29f, fill(white))
    canvas.drawText(badgeText, badge.left + 22f, badge.top + 39f, bp)
    y = photoRect.bottom + 36f

    nameLines.forEach { line -> y += 56f; canvas.drawText(line, margin, y - 10f, paint(46f, ink, true)) }
    y += 66f
    val priceText = rs(p.d("price"))
    canvas.drawText(priceText, margin, y, paint(52f, blue, true))
    if (p.d("web_discount_price") > 0 && p.d("web_discount_price") < p.d("price")) {
        val old = rs(p.d("web_discount_price"))
        val op = paint(30f, grey)
        val ox = margin + paint(52f, blue, true).measureText(priceText) + 24f
        canvas.drawText(old, ox, y, op)
        canvas.drawLine(ox, y - 10f, ox + op.measureText(old), y - 10f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = grey; strokeWidth = 3f })
    }
    val meta = listOfNotNull(p.s("category_name"), p.s("brand_name"), p.s("sku")?.let { "SKU $it" })
        .joinToString("  •  ")
    if (meta.isNotBlank()) canvas.drawText(meta, margin, y + 44f, paint(27f, grey))
    y += 70f

    if (variantRows.isNotEmpty()) {
        y += 54f
        canvas.drawText("Available Variants", margin, y - 12f, paint(34f, ink, true))
        variantRows.forEachIndexed { i, v ->
            val top = y + 14f
            canvas.drawRoundRect(RectF(margin, top, width - margin, top + 104f), 18f, 18f, fill(lightBg))
            val thumb = RectF(margin + 14f, top + 12f, margin + 94f, top + 92f)
            canvas.drawRoundRect(thumb, 14f, 14f, fill(white))
            variantPhotos.getOrNull(i)?.let { drawCover(canvas, it, thumb, 14f) }
            canvas.drawText(v.s("variant_name") ?: "Variant", margin + 116f, top + 46f, paint(31f, ink, true))
            canvas.drawText(
                if (v.d("stock") > 0) "In stock: ${qty(v.d("stock"))}" else "Out of stock",
                margin + 116f, top + 84f, paint(26f, grey)
            )
            val vp = paint(34f, blue, true)
            val vt = rs(v.d("price").takeIf { it > 0 } ?: v.d("selling_price"))
            canvas.drawText(vt, width - margin - 24f - vp.measureText(vt), top + 64f, vp)
            y = top + 118f
        }
        y += 20f
    }

    // CTA + link
    val cta = RectF(margin, y + 18f, width - margin, y + 110f)
    canvas.drawRoundRect(cta, 20f, 20f, fill(android.graphics.Color.rgb(31, 168, 85)))
    val ctaText = "Order Now on WhatsApp  •  +94 75 456 7774"
    val cp = paint(34f, white, true)
    canvas.drawText(ctaText, (width - cp.measureText(ctaText)) / 2f, cta.centerY() + 12f, cp)
    val link = storeProductUrl(p).removePrefix("https://")
    val lp = paint(29f, blue, true)
    canvas.drawText(link, (width - lp.measureText(link)) / 2f, cta.bottom + 52f, lp)
    canvas.drawRect(0f, height - 10f, width.toFloat(), height, fill(gold))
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
            val logo = try {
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
