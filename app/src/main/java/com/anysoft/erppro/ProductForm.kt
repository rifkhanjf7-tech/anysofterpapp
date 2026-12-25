@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.graphics.Bitmap
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class VariantDraft(
    val id: Int? = null,
    val name: String = "",
    val sku: String = "",
    val barcode: String = "",
    val price: String = "",
    val cost: String = "",
    val stock: String = "",
    val warrantyDays: String = "",
    val mfgDate: String = "",
    val expiryDate: String = "",
    val imageUrl: String? = null,
    val imagePath: String? = null,
    val pickedBitmap: Bitmap? = null,
    val removeImage: Boolean = false,
    /** Serial/IMEI units for this variant (one per unit of stock). */
    val serials: List<String> = emptyList(),
    /** Serials already SOLD/RETURNED on the server: shown locked. */
    val lockedSerials: Set<String> = emptySet()
)

private fun lookupOptions(rows: List<JSONObject>, vararg nameKeys: String): List<Pair<Int, String>> =
    rows.mapNotNull { row ->
        val id = row.i("id")
        if (id <= 0) return@mapNotNull null
        var label: String? = null
        for (key in nameKeys) {
            label = row.s(key)
            if (label != null) break
        }
        id to (label ?: "#$id")
    }

suspend fun loadLookup(route: String, vararg nameKeys: String): List<Pair<Int, String>> =
    try {
        lookupOptions(jsonListOf(Api.getRoute(route)), *nameKeys)
    } catch (e: Exception) {
        emptyList()
    }

/**
 * TakePicture with explicit URI grants. Some OEM camera apps (Honor
 * MagicOS) fail to write to the FileProvider URI without the grant flags
 * + ClipData on the intent; the manifest <queries> entry is also required
 * on Android 11+ for IMAGE_CAPTURE to resolve at all.
 */
internal class GrantedTakePicture : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent =
        super.createIntent(context, input).apply {
            clipData = ClipData.newRawUri("product photo", input)
            addFlags(
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
}

@Composable
internal fun ImagePickerRow(
    pickedBitmap: Bitmap?,
    existingImageUrl: String?,
    removed: Boolean,
    onGallery: () -> Unit,
    onCamera: () -> Unit,
    onRemove: () -> Unit,
    previewSize: androidx.compose.ui.unit.Dp = 84.dp
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        when {
            pickedBitmap != null && !removed -> Image(
                bitmap = pickedBitmap.asImageBitmap(),
                contentDescription = "Picked image",
                modifier = Modifier.size(previewSize)
                    .clip(RoundedCornerShape(14.dp)).background(BlueLight),
                contentScale = ContentScale.Crop
            )
            existingImageUrl != null && !removed ->
                NetworkImage(existingImageUrl, previewSize, 14.dp)
            else -> Box(
                Modifier.size(previewSize).clip(RoundedCornerShape(14.dp))
                    .background(BlueLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = Blue)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onGallery) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Gallery", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(onClick = onCamera) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Camera", fontWeight = FontWeight.Bold)
            }
            if (pickedBitmap != null || (existingImageUrl != null && !removed)) {
                OutlinedButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp), tint = Red)
                    Spacer(Modifier.width(6.dp))
                    Text("Remove", fontWeight = FontWeight.Bold, color = Red)
                }
            }
        }
    }
}

@Composable
fun ProductFormScreen(productId: Int?, onSaved: () -> Unit) {
    var loading by remember { mutableStateOf(productId != null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var sku by remember { mutableStateOf("") }
    var originalSku by remember { mutableStateOf("") }
    var skuWarning by remember { mutableStateOf<String?>(null) }
    var generatingSku by remember { mutableStateOf(false) }
    var description by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf<Int?>(null) }
    var brandId by remember { mutableStateOf<Int?>(null) }
    var unitId by remember { mutableStateOf<Int?>(null) }
    var showOnWeb by remember { mutableStateOf(false) }
    var isDigital by remember { mutableStateOf(false) }
    var webDiscountPrice by remember { mutableStateOf("") }
    var weightKg by remember { mutableStateOf("") }
    var heightCm by remember { mutableStateOf("") }
    var widthCm by remember { mutableStateOf("") }
    var lengthCm by remember { mutableStateOf("") }
    // Product image: existing server image, newly picked local image, removal.
    var existingImageUrl by remember { mutableStateOf<String?>(null) }
    var existingImagePath by remember { mutableStateOf<String?>(null) }
    var pickedImage by remember { mutableStateOf<Uri?>(null) }
    var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var removeImage by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val variants = remember { mutableStateListOf(VariantDraft(name = "Default")) }

    // Which image is being picked: null = product, else variant index.
    var pendingImageTarget by remember { mutableStateOf<Int?>(null) }

    fun onImagePicked(uri: Uri?) {
        if (uri == null) return
        val bmp = try {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            }
        } catch (e: Exception) {
            null
        }
        if (bmp == null) {
            error = "Could not read that image. Pick another photo."
            return
        }
        val target = pendingImageTarget
        if (target == null) {
            pickedImage = uri
            removeImage = false
            pickedBitmap = bmp
        } else if (target in variants.indices) {
            variants[target] = variants[target].copy(
                pickedBitmap = bmp, removeImage = false
            )
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> onImagePicked(uri) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        GrantedTakePicture()
    ) { ok -> if (ok) onImagePicked(cameraUri) }

    fun launchGallery(target: Int?) {
        pendingImageTarget = target
        galleryLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun launchCamera(target: Int? = null) {
        pendingImageTarget = target
        try {
            val dir = File(context.cacheDir, "images").apply { mkdirs() }
            val file = File(dir, "product_${System.currentTimeMillis()}.jpg")
            file.createNewFile()
            val uri = FileProvider.getUriForFile(
                context, context.packageName + ".fileprovider", file
            )
            cameraUri = uri
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            error = "Camera app could not open on this device. Use Gallery instead."
        }
    }

    /** Shared: JPEG bytes scaled to max 1000px longest side, quality 85. */
internal fun bitmapJpegBytes(bmp: android.graphics.Bitmap): ByteArray {
    val longest = maxOf(bmp.width, bmp.height)
    val scale = if (longest > 1000) 1000f / longest else 1f
    val scaled = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(
        bmp, maxOf(1, (bmp.width * scale).toInt()), maxOf(1, (bmp.height * scale).toInt()), true
    ) else bmp
    val out = java.io.ByteArrayOutputStream()
    scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
    return out.toByteArray()
}

    /** Bitmap as JPEG bytes, scaled to max 1000px like the web upload. */
    fun bitmapJpeg(bmp: Bitmap): ByteArray {
        val longest = maxOf(bmp.width, bmp.height)
        val scale = if (longest > 1000) 1000f / longest else 1f
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bmp,
                maxOf(1, (bmp.width * scale).toInt()),
                maxOf(1, (bmp.height * scale).toInt()),
                true
            )
        } else bmp
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return out.toByteArray()
    }

    fun pickedImageJpeg(): ByteArray? = pickedBitmap?.let { bitmapJpeg(it) }
    var categories by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var brands by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var units by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    val scope = rememberCoroutineScope()

    val scanBarcode = rememberBarcodeScanner(
        onResult = { sku = it },
        onError = { error = it }
    )

    suspend fun fetchGeneratedSku(): String? = try {
        objOf(Api.getRoute("products/generate-sku")).s("sku")
    } catch (e: Exception) {
        null
    }

    /** Duplicate-SKU warning from the server, or null if free / check failed. */
    suspend fun skuDuplicateWarning(value: String): String? {
        if (value.isBlank()) return null
        return try {
            val q = StringBuilder("products/check-sku&sku=").append(enc(value))
            if (productId != null) q.append("&exclude_product_id=").append(productId)
            val r = objOf(Api.getRoute(q.toString()))
            if (r.b("exists")) {
                "SKU \"$value\" is already used by ${r.s("product_name") ?: "another product"}. " +
                    "Change the SKU before saving."
            } else null
        } catch (e: Exception) {
            null // server still rejects duplicates with 422 on save
        }
    }

    fun regenerateSku() {
        scope.launch {
            generatingSku = true
            val generated = fetchGeneratedSku()
            if (generated != null) {
                // Keep the first variant in step if it mirrored the old SKU.
                if (variants.isNotEmpty() &&
                    (variants[0].sku.isBlank() || variants[0].sku == sku)
                ) {
                    variants[0] = variants[0].copy(sku = generated, barcode = generated)
                }
                sku = generated
                skuWarning = null
            } else {
                error = "Could not generate a SKU from the server. " +
                    "Type one manually, scan a barcode, or leave it blank to auto-generate on save."
            }
            generatingSku = false
        }
    }

    fun regenerateVariantSku(idx: Int) {
        scope.launch {
            val generated = fetchGeneratedSku() ?: return@launch
            if (idx >= variants.size) return@launch
            val taken = (listOf(sku) + variants.mapIndexedNotNull { i, v ->
                if (i == idx) null else v.sku
            }).map { it.trim() }
            // Leave blank for server auto-generation if the endpoint hands
            // back a value already used in this form (no reservation).
            if (generated !in taken) {
                variants[idx] = variants[idx].copy(sku = generated, barcode = generated)
            }
        }
    }

    LaunchedEffect(Unit) {
        categories = loadLookup("categories", "name")
        brands = loadLookup("brands", "name", "brand_name")
        units = loadLookup("units", "name", "unit_name", "short_name")
        if (productId == null) {
            // Auto-fill a fresh SKU (barcode mirrors it); blank is also fine,
            // the server auto-generates on save.
            generatingSku = true
            val generated = fetchGeneratedSku()
            if (generated != null && sku.isBlank()) {
                sku = generated
                if (variants.isNotEmpty() && variants[0].sku.isBlank()) {
                    variants[0] = variants[0].copy(sku = generated, barcode = generated)
                }
            }
            generatingSku = false
        }
        if (productId != null) {
            try {
                val p = objOf(Api.get("products/$productId"), "product")
                name = p.s("name") ?: p.s("product_name") ?: ""
                sku = p.s("sku") ?: p.s("barcode") ?: ""
                originalSku = sku
                description = p.s("description") ?: ""
                categoryId = p.i("category_id").takeIf { it > 0 }
                    ?: categories.firstOrNull { it.second == p.s("category_name") }?.first
                brandId = p.i("brand_id").takeIf { it > 0 }
                    ?: brands.firstOrNull { it.second == p.s("brand_name") }?.first
                unitId = p.i("unit_id").takeIf { it > 0 }
                    ?: units.firstOrNull { it.second == p.s("unit_name") }?.first
                showOnWeb = p.b("show_on_web")
                isDigital = p.b("is_digital")
                webDiscountPrice = fmtInput(p.d("web_discount_price"))
                weightKg = fmtInput(p.d("weight_kg"))
                heightCm = fmtInput(p.d("height_cm"))
                widthCm = fmtInput(p.d("width_cm"))
                lengthCm = fmtInput(p.d("length_cm"))
                existingImageUrl = p.s("image_url")
                existingImagePath = p.s("image_path")
                    ?: p.arr("image_items").firstOrNull()?.s("image_path")
                val rows = p.arr("variants")
                if (rows.isNotEmpty()) {
                    variants.clear()
                    rows.forEach { v ->
                        val serialRows = v.arr("serials")
                        variants.add(
                            VariantDraft(
                                id = v.i("id").takeIf { it > 0 },
                                name = v.s("variant_name") ?: v.s("name") ?: "",
                                sku = v.s("sku") ?: "",
                                barcode = v.s("barcode") ?: "",
                                price = fmtInput(v.d("price")),
                                cost = fmtInput(v.d("cost_price")),
                                stock = fmtInput(v.d("stock")),
                                warrantyDays = fmtInput(v.d("warranty_days")),
                                mfgDate = v.s("mfg_date") ?: "",
                                expiryDate = v.s("expiry_date") ?: "",
                                // image_url falls back to product image on the
                                // server; only show it as the variant's own
                                // image when image_path is set.
                                imageUrl = if (v.s("image_path") != null) v.s("image_url") else null,
                                imagePath = v.s("image_path"),
                                serials = serialRows.mapNotNull {
                                    it.s("imei_serial") ?: it.s("serial")
                                },
                                lockedSerials = serialRows.filter {
                                    val st = it.s("status")?.uppercase()
                                    st == "SOLD" || st == "RETURNED"
                                }.mapNotNull { it.s("imei_serial") ?: it.s("serial") }.toSet()
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: "Failed to load product."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(sku) {
        if (sku.isBlank() || sku.trim() == originalSku.trim()) {
            skuWarning = null
            return@LaunchedEffect
        }
        delay(600)
        skuWarning = skuDuplicateWarning(sku.trim())
    }

    fun save() {
        if (name.isBlank()) {
            error = "Product name is required."
            return
        }
        val allSerials = variants.flatMap { it.serials }
        if (allSerials.size != allSerials.distinctBy { it.lowercase() }.size) {
            error = "The same serial / IMEI is entered more than once."
            return
        }
        variants.forEachIndexed { idx, v ->
            val stockQty = parseAmount(v.stock)
            if (v.serials.isNotEmpty() && stockQty > 0 && v.serials.size > stockQty) {
                error = "Variant ${idx + 1}: ${v.serials.size} serials but stock is " +
                    "${qty(stockQty)}. Remove serials or increase stock."
                return
            }
        }
        saving = true
        error = null
        scope.launch {
            try {
                // Pre-save duplicate check (server also enforces with 422).
                val warning = skuDuplicateWarning(sku.trim())
                if (warning != null) {
                    skuWarning = warning
                    error = warning
                    return@launch
                }
                val variantsJson = JSONArray()
                variants.forEach { v ->
                    // Serials entered with no stock typed: stock = unit count.
                    val stockQty = parseAmount(v.stock).takeIf { it > 0 }
                        ?: v.serials.size.toDouble()
                    val o = JSONObject()
                        .put("variant_name", v.name.trim().ifBlank { "Default" })
                        .put("name", v.name.trim().ifBlank { "Default" })
                        // Empty variant SKU = server auto-generates it.
                        .put("sku", v.sku.trim())
                        .put("barcode", v.sku.trim())
                        .put("price", parseAmount(v.price))
                        .put("selling_price", parseAmount(v.price))
                        .put("cost_price", parseAmount(v.cost))
                        .put("stock", stockQty)
                        .put("quantity", stockQty)
                        .put("warranty_days", parseAmount(v.warrantyDays).toInt())
                        .put("mfg_date", v.mfgDate.ifBlank { JSONObject.NULL })
                        .put("expiry_date", v.expiryDate.ifBlank { JSONObject.NULL })
                        .put("serials", JSONArray(v.serials))
                    if (v.id != null) o.put("id", v.id)
                    variantsJson.put(o)
                }
                val body = JSONObject()
                    .put("name", name.trim())
                    .put("product_name", name.trim())
                    // Empty SKU = server auto-generates; barcode mirrors SKU.
                    .put("sku", sku.trim())
                    .put("barcode", sku.trim())
                    .put("description", description.trim())
                    .put("show_on_web", showOnWeb)
                    .put("is_digital", isDigital)
                    .put("variants", variantsJson)
                // Delivery & web fields (web add_product tab 3). Blank = null.
                fun putDecimal(key: String, raw: String) {
                    if (raw.isBlank()) body.put(key, JSONObject.NULL)
                    else body.put(key, parseAmount(raw))
                }
                putDecimal("web_discount_price", webDiscountPrice)
                putDecimal("weight_kg", weightKg)
                putDecimal("height_cm", heightCm)
                putDecimal("width_cm", widthCm)
                putDecimal("length_cm", lengthCm)
                if (categoryId != null) body.put("category_id", categoryId) else body.put("category_id", JSONObject.NULL)
                if (brandId != null) body.put("brand_id", brandId) else body.put("brand_id", JSONObject.NULL)
                if (unitId != null) body.put("unit_id", unitId) else body.put("unit_id", JSONObject.NULL)

                val saved = if (productId == null) Api.postRoute("products", body)
                else Api.putRoute("products/$productId", body)
                val savedId = productId ?: idOf(saved, "product")
                // Image upload/remove after the product exists (API 2.5).
                val jpeg = if (pickedImage != null) pickedImageJpeg() else null
                if (jpeg != null && savedId > 0) {
                    try {
                        Api.uploadImageRoute(
                            "products/$savedId/image", jpeg,
                            "product.jpg", "image/jpeg"
                        )
                    } catch (e: Exception) {
                        error = "Product saved, but the image upload failed: " +
                            (e.message ?: "unknown error") +
                            " Open the product and save again to retry."
                        return@launch
                    }
                }
                if (jpeg == null && removeImage && productId != null && existingImageUrl != null) {
                    try {
                        val route = "products/$productId/image" +
                            (existingImagePath?.let { "&image_path=" + enc(it) } ?: "")
                        Api.deleteRoute(route)
                    } catch (e: Exception) {
                        error = "Product saved, but removing the image failed: " +
                            (e.message ?: "unknown error")
                        return@launch
                    }
                }
                // Variant images: upload each picked one with its variant_id,
                // remove flagged existing ones (API 2.5 image endpoint).
                if (savedId > 0 && variants.any { it.pickedBitmap != null || it.removeImage }) {
                    var savedVariantIds = objOf(saved).arr("variants")
                        .map { it.i("id") }
                    if (savedVariantIds.isEmpty() || savedVariantIds.any { it <= 0 }) {
                        savedVariantIds = try {
                            objOf(Api.getRoute("products/$savedId")).arr("variants")
                                .map { it.i("id") }
                        } catch (e: Exception) {
                            emptyList()
                        }
                    }
                    variants.forEachIndexed { idx, v ->
                        val variantId = v.id
                            ?: savedVariantIds.getOrNull(idx)?.takeIf { it > 0 }
                        try {
                            when {
                                v.pickedBitmap != null && variantId != null ->
                                    Api.uploadImageRoute(
                                        "products/$savedId/image",
                                        bitmapJpeg(v.pickedBitmap!!),
                                        "variant.jpg", "image/jpeg",
                                        mapOf("variant_id" to variantId.toString())
                                    )
                                v.removeImage && v.imagePath != null ->
                                    Api.deleteRoute(
                                        "products/$savedId/image&image_path=" +
                                            enc(v.imagePath)
                                    )
                            }
                        } catch (e: Exception) {
                            error = "Product saved, but variant ${idx + 1} image " +
                                "failed: " + (e.message ?: "unknown error") +
                                " Open the product and save again to retry."
                            return@launch
                        }
                    }
                }
                onSaved()
            } catch (e: ApiException) {
                error = if (e.code == 422) {
                    "Duplicate SKU/barcode: ${e.message} Change the SKU and save again."
                } else {
                    e.message ?: "Could not save product."
                }
            } catch (e: Exception) {
                error = e.message ?: "Could not save product."
            } finally {
                saving = false
            }
        }
    }

    if (loading) {
        LoadingBox()
        return
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        if (error != null) {
            item { MessageBanner(error, isError = true) }
        }
        item {
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FormField("Product name *", name, { name = it })
                    Text("Product image", fontWeight = FontWeight.SemiBold, color = Ink)
                    ImagePickerRow(
                        pickedBitmap = pickedBitmap,
                        existingImageUrl = existingImageUrl,
                        removed = removeImage,
                        onGallery = { launchGallery(null) },
                        onCamera = { launchCamera(null) },
                        onRemove = {
                            pickedImage = null
                            pickedBitmap = null
                            if (existingImageUrl != null) removeImage = true
                        }
                    )
                    Text(
                        when {
                            pickedImage != null -> "New image will upload when you save."
                            removeImage -> "Image will be removed when you save."
                            existingImageUrl != null -> "Current image. Pick a new one to replace it."
                            else -> "Add a photo from gallery or camera."
                        },
                        color = Grey, fontSize = 12.sp
                    )
                    FormField(
                        "SKU", sku, { sku = it },
                        placeholder = if (generatingSku) "Generating..." else "Auto-generated if left blank",
                        trailing = {
                            Row {
                                IconButton(onClick = { scanBarcode() }) {
                                    Icon(
                                        Icons.Filled.QrCodeScanner,
                                        contentDescription = "Scan barcode into SKU",
                                        tint = Blue
                                    )
                                }
                                IconButton(
                                    onClick = { regenerateSku() },
                                    enabled = !generatingSku
                                ) {
                                    Icon(
                                        Icons.Filled.Refresh,
                                        contentDescription = "Generate new SKU",
                                        tint = Blue
                                    )
                                }
                            }
                        }
                    )
                    if (skuWarning != null) {
                        Text(skuWarning!!, color = Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    } else if (sku.isBlank()) {
                        Text(
                            "Leave SKU blank to auto-generate it on save.",
                            color = Grey, fontSize = 12.sp
                        )
                    }
                    FormField(
                        "Barcode (same as SKU)", sku, {},
                        enabled = false,
                        placeholder = "Mirrors the SKU"
                    )
                    BarcodePreview(sku)
                    IdDropdown("Category", categories, categoryId, { categoryId = it })
                    IdDropdown("Brand", brands, brandId, { brandId = it })
                    IdDropdown("Unit", units, unitId, { unitId = it })
                    FormField(
                        "Description", description, { description = it },
                        singleLine = false
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Show on web store", fontWeight = FontWeight.SemiBold, color = Ink)
                            Text("Visible on store.anysoft.lk", color = Grey, fontSize = 12.sp)
                        }
                        Switch(checked = showOnWeb, onCheckedChange = { showOnWeb = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Digital product", fontWeight = FontWeight.SemiBold, color = Ink)
                            Text("No stock tracking", color = Grey, fontSize = 12.sp)
                        }
                        Switch(checked = isDigital, onCheckedChange = { isDigital = it })
                    }
                }
            }
        }
        item {
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Delivery & Dimensions",
                        fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp
                    )
                    AmountField(
                        "Web discount price (Rs.)", webDiscountPrice,
                        { webDiscountPrice = it }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            AmountField("Weight (kg)", weightKg, { weightKg = it })
                        }
                        Box(Modifier.weight(1f)) {
                            AmountField("Height (cm)", heightCm, { heightCm = it })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            AmountField("Width (cm)", widthCm, { widthCm = it })
                        }
                        Box(Modifier.weight(1f)) {
                            AmountField("Length (cm)", lengthCm, { lengthCm = it })
                        }
                    }
                }
            }
        }
        item { SectionTitle("Variants (${variants.size})") }
        items(variants.size) { idx ->
            val v = variants[idx]
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Variant ${idx + 1}",
                            fontWeight = FontWeight.Bold, color = Ink,
                            modifier = Modifier.weight(1f)
                        )
                        if (variants.size > 1) {
                            IconButton(onClick = { variants.removeAt(idx) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove variant", tint = Red)
                            }
                        }
                    }
                    FormField("Variant name", v.name, { variants[idx] = v.copy(name = it) })
                    Text("Variant image", fontWeight = FontWeight.SemiBold, color = Ink)
                    ImagePickerRow(
                        pickedBitmap = v.pickedBitmap,
                        existingImageUrl = v.imageUrl,
                        removed = v.removeImage,
                        onGallery = { launchGallery(idx) },
                        onCamera = { launchCamera(idx) },
                        onRemove = {
                            variants[idx] = variants[idx].copy(
                                pickedBitmap = null,
                                removeImage = variants[idx].imageUrl != null
                            )
                        },
                        previewSize = 64.dp
                    )
                    Text(
                        when {
                            v.pickedBitmap != null -> "New variant image will upload when you save."
                            v.removeImage -> "Variant image will be removed when you save."
                            v.imageUrl != null -> "Current variant image. Pick a new one to replace it."
                            else -> "Add a photo for this variant from gallery or camera."
                        },
                        color = Grey, fontSize = 12.sp
                    )
                    FormField(
                        "SKU", v.sku,
                        { variants[idx] = v.copy(sku = it, barcode = it) },
                        placeholder = "Auto-generated if left blank",
                        trailing = {
                            IconButton(onClick = { regenerateVariantSku(idx) }) {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = "Generate variant SKU",
                                    tint = Blue
                                )
                            }
                        }
                    )
                    Text(
                        "Barcode: " + v.sku.ifBlank { "auto-generated on save (same as SKU)" },
                        color = Grey, fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            AmountField("Price (Rs.)", v.price, { variants[idx] = v.copy(price = it) })
                        }
                        Box(Modifier.weight(1f)) {
                            AmountField("Cost (Rs.)", v.cost, { variants[idx] = v.copy(cost = it) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            AmountField("Stock", v.stock, { variants[idx] = v.copy(stock = it) })
                        }
                        Box(Modifier.weight(1f)) {
                            AmountField("Warranty (days)", v.warrantyDays, { variants[idx] = v.copy(warrantyDays = it) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            DateField(
                                "Mfg date", v.mfgDate,
                                { variants[idx] = variants[idx].copy(mfgDate = it) },
                                allowClear = true
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            DateField(
                                "Expiry date", v.expiryDate,
                                { variants[idx] = variants[idx].copy(expiryDate = it) },
                                allowClear = true
                            )
                        }
                    }
                    SerialEntryList(
                        serials = v.serials,
                        expectedCount = parseAmount(v.stock).toInt()
                            .takeIf { it > 0 } ?: v.serials.size,
                        onChange = { updated ->
                            if (idx in variants.indices) {
                                variants[idx] = variants[idx].copy(serials = updated)
                            }
                        },
                        locked = v.lockedSerials
                    )
                }
            }
        }
        item {
            OutlinedButton(
                onClick = {
                    variants.add(VariantDraft())
                    regenerateVariantSku(variants.size - 1)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add variant", fontWeight = FontWeight.Bold)
            }
        }
        item {
            PrimaryButton(
                if (productId == null) "Add Product" else "Save Changes",
                onClick = { save() },
                loading = saving
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
