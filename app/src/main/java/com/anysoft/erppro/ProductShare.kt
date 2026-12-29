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


/**
 * WhatsApp share templates v3.9: 20+ genuinely different layouts
 * (photo shape/position, header, price badge, variant style, feature
 * style, footer all vary), each with multiple colour variants and
 * editable card details. Rendered on demand; thumbnails render at
 * 1/3 scale.
 */
enum class ShareLayout { Classic, PhotoFirst, SplitLeft, SplitRight, CirclePhoto, ArchPhoto, Polaroid, Minimal, BoldType, Magazine }
enum class ShareHeader { Standard, Centered, TopBar, Minimal }
enum class SharePriceStyle { Pill, CircleBadge, Ribbon, BigText, Tag }
enum class ShareVariantStyle { Rows, Chips, Table, List }
enum class ShareFeatureStyle { IconRow, Checklist, Strip, None }
enum class ShareFooterStyle { OrderBar, Centered, SplitBar }

enum class ShareTemplate(
    val label: String,
    val layout: ShareLayout,
    val header: ShareHeader,
    val priceStyle: SharePriceStyle,
    val variantStyle: ShareVariantStyle,
    val featureStyle: ShareFeatureStyle,
    val footerStyle: ShareFooterStyle,
    val defaultColour: Int
) {
    PremiumBlue("Premium Blue", ShareLayout.Classic, ShareHeader.Standard, SharePriceStyle.Pill, ShareVariantStyle.Rows, ShareFeatureStyle.IconRow, ShareFooterStyle.OrderBar, 0),
    CleanWhite("Clean White", ShareLayout.Classic, ShareHeader.Minimal, SharePriceStyle.BigText, ShareVariantStyle.Table, ShareFeatureStyle.Strip, ShareFooterStyle.Centered, 8),
    DarkLuxury("Dark Luxury", ShareLayout.ArchPhoto, ShareHeader.Centered, SharePriceStyle.CircleBadge, ShareVariantStyle.List, ShareFeatureStyle.None, ShareFooterStyle.Centered, 7),
    GreenOffer("Green Offer", ShareLayout.PhotoFirst, ShareHeader.TopBar, SharePriceStyle.Ribbon, ShareVariantStyle.Chips, ShareFeatureStyle.Strip, ShareFooterStyle.OrderBar, 1),
    SplitShowcase("Split Showcase", ShareLayout.SplitLeft, ShareHeader.Standard, SharePriceStyle.Tag, ShareVariantStyle.Rows, ShareFeatureStyle.Checklist, ShareFooterStyle.SplitBar, 3),
    SplitMirror("Split Mirror", ShareLayout.SplitRight, ShareHeader.Minimal, SharePriceStyle.Pill, ShareVariantStyle.Chips, ShareFeatureStyle.IconRow, ShareFooterStyle.OrderBar, 5),
    CircleSpotlight("Circle Spotlight", ShareLayout.CirclePhoto, ShareHeader.Centered, SharePriceStyle.CircleBadge, ShareVariantStyle.Chips, ShareFeatureStyle.IconRow, ShareFooterStyle.Centered, 6),
    PolaroidPost("Polaroid Post", ShareLayout.Polaroid, ShareHeader.Minimal, SharePriceStyle.Tag, ShareVariantStyle.List, ShareFeatureStyle.None, ShareFooterStyle.Centered, 4),
    MinimalMono("Minimal Mono", ShareLayout.Minimal, ShareHeader.Minimal, SharePriceStyle.BigText, ShareVariantStyle.Table, ShareFeatureStyle.None, ShareFooterStyle.SplitBar, 7),
    BoldPoster("Bold Poster", ShareLayout.BoldType, ShareHeader.TopBar, SharePriceStyle.Ribbon, ShareVariantStyle.Rows, ShareFeatureStyle.Strip, ShareFooterStyle.OrderBar, 2),
    MagazineCover("Magazine Cover", ShareLayout.Magazine, ShareHeader.Centered, SharePriceStyle.Tag, ShareVariantStyle.List, ShareFeatureStyle.Checklist, ShareFooterStyle.Centered, 6),
    ArchBoutique("Arch Boutique", ShareLayout.ArchPhoto, ShareHeader.Standard, SharePriceStyle.Pill, ShareVariantStyle.Rows, ShareFeatureStyle.IconRow, ShareFooterStyle.OrderBar, 6),
    FullBleedSale("Full-Bleed Sale", ShareLayout.PhotoFirst, ShareHeader.Minimal, SharePriceStyle.CircleBadge, ShareVariantStyle.Rows, ShareFeatureStyle.IconRow, ShareFooterStyle.SplitBar, 2),
    CatalogueGrid("Catalogue", ShareLayout.Classic, ShareHeader.TopBar, SharePriceStyle.BigText, ShareVariantStyle.Table, ShareFeatureStyle.Checklist, ShareFooterStyle.SplitBar, 5),
    OfferRibbon("Offer Ribbon", ShareLayout.Classic, ShareHeader.Standard, SharePriceStyle.Ribbon, ShareVariantStyle.Chips, ShareFeatureStyle.Strip, ShareFooterStyle.OrderBar, 4),
    PriceTag("Price Tag", ShareLayout.SplitLeft, ShareHeader.Centered, SharePriceStyle.Tag, ShareVariantStyle.Table, ShareFeatureStyle.None, ShareFooterStyle.Centered, 1),
    ElegantList("Elegant List", ShareLayout.Minimal, ShareHeader.Centered, SharePriceStyle.Pill, ShareVariantStyle.List, ShareFeatureStyle.Checklist, ShareFooterStyle.Centered, 3),
    NeonNight("Neon Night", ShareLayout.BoldType, ShareHeader.Minimal, SharePriceStyle.CircleBadge, ShareVariantStyle.Chips, ShareFeatureStyle.IconRow, ShareFooterStyle.OrderBar, 3),
    FreshMarket("Fresh Market", ShareLayout.CirclePhoto, ShareHeader.Standard, SharePriceStyle.Ribbon, ShareVariantStyle.Rows, ShareFeatureStyle.Checklist, ShareFooterStyle.SplitBar, 1),
    RoyalFrame("Royal Frame", ShareLayout.Polaroid, ShareHeader.Centered, SharePriceStyle.Pill, ShareVariantStyle.Rows, ShareFeatureStyle.IconRow, ShareFooterStyle.OrderBar, 7),
    SkyCatalogue("Sky Catalogue", ShareLayout.SplitRight, ShareHeader.TopBar, SharePriceStyle.BigText, ShareVariantStyle.Rows, ShareFeatureStyle.Strip, ShareFooterStyle.Centered, 8),
    SunsetPromo("Sunset Promo", ShareLayout.PhotoFirst, ShareHeader.Centered, SharePriceStyle.Tag, ShareVariantStyle.List, ShareFeatureStyle.IconRow, ShareFooterStyle.OrderBar, 4)
}

/** Colour variants available under every template. */
data class ShareColour(val label: String, val dark: Int, val mid: Int, val accent: Int, val light: Boolean = false)

val shareColours: List<ShareColour> = run {
    fun rgb(r: Int, g: Int, b: Int) = android.graphics.Color.rgb(r, g, b)
    listOf(
        ShareColour("Navy Gold", rgb(4, 24, 74), rgb(8, 62, 160), rgb(245, 180, 60)),
        ShareColour("Emerald", rgb(5, 52, 32), rgb(13, 122, 62), rgb(255, 210, 63)),
        ShareColour("Crimson", rgb(80, 6, 20), rgb(180, 18, 44), rgb(255, 205, 84)),
        ShareColour("Violet", rgb(38, 10, 84), rgb(104, 44, 196), rgb(255, 190, 80)),
        ShareColour("Sunset", rgb(92, 32, 4), rgb(224, 100, 20), rgb(255, 226, 130)),
        ShareColour("Teal", rgb(4, 52, 60), rgb(8, 128, 140), rgb(140, 240, 220)),
        ShareColour("Rose", rgb(84, 10, 44), rgb(190, 36, 104), rgb(255, 205, 220)),
        ShareColour("Black Gold", rgb(8, 8, 14), rgb(34, 34, 48), rgb(245, 180, 60)),
        ShareColour("White Blue", rgb(255, 255, 255), rgb(232, 241, 255), rgb(11, 99, 229), light = true),
        ShareColour("White Green", rgb(255, 255, 255), rgb(232, 250, 238), rgb(13, 140, 70), light = true)
    )
}

/** Editable card details; null/blank = product/store data. */
data class ShareEdits(
    val title: String = "",
    val priceText: String = "",
    val badgeText: String = "",
    val features: String = "",
    val phone: String = "",
    val website: String = "",
    val slogan: String = ""
)

private data class SharePalette(
    val bgTop: Int, val bgBottom: Int, val accent: Int,
    val title: Int, val sub: Int, val muted: Int,
    val panel: Int, val panelText: Int, val light: Boolean
)

private fun sharePalette(colour: ShareColour): SharePalette {
    val white = android.graphics.Color.WHITE
    val ink = android.graphics.Color.rgb(16, 28, 52)
    return if (colour.light) SharePalette(
        colour.dark, colour.mid, colour.accent, ink, colour.accent,
        android.graphics.Color.rgb(90, 110, 140), white, ink, true
    ) else SharePalette(
        colour.dark, colour.mid, colour.accent, white, colour.accent,
        android.graphics.Color.argb(220, 255, 255, 255),
        android.graphics.Color.argb(46, 255, 255, 255), white, false
    )
}

fun renderProductShareCard(
    p: JSONObject,
    mainPhoto: Bitmap?,
    variantPhotos: List<Bitmap?>,
    logo: Bitmap?,
    template: ShareTemplate = ShareTemplate.PremiumBlue,
    colourIndex: Int = template.defaultColour,
    edits: ShareEdits = ShareEdits(),
    scale: Float = 1f
): Bitmap {
    val colour = shareColours[colourIndex.coerceIn(0, shareColours.lastIndex)]
    val pal = sharePalette(colour)
    val width = 1080
    val pad = 64f
    val contentW = width - pad * 2
    val variants = p.arr("variants").take(4)
    val white = android.graphics.Color.WHITE
    val ink = android.graphics.Color.rgb(16, 28, 52)

    fun paint(size: Float, color: Int, bold: Boolean = false, italic: Boolean = false) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color
            typeface = Typeface.create(Typeface.DEFAULT,
                when { bold && italic -> Typeface.BOLD_ITALIC; bold -> Typeface.BOLD; italic -> Typeface.ITALIC; else -> Typeface.NORMAL })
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
    fun centred(canvas: Canvas, text: String, y: Float, pt: Paint, cx: Float = width / 2f) {
        canvas.drawText(text, cx - pt.measureText(text) / 2f, y, pt)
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
        val sc = minOf(box.width() / bmp.width, box.height() / bmp.height)
        val w = bmp.width * sc; val h = bmp.height * sc
        canvas.drawBitmap(bmp, null,
            RectF(box.centerX() - w / 2f, box.centerY() - h / 2f, box.centerX() + w / 2f, box.centerY() + h / 2f),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
    }
    fun drawPhoto(canvas: Canvas, dst: RectF, radius: Float) {
        if (mainPhoto != null) drawContain(canvas, mainPhoto, dst, radius)
        else {
            canvas.drawRoundRect(dst, radius, radius, fill(pal.panel))
            centred(canvas, "No photo", dst.centerY() + 12f,
                paint(36f, pal.muted, bold = true), dst.centerX())
        }
        canvas.drawRoundRect(dst, radius, radius, stroke(pal.accent, 3f))
    }

    val storeName = p.optJSONObject("store")?.s("store_name")?.takeIf { it.isNotBlank() }
        ?: Prefs.user()?.s("store_name")?.takeIf { it.isNotBlank() } ?: "Anysoft"
    val slogan = edits.slogan.ifBlank {
        p.optJSONObject("store")?.s("site_tagline")?.takeIf { it.isNotBlank() }
            ?: Prefs.user()?.s("site_tagline")?.takeIf { it.isNotBlank() } ?: ""
    }
    val title = edits.title.ifBlank { p.s("name") ?: "-" }
    val priceText = edits.priceText.ifBlank { rs(p.d("price")) }
    val badgeText = edits.badgeText.ifBlank { "✓ GENUINE" }
    val phone = edits.phone.ifBlank { "+94 75 456 7774" }
    val site = edits.website.ifBlank {
        storeProductUrl(p).removePrefix("https://").removePrefix("http://").substringBefore("/product/")
    }
    val featureLabels = edits.features.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        .ifEmpty {
            listOf("100% Genuine", "Warranty", "Island-wide Delivery",
                if (p.d("stock") > 0) "In Stock" else "Order Now")
        }.take(4)
    val sub = listOfNotNull(p.s("category_name"), p.s("brand_name"))
        .filter { it.isNotBlank() }.joinToString("  •  ")

    val isSplit = template.layout in listOf(ShareLayout.SplitLeft, ShareLayout.SplitRight)
    val headerH = when (template.header) {
        ShareHeader.TopBar -> 104f
        ShareHeader.Minimal -> 84f
        else -> if (slogan.isNotBlank()) 132f else 104f
    }
    val titleSize = if (template.layout == ShareLayout.BoldType) 76f else 54f
    val titlePaint = paint(titleSize, pal.title, bold = true)
    val titleMaxW = if (isSplit) contentW * 0.52f else contentW - 24f
    val titleLines = wrap(title, titlePaint, titleMaxW).take(3)
    val titleLineH = titleSize + 10f
    val photoH = when (template.layout) {
        ShareLayout.PhotoFirst -> 520f
        ShareLayout.CirclePhoto -> 500f
        ShareLayout.ArchPhoto -> 540f
        ShareLayout.Polaroid -> 560f
        ShareLayout.Minimal -> 340f
        else -> 440f
    }
    val mainH = if (isSplit) maxOf(photoH, titleLines.size * titleLineH + 260f)
        else photoH + 36f + titleLines.size * titleLineH + (if (sub.isNotBlank()) 44f else 8f)
    val priceH = when (template.priceStyle) {
        SharePriceStyle.CircleBadge -> 40f // badge overlaps photo
        SharePriceStyle.Ribbon -> 104f
        SharePriceStyle.BigText -> 96f
        else -> 116f
    }
    val featuresH = when (template.featureStyle) {
        ShareFeatureStyle.None -> 0f
        ShareFeatureStyle.Checklist -> 44f + featureLabels.size * 48f
        ShareFeatureStyle.Strip -> 84f
        ShareFeatureStyle.IconRow -> 150f
    }
    val variantH = when {
        variants.isEmpty() -> 0f
        template.variantStyle == ShareVariantStyle.Rows -> 46f + variants.size * 126f
        template.variantStyle == ShareVariantStyle.Chips -> 46f + ((variants.size + 1) / 2) * 96f
        template.variantStyle == ShareVariantStyle.Table -> 46f + variants.size * 72f
        else -> 46f + variants.size * 64f
    }
    val footerH = when (template.footerStyle) {
        ShareFooterStyle.Centered -> 150f
        else -> 154f
    }
    val height = (pad + headerH + 28f + mainH + priceH + featuresH +
        variantH + footerH + pad).toInt()

    val bitmap = Bitmap.createBitmap(
        (width * scale).toInt().coerceAtLeast(1),
        (height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888
    )
    val canvas = Canvas(bitmap)
    canvas.scale(scale, scale)
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
            pal.bgTop, pal.bgBottom, Shader.TileMode.CLAMP)
    })
    // Decorative corner circles (all layouts, subtle)
    canvas.drawCircle(width - 40f, 60f, 190f, fill(android.graphics.Color.argb(28, 255, 255, 255)))
    canvas.drawCircle(30f, height - 120f, 150f, fill(android.graphics.Color.argb(22, 255, 255, 255)))

    var y = pad
    // ---------- Header ----------
    when (template.header) {
        ShareHeader.TopBar -> {
            canvas.drawRect(0f, 0f, width.toFloat(), pad + headerH - 20f, fill(pal.accent))
            val sp = fit(storeName.uppercase(), 44f, contentW - 220f,
                if (pal.light) white else ink)
            canvas.drawText(ellipsize(storeName.uppercase(), sp, contentW - 220f), pad, y + 62f, sp)
            val bp = paint(28f, if (pal.light) white else ink, bold = true)
            canvas.drawText(badgeText, width - pad - bp.measureText(badgeText), y + 62f, bp)
            if (slogan.isNotBlank()) canvas.drawText(
                ellipsize(slogan.uppercase(), paint(24f, pal.title, bold = true), contentW),
                pad, y + headerH + 6f, paint(24f, pal.title, bold = true))
        }
        ShareHeader.Centered -> {
            val logoRect = RectF(width / 2f - 46f, y, width / 2f + 46f, y + 92f)
            if (logo != null) drawContain(canvas, logo, logoRect, 20f)
            val sp = fit(storeName, 46f, contentW - 40f, pal.title)
            centred(canvas, ellipsize(storeName, sp, contentW - 40f), y + headerH - 6f, sp)
        }
        ShareHeader.Minimal -> {
            val sp = fit(storeName, 38f, contentW - 260f, pal.title)
            canvas.drawText(ellipsize(storeName, sp, contentW - 260f), pad, y + 52f, sp)
            val bp = paint(26f, pal.accent, bold = true)
            canvas.drawText(badgeText, width - pad - bp.measureText(badgeText), y + 52f, bp)
            canvas.drawRect(pad, y + 70f, width - pad, y + 73f, fill(pal.accent))
        }
        ShareHeader.Standard -> {
            val logoRect = RectF(pad, y + 4f, pad + 96f, y + 100f)
            if (logo != null) drawContain(canvas, logo, logoRect, 20f)
            else {
                canvas.drawRoundRect(logoRect, 20f, 20f, fill(pal.panel))
                canvas.drawRoundRect(logoRect, 20f, 20f, stroke(pal.accent, 3f))
                val ap = paint(48f, pal.accent, bold = true)
                canvas.drawText("A", logoRect.centerX() - ap.measureText("A") / 2f,
                    logoRect.centerY() + 17f, ap)
            }
            val textX = pad + 120f
            val textMaxW = width - pad - 230f - textX
            val sp = fit(storeName, 50f, textMaxW, pal.title)
            canvas.drawText(ellipsize(storeName, sp, textMaxW), textX,
                y + if (slogan.isNotBlank()) 54f else 68f, sp)
            if (slogan.isNotBlank()) {
                val sl = paint(24f, pal.accent, bold = true)
                canvas.drawText(ellipsize(slogan.uppercase(), sl, textMaxW), textX + 2f, y + 94f, sl)
            }
            val badge = RectF(width - pad - 210f, y + 12f, width - pad, y + 92f)
            canvas.drawRoundRect(badge, 20f, 20f, stroke(pal.accent, 3f))
            val bp = fit(badgeText, 27f, 180f, pal.title)
            centred(canvas, ellipsize(badgeText, bp, 180f), badge.centerY() + 10f, bp, badge.centerX())
        }
    }
    y += headerH + 28f
    val mainTop = y

    fun drawTitleBlock(x: Float, top: Float, maxW: Float, alignCenter: Boolean): Float {
        var ty = top
        val lines = wrap(title, titlePaint, maxW).take(3)
        lines.forEach { line ->
            ty += titleLineH
            if (alignCenter) centred(canvas, line, ty - 12f, titlePaint)
            else canvas.drawText(line, x, ty - 12f, titlePaint)
        }
        if (sub.isNotBlank()) {
            ty += 44f
            val subText = sub.uppercase()
            val subPaint = fit(subText, 27f, maxW, pal.sub)
            if (alignCenter) centred(canvas, ellipsize(subText, subPaint, maxW), ty - 8f, subPaint)
            else canvas.drawText(ellipsize(subText, subPaint, maxW), x, ty - 8f, subPaint)
        }
        return ty
    }
    fun drawBrandChip(photoRect: RectF) {
        p.s("brand_name")?.takeIf { it.isNotBlank() }?.let { brand ->
            val bp = paint(27f, ink, bold = true)
            val label = brand.uppercase()
            val chipW = minOf(bp.measureText(label) + 44f, photoRect.width() - 40f)
            val chip = RectF(photoRect.left + 22f, photoRect.top + 22f,
                photoRect.left + 22f + chipW, photoRect.top + 76f)
            canvas.drawRoundRect(chip, 27f, 27f, fill(white))
            canvas.drawText(ellipsize(label, bp, chipW - 40f), chip.left + 22f, chip.centerY() + 10f, bp)
        }
    }
    fun drawPriceBadge(photoRect: RectF) {
        if (template.priceStyle != SharePriceStyle.CircleBadge) return
        val cx = photoRect.right - 96f; val cy = photoRect.bottom - 40f
        canvas.drawCircle(cx, cy, 104f, fill(pal.accent))
        canvas.drawCircle(cx, cy, 104f, stroke(white, 5f))
        val pp = fit(priceText, 40f, 176f, if (pal.light) white else ink)
        centred(canvas, ellipsize(priceText, pp, 176f), cy + 8f, pp, cx)
        centred(canvas, "ONLY", cy - 38f, paint(24f, if (pal.light) white else ink, bold = true), cx)
    }

    // ---------- Main photo + title ----------
    when (template.layout) {
        ShareLayout.SplitLeft, ShareLayout.SplitRight -> {
            val photoW = contentW * 0.44f
            val photoRect = if (template.layout == ShareLayout.SplitLeft)
                RectF(pad, y, pad + photoW, y + photoH)
            else RectF(width - pad - photoW, y, width - pad, y + photoH)
            drawPhoto(canvas, photoRect, 30f)
            drawBrandChip(photoRect); drawPriceBadge(photoRect)
            val textX = if (template.layout == ShareLayout.SplitLeft)
                photoRect.right + 36f else pad
            drawTitleBlock(textX, y + 10f, contentW - photoW - 36f, alignCenter = false)
        }
        ShareLayout.Magazine, ShareLayout.BoldType -> {
            var ty = drawTitleBlock(pad, y, contentW - 24f,
                alignCenter = template.layout == ShareLayout.Magazine)
            ty += 26f
            val photoRect = RectF(pad, ty, width - pad, ty + photoH - 120f)
            drawPhoto(canvas, photoRect, if (template.layout == ShareLayout.Magazine) 8f else 30f)
            drawBrandChip(photoRect); drawPriceBadge(photoRect)
        }
        ShareLayout.CirclePhoto -> {
            val d = photoH - 30f
            val rect = RectF(width / 2f - d / 2f, y, width / 2f + d / 2f, y + d)
            canvas.save()
            val path = android.graphics.Path().apply {
                addCircle(rect.centerX(), rect.centerY(), d / 2f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(path)
            canvas.drawRect(rect, fill(white))
            if (mainPhoto != null) {
                val sc = minOf(rect.width() / mainPhoto.width, rect.height() / mainPhoto.height)
                val w = mainPhoto.width * sc; val h = mainPhoto.height * sc
                canvas.drawBitmap(mainPhoto, null,
                    RectF(rect.centerX() - w / 2f, rect.centerY() - h / 2f,
                        rect.centerX() + w / 2f, rect.centerY() + h / 2f),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            }
            canvas.restore()
            canvas.drawCircle(rect.centerX(), rect.centerY(), d / 2f, stroke(pal.accent, 6f))
            drawPriceBadge(rect)
            drawTitleBlock(pad, y + photoH + 8f, contentW - 24f, alignCenter = true)
        }
        ShareLayout.ArchPhoto -> {
            val w = contentW * 0.78f
            val rect = RectF(width / 2f - w / 2f, y, width / 2f + w / 2f, y + photoH)
            canvas.save()
            val path = android.graphics.Path().apply {
                moveTo(rect.left, rect.bottom)
                lineTo(rect.left, rect.top + w / 2f)
                arcTo(RectF(rect.left, rect.top, rect.right, rect.top + w), 180f, 180f)
                lineTo(rect.right, rect.bottom); close()
            }
            canvas.clipPath(path)
            canvas.drawRect(rect, fill(white))
            if (mainPhoto != null) {
                val sc = minOf(rect.width() / mainPhoto.width, rect.height() / mainPhoto.height)
                val iw = mainPhoto.width * sc; val ih = mainPhoto.height * sc
                canvas.drawBitmap(mainPhoto, null,
                    RectF(rect.centerX() - iw / 2f, rect.centerY() - ih / 2f,
                        rect.centerX() + iw / 2f, rect.centerY() + ih / 2f),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            }
            canvas.restore()
            canvas.drawPath(path, stroke(pal.accent, 5f))
            drawPriceBadge(rect)
            drawTitleBlock(pad, y + photoH + 8f, contentW - 24f, alignCenter = true)
        }
        ShareLayout.Polaroid -> {
            canvas.save()
            canvas.rotate(-2f, width / 2f, y + photoH / 2f)
            val frame = RectF(pad + 30f, y, width - pad - 30f, y + photoH)
            canvas.drawRoundRect(frame, 12f, 12f, fill(white))
            val inner = RectF(frame.left + 26f, frame.top + 26f, frame.right - 26f, frame.bottom - 96f)
            if (mainPhoto != null) drawContain(canvas, mainPhoto, inner, 6f)
            else canvas.drawRect(inner, fill(pal.panel))
            val cap = fit(title, 34f, frame.width() - 80f, ink)
            centred(canvas, ellipsize(title, cap, frame.width() - 80f),
                frame.bottom - 36f, cap)
            canvas.restore()
            drawTitleBlock(pad, y + photoH + 8f, contentW - 24f, alignCenter = true)
        }
        ShareLayout.PhotoFirst -> {
            val rect = RectF(0f, y - 28f, width.toFloat(), y - 28f + photoH)
            if (mainPhoto != null) drawCover(canvas, mainPhoto, rect)
            else canvas.drawRect(rect, fill(pal.panel))
            drawBrandChip(RectF(pad, rect.top, width - pad, rect.bottom))
            drawPriceBadge(RectF(pad, rect.top, width - pad, rect.bottom))
            drawTitleBlock(pad, y + photoH - 10f, contentW - 24f, alignCenter = true)
        }
        ShareLayout.Minimal -> {
            val rect = RectF(width - pad - 380f, y, width - pad, y + photoH)
            drawPhoto(canvas, rect, 18f)
            drawPriceBadge(rect)
            drawTitleBlock(pad, y + 20f, contentW - 420f, alignCenter = false)
        }
        ShareLayout.Classic -> {
            val rect = RectF(pad, y, width - pad, y + photoH)
            drawPhoto(canvas, rect, 32f)
            drawBrandChip(rect); drawPriceBadge(rect)
            drawTitleBlock(pad, y + photoH + 8f, contentW - 24f, alignCenter = true)
        }
    }
    y = mainTop + mainH

    // ---------- Price ----------
    when (template.priceStyle) {
        SharePriceStyle.CircleBadge -> y += priceH
        SharePriceStyle.Pill -> {
            val pp = fit(priceText, 58f, contentW - 200f, pal.light.let { if (it) white else ink })
            val pillW = pp.measureText(priceText) + 150f
            val pill = RectF((width - pillW) / 2f, y + 10f, (width + pillW) / 2f, y + 102f)
            canvas.drawRoundRect(pill, 46f, 46f, fill(pal.accent))
            centred(canvas, priceText, pill.centerY() + 20f, pp)
            y += priceH
        }
        SharePriceStyle.Ribbon -> {
            canvas.drawRect(0f, y + 8f, width.toFloat(), y + 96f, fill(pal.accent))
            val pp = fit("★  $priceText  ★", 54f, contentW, if (pal.light) white else ink)
            centred(canvas, "★  $priceText  ★", y + 70f, pp)
            y += priceH
        }
        SharePriceStyle.BigText -> {
            val pp = fit(priceText, 72f, contentW - 40f, pal.accent)
            canvas.drawText(priceText, pad, y + 78f, pp)
            canvas.drawRect(pad, y + 92f, pad + 180f, y + 98f, fill(pal.accent))
            y += priceH
        }
        SharePriceStyle.Tag -> {
            val pp = fit(priceText, 52f, 520f, if (pal.light) white else ink)
            val tagW = pp.measureText(priceText) + 150f
            val tag = RectF(pad, y + 12f, pad + tagW, y + 104f)
            val path = android.graphics.Path().apply {
                moveTo(tag.left, tag.top); lineTo(tag.right - 44f, tag.top)
                lineTo(tag.right, tag.centerY()); lineTo(tag.right - 44f, tag.bottom)
                lineTo(tag.left, tag.bottom); close()
            }
            canvas.drawPath(path, fill(pal.accent))
            canvas.drawCircle(tag.left + 36f, tag.centerY(), 13f, fill(pal.bgTop))
            canvas.drawText(priceText, tag.left + 70f, tag.centerY() + 18f, pp)
            y += priceH
        }
    }

    // ---------- Features ----------
    when (template.featureStyle) {
        ShareFeatureStyle.None -> {}
        ShareFeatureStyle.IconRow -> {
            canvas.drawRoundRect(RectF(pad, y, width - pad, y + featuresH), 26f, 26f, fill(pal.panel))
            val colW = contentW / featureLabels.size
            featureLabels.forEachIndexed { i, label ->
                val cx = pad + colW * i + colW / 2f
                canvas.drawCircle(cx, y + 40f, 29f, stroke(pal.accent, 3f))
                val ip = paint(30f, pal.accent, bold = true)
                canvas.drawText("✓", cx - ip.measureText("✓") / 2f, y + 51f, ip)
                val lp = paint(23f, pal.title, bold = true)
                wrap(label, lp, colW - 14f).take(2).forEachIndexed { li, line ->
                    canvas.drawText(line, cx - lp.measureText(line) / 2f, y + 102f + li * 30f, lp)
                }
            }
            y += featuresH
        }
        ShareFeatureStyle.Strip -> {
            canvas.drawRoundRect(RectF(pad, y + 6f, width - pad, y + 78f), 36f, 36f, stroke(pal.accent, 3f))
            val text = featureLabels.joinToString("   •   ")
            val fp = fit(text, 27f, contentW - 60f, pal.title)
            centred(canvas, ellipsize(text, fp, contentW - 60f), y + 51f, fp)
            y += featuresH
        }
        ShareFeatureStyle.Checklist -> {
            featureLabels.forEachIndexed { i, label ->
                val ly = y + 40f + i * 48f
                canvas.drawCircle(pad + 22f, ly - 10f, 18f, fill(pal.accent))
                val ip = paint(24f, if (pal.light) white else ink, bold = true)
                canvas.drawText("✓", pad + 22f - ip.measureText("✓") / 2f, ly - 2f, ip)
                val lp = fit(label, 30f, contentW - 90f, pal.title)
                canvas.drawText(ellipsize(label, lp, contentW - 90f), pad + 58f, ly, lp)
            }
            y += featuresH
        }
    }

    // ---------- Variants ----------
    if (variants.isNotEmpty()) {
        canvas.drawText("VARIANTS", pad + 4f, y + 32f, paint(26f, pal.accent, bold = true))
        y += 46f
        when (template.variantStyle) {
            ShareVariantStyle.Rows -> variants.forEachIndexed { i, v ->
                val row = RectF(pad, y, width - pad, y + 112f)
                canvas.drawRoundRect(row, 26f, 26f,
                    fill(if (pal.light) white else white))
                val thumb = RectF(pad + 18f, y + 14f, pad + 150f, y + 98f)
                val photo = variantPhotos.getOrNull(i) ?: mainPhoto
                if (photo != null) drawContain(canvas, photo, thumb, 18f)
                else canvas.drawRoundRect(thumb, 18f, 18f,
                    fill(android.graphics.Color.rgb(232, 240, 252)))
                val vPrice = rs(v.d("price").takeIf { it > 0 } ?: v.d("selling_price"))
                val vpp = fit(vPrice, 36f, 300f, pal.accent)
                val vPillW = vpp.measureText(vPrice) + 56f
                val vPill = RectF(row.right - 24f - vPillW, row.centerY() - 34f,
                    row.right - 24f, row.centerY() + 34f)
                canvas.drawRoundRect(vPill, 34f, 34f, fill(pal.bgTop))
                canvas.drawText(vPrice, vPill.centerX() - vpp.measureText(vPrice) / 2f,
                    vPill.centerY() + 13f, vpp)
                val nameX = thumb.right + 26f
                val nameMaxW = vPill.left - 24f - nameX
                val vp = fit(v.s("variant_name") ?: "Variant", 38f, nameMaxW, ink)
                canvas.drawText(ellipsize(v.s("variant_name") ?: "Variant", vp, nameMaxW),
                    nameX, row.centerY() + 13f, vp)
                y += 126f
            }
            ShareVariantStyle.Chips -> variants.chunked(2).forEach { rowVars ->
                rowVars.forEachIndexed { ci, v ->
                    val chipW = (contentW - 16f) / 2f
                    val chip = RectF(pad + ci * (chipW + 16f), y,
                        pad + ci * (chipW + 16f) + chipW, y + 82f)
                    canvas.drawRoundRect(chip, 41f, 41f, fill(pal.panel))
                    canvas.drawRoundRect(chip, 41f, 41f, stroke(pal.accent, 2f))
                    val vPrice = rs(v.d("price").takeIf { it > 0 } ?: v.d("selling_price"))
                    val label = "${v.s("variant_name") ?: "Variant"}  •  $vPrice"
                    val lp = fit(label, 29f, chipW - 44f, pal.title)
                    centred(canvas, ellipsize(label, lp, chipW - 44f),
                        chip.centerY() + 10f, lp, chip.centerX())
                }
                y += 96f
            }
            ShareVariantStyle.Table -> variants.forEach { v ->
                val vPrice = rs(v.d("price").takeIf { it > 0 } ?: v.d("selling_price"))
                val vp = fit(v.s("variant_name") ?: "Variant", 34f, contentW - 340f, pal.title)
                canvas.drawText(ellipsize(v.s("variant_name") ?: "Variant", vp, contentW - 340f),
                    pad + 8f, y + 46f, vp)
                val pp = fit(vPrice, 34f, 300f, pal.accent)
                canvas.drawText(vPrice, width - pad - 8f - pp.measureText(vPrice), y + 46f, pp)
                canvas.drawRect(pad, y + 62f, width - pad, y + 64f,
                    fill(android.graphics.Color.argb(90, 255, 255, 255)))
                y += 72f
            }
            ShareVariantStyle.List -> variants.forEach { v ->
                val vPrice = rs(v.d("price").takeIf { it > 0 } ?: v.d("selling_price"))
                canvas.drawCircle(pad + 16f, y + 30f, 9f, fill(pal.accent))
                val label = "${v.s("variant_name") ?: "Variant"} — $vPrice"
                val lp = fit(label, 32f, contentW - 70f, pal.title)
                canvas.drawText(ellipsize(label, lp, contentW - 70f), pad + 44f, y + 42f, lp)
                y += 64f
            }
        }
    }

    // ---------- Footer ----------
    y += 24f
    when (template.footerStyle) {
        ShareFooterStyle.OrderBar -> {
            val bar = RectF(pad, y, width - pad, y + 122f)
            canvas.drawRoundRect(bar, 34f, 34f, fill(pal.panel))
            canvas.drawRoundRect(bar, 34f, 34f, stroke(pal.accent, 4f))
            canvas.drawText("Order now:", bar.left + 40f, bar.top + 50f,
                paint(30f, pal.accent, italic = true))
            val sp = fit(site, 36f, 380f, pal.title)
            canvas.drawText(ellipsize(site, sp, 380f), bar.left + 40f, bar.top + 98f, sp)
            canvas.drawCircle(bar.left + 482f, bar.centerY(), 32f,
                fill(android.graphics.Color.rgb(37, 211, 102)))
            val wa = paint(34f, white, bold = true)
            canvas.drawText("✆", bar.left + 482f - wa.measureText("✆") / 2f,
                bar.centerY() + 12f, wa)
            val php = fit(phone, 29f, 300f, pal.title)
            canvas.drawText(phone, bar.left + 528f, bar.centerY() + 11f, php)
            val shop = RectF(bar.right - 196f, bar.centerY() - 36f, bar.right - 24f, bar.centerY() + 36f)
            canvas.drawRoundRect(shop, 36f, 36f, fill(pal.accent))
            canvas.drawText("SHOP NOW ›", shop.left + 22f, shop.centerY() + 10f,
                paint(26f, if (pal.light) white else ink, bold = true))
        }
        ShareFooterStyle.SplitBar -> {
            val left = RectF(pad, y, pad + contentW * 0.55f, y + 122f)
            val right = RectF(left.right + 16f, y, width - pad, y + 122f)
            canvas.drawRoundRect(left, 28f, 28f, fill(pal.accent))
            centred(canvas, "✆  $phone", left.centerY() + 12f,
                fit("✆  $phone", 34f, left.width() - 40f, if (pal.light) white else ink),
                left.centerX())
            canvas.drawRoundRect(right, 28f, 28f, stroke(pal.accent, 3f))
            centred(canvas, ellipsize(site, fit(site, 32f, right.width() - 40f, pal.title),
                right.width() - 40f), right.centerY() + 11f,
                fit(site, 32f, right.width() - 40f, pal.title), right.centerX())
        }
        ShareFooterStyle.Centered -> {
            centred(canvas, "Order now", y + 44f, paint(28f, pal.accent, bold = true))
            val sp = fit(site, 40f, contentW - 40f, pal.title)
            centred(canvas, ellipsize(site, sp, contentW - 40f), y + 94f, sp)
            centred(canvas, "✆  $phone", y + 140f, paint(32f, pal.title, bold = true))
        }
    }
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
    preRendered: Bitmap? = null,
    edits: ShareEdits = ShareEdits()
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
                append("*${edits.title.ifBlank { p.s("name") ?: "Product" }}*\n")
                append("${edits.priceText.ifBlank { rs(p.d("price")) }}\n")
                if (edits.badgeText.isNotBlank()) append("${edits.badgeText}\n")
                if (edits.features.isNotBlank()) {
                    append(edits.features.split(",").joinToString("\n") { "✓ ${it.trim()}" })
                    append("\n")
                }
                if (variantLines.isNotBlank()) append("\nVariants:\n$variantLines\n")
                append("\n${edits.website.ifBlank { storeProductUrl(p) }}\n")
                append("Anysoft Store • Order: ${edits.phone.ifBlank { "+94 75 456 7774" }}")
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
 * Template picker v3.9: 20+ layout thumbnails (rendered on demand at
 * 1/3 scale), colour swatches below the preview, editable card
 * details with reset, then share image + caption.
 */
@Composable
fun ShareTemplatePicker(
    p: JSONObject,
    mainPhoto: Bitmap?,
    variantPhotos: List<Bitmap?>,
    logo: Bitmap?,
    onShare: (ShareTemplate, Bitmap, ShareEdits) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableStateOf(ShareTemplate.PremiumBlue) }
    var colourIndex by remember { mutableStateOf(selected.defaultColour) }
    var edits by remember { mutableStateOf(ShareEdits()) }
    var showEdit by remember { mutableStateOf(false) }

    val thumbs = remember(p.toString(), colourIndex, edits) {
        ShareTemplate.values().map { t ->
            t to renderProductShareCard(
                p, mainPhoto, variantPhotos, logo, t,
                colourIndex = if (t == selected) colourIndex else t.defaultColour,
                edits = edits, scale = 0.34f
            )
        }
    }
    val preview = remember(selected, colourIndex, edits, p.toString()) {
        renderProductShareCard(p, mainPhoto, variantPhotos, logo, selected, colourIndex, edits)
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Choose share template", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Ink)
        Text(
            "${ShareTemplate.values().size} designs — tap one, pick a colour, edit details if needed",
            color = Grey, fontSize = 13.sp
        )
        Spacer(Modifier.height(14.dp))
        thumbs.chunked(4).forEach { rowCards ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowCards.forEach { (template, bitmap) ->
                    val isSel = template == selected
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (isSel) BlueLight else Color.White)
                            .border(if (isSel) 3.dp else 1.dp,
                                if (isSel) Blue else GreyLight, RoundedCornerShape(14.dp))
                            .clickable {
                                selected = template
                                colourIndex = template.defaultColour
                            }
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = template.label,
                            modifier = Modifier.fillMaxWidth().height(104.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            (if (isSel) "✓ " else "") + template.label,
                            fontWeight = FontWeight.Bold, fontSize = 11.sp,
                            color = if (isSel) Blue else Ink,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                repeat(4 - rowCards.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(10.dp))
        }

        Text("Preview — ${selected.label}", fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(8.dp))
        Image(
            bitmap = preview.asImageBitmap(),
            contentDescription = "Selected template preview",
            modifier = Modifier.fillMaxWidth().height(460.dp)
                .clip(RoundedCornerShape(16.dp)).background(BlueLight),
            contentScale = ContentScale.Fit
        )
        Spacer(Modifier.height(14.dp))
        Text("Colour", fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            shareColours.forEachIndexed { i, colour ->
                val isSel = i == colourIndex
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape)
                            .background(Color(colour.mid))
                            .border(if (isSel) 4.dp else 1.dp,
                                if (isSel) Blue else GreyLight, CircleShape)
                            .clickable { colourIndex = i },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(colour.accent)))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        colour.label, fontSize = 10.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSel) Blue else Grey, maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedButton(
            onClick = { showEdit = !showEdit },
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text(if (showEdit) "Hide edit details" else "Edit card details",
                fontWeight = FontWeight.Bold)
        }
        if (showEdit) {
            Spacer(Modifier.height(12.dp))
            FormField("Title", edits.title, { edits = edits.copy(title = it) })
            Spacer(Modifier.height(10.dp))
            FormField("Price text", edits.priceText, { edits = edits.copy(priceText = it) })
            Spacer(Modifier.height(10.dp))
            FormField("Badge text", edits.badgeText, { edits = edits.copy(badgeText = it) })
            Spacer(Modifier.height(10.dp))
            FormField(
                "Features (comma separated)", edits.features,
                { edits = edits.copy(features = it) }
            )
            Spacer(Modifier.height(10.dp))
            FormField("Phone", edits.phone, { edits = edits.copy(phone = it) },
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone)
            Spacer(Modifier.height(10.dp))
            FormField("Website", edits.website, { edits = edits.copy(website = it) })
            Spacer(Modifier.height(10.dp))
            FormField("Slogan", edits.slogan, { edits = edits.copy(slogan = it) })
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { edits = ShareEdits() },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Reset to product data", fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { onShare(selected, preview, edits) },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = WhatsAppGreen, contentColor = Color.White)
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
                        onShare = { template, bitmap, edits ->
                            showPicker = false
                            shareProductOnWhatsApp(context, p, template, bitmap, edits)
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
