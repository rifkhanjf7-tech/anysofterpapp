@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Manage screen for brands / categories / units. kind = "brands"|"categories"|"units". */
@Composable
fun ManageScreen(kind: String) {
    val singular = when (kind) {
        "brands" -> "Brand"
        "categories" -> "Category"
        else -> "Unit"
    }
    val nameKeys = when (kind) {
        "brands" -> listOf("name", "brand_name")
        "units" -> listOf("name", "unit_name", "short_name")
        else -> listOf("name")
    }
    fun displayName(row: JSONObject): String {
        for (key in nameKeys) row.s(key)?.let { return it }
        return "-"
    }

    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var deletingRow by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        if (rows.isEmpty()) loading = true
        error = null
        try {
            rows = jsonListOf(Api.getRoute(kind))
        } catch (e: Exception) {
            error = e.message ?: "Failed to load ${kind}."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(kind) { load() }

    if (showForm) {
        var formName by remember(editing?.i("id")) {
            mutableStateOf(editing?.let { displayName(it) } ?: "")
        }
        var formError by remember { mutableStateOf<String?>(null) }
        var pickedBitmap by remember(editing?.i("id")) { mutableStateOf<Bitmap?>(null) }
        val context = LocalContext.current
        fun onPicked(uri: Uri?) {
            if (uri == null) return
            try {
                context.contentResolver.openInputStream(uri)?.use {
                    pickedBitmap = BitmapFactory.decodeStream(it)
                }
            } catch (e: Exception) { formError = "Could not read that image." }
        }
        val galleryLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.PickVisualMedia()
        ) { uri -> onPicked(uri) }
        var cameraUri by remember { mutableStateOf<Uri?>(null) }
        val cameraLauncher = rememberLauncherForActivityResult(GrantedTakePicture()) { ok ->
            if (ok) onPicked(cameraUri)
        }
        AlertDialog(
            onDismissRequest = { if (!busy) showForm = false },
            title = {
                Text(
                    if (editing == null) "Add $singular" else "Edit $singular",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormField("$singular name *", formName, { formName = it })
                    if (kind == "brands") {
                        ImagePickerRow(
                            pickedBitmap = pickedBitmap,
                            existingImageUrl = editing?.s("image_url"),
                            removed = false,
                            onGallery = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onCamera = {
                                try {
                                    val dir = File(context.cacheDir, "images").apply { mkdirs() }
                                    val file = File(dir, "brand_${System.currentTimeMillis()}.jpg")
                                    file.createNewFile()
                                    val uri = FileProvider.getUriForFile(
                                        context, context.packageName + ".fileprovider", file
                                    )
                                    cameraUri = uri
                                    cameraLauncher.launch(uri)
                                } catch (e: Exception) {
                                    formError = "Camera app could not open. Use Gallery instead."
                                }
                            },
                            onRemove = { pickedBitmap = null }
                        )
                    }
                    if (formError != null) MessageBanner(formError, isError = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (formName.isBlank()) {
                            formError = "Enter a name."
                            return@Button
                        }
                        busy = true
                        formError = null
                        scope.launch {
                            try {
                                val body = JSONObject().put("name", formName.trim())
                                when (kind) {
                                    "brands" -> body.put("brand_name", formName.trim())
                                    "units" -> body.put("unit_name", formName.trim())
                                }
                                val target = editing
                                val savedId = if (target == null) {
                                    objOf(Api.postRoute(kind, body)).i("id")
                                } else {
                                    Api.putRoute("$kind/${target.i("id")}", body)
                                    target.i("id")
                                }
                                if (kind == "brands" && pickedBitmap != null && savedId > 0) {
                                    Api.uploadImageRoute(
                                        "brands/$savedId/image",
                                        bitmapJpegBytes(pickedBitmap!!),
                                        "brand.jpg", "image/jpeg"
                                    )
                                }
                                showForm = false
                                editing = null
                                message = "$singular saved."
                                messageIsError = false
                                load()
                            } catch (e: Exception) {
                                formError = e.message ?: "Could not save."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy
                ) {
                    if (busy) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showForm = false }, enabled = !busy) { Text("Cancel") }
            }
        )
    }

    deletingRow?.let { row ->
        ConfirmDialog(
            title = "Delete $singular?",
            message = "\"${displayName(row)}\" will be deleted. Products using it may be affected.",
            confirmLabel = "Delete",
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.deleteRoute("$kind/${row.i("id")}")
                        deletingRow = null
                        message = "$singular deleted."
                        messageIsError = false
                        load()
                    } catch (e: Exception) {
                        deletingRow = null
                        message = e.message ?: "Could not delete."
                        messageIsError = true
                    } finally {
                        busy = false
                    }
                }
            },
            onDismiss = { deletingRow = null }
        )
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(12.dp))
            if (message != null) {
                MessageBanner(message, messageIsError)
                Spacer(Modifier.height(8.dp))
            }
            Refreshable(onRefresh = { load() }) {
                when {
                    loading && rows.isEmpty() -> LoadingBox()
                    error != null && rows.isEmpty() -> ErrorBox(error!!) { scope.launch { load() } }
                    rows.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                        item { EmptyBox("No ${kind} yet. Tap + to add one.") }
                    }
                    else -> LazyColumn(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item { Text("${rows.size} $kind", color = Grey, fontSize = 12.sp) }
                        items(rows.size) { idx ->
                            val row = rows[idx]
                            AppCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (kind == "brands") {
                                        val img = row.s("image_url")
                                        if (!img.isNullOrBlank()) {
                                            NetworkImageFill(
                                                img,
                                                Modifier.size(48.dp)
                                                    .background(Color(0xFFE8F1FE), RoundedCornerShape(10.dp))
                                            )
                                        } else {
                                            Box(
                                                Modifier.size(48.dp)
                                                    .background(Color(0xFFE8F1FE), RoundedCornerShape(10.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    displayName(row).take(1).uppercase(),
                                                    color = Blue, fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            displayName(row),
                                            fontWeight = FontWeight.SemiBold, color = Ink
                                        )
                                        val count = row.i("product_count")
                                        if (count > 0) {
                                            Text("$count products", color = Grey, fontSize = 12.sp)
                                        }
                                        row.s("short_name")?.let {
                                            if (it != displayName(row)) {
                                                Text(it, color = Grey, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                    IconButton(onClick = { editing = row; showForm = true }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = Blue)
                                    }
                                    IconButton(onClick = { deletingRow = row }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Red)
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(80.dp)) }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { editing = null; showForm = true },
            containerColor = Blue,
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add $singular")
        }
    }
}
