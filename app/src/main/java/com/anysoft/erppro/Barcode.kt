@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Code 128 (subset B) bar-width patterns, index = code value 0..106.
 * Each pattern alternates bar/space widths starting with a bar;
 * 104 = Start B, 106 = Stop.
 */
private val CODE128_PATTERNS = listOf(
    "212222", "222122", "222221", "121223", "121322", "131222", "122213", "122312", "132212", "221213",
    "221312", "231212", "112232", "122132", "122231", "113222", "123122", "123221", "223211", "221132",
    "221231", "213212", "223112", "312131", "311222", "321122", "321221", "312212", "322112", "322211",
    "212123", "212321", "232121", "111323", "131123", "131321", "112313", "132113", "132311", "211313",
    "231113", "231311", "112133", "112331", "132131", "113123", "113321", "133121", "313121", "211331",
    "231131", "213113", "213311", "213131", "311123", "311321", "331121", "312113", "312311", "332111",
    "314111", "221411", "431111", "111224", "111422", "121124", "121421", "141122", "141221", "112214",
    "112412", "122114", "122411", "142112", "142211", "241211", "221114", "413111", "241112", "134111",
    "111242", "121142", "121241", "114212", "124112", "124211", "411212", "421112", "421211", "212141",
    "214121", "412121", "111143", "111341", "131141", "114113", "114311", "411113", "411311", "113141",
    "114131", "311141", "411131", "211412", "211214", "211232", "2331112"
)

/** True if [value] can be encoded in Code 128 subset B (printable ASCII). */
fun isCode128Encodable(value: String): Boolean =
    value.isNotEmpty() && value.all { it.code in 32..126 }

/**
 * Module widths for [value] as (isBar, widthInModules) runs, including
 * start, checksum and stop. Empty if not encodable.
 */
fun code128Runs(value: String): List<Pair<Boolean, Int>> {
    if (!isCode128Encodable(value)) return emptyList()
    val codes = mutableListOf(104) // Start B
    var checksum = 104
    value.forEachIndexed { idx, ch ->
        val code = ch.code - 32
        codes.add(code)
        checksum += (idx + 1) * code
    }
    codes.add(checksum % 103)
    codes.add(106) // Stop
    val runs = mutableListOf<Pair<Boolean, Int>>()
    codes.forEach { code ->
        CODE128_PATTERNS[code].forEachIndexed { i, digit ->
            runs.add((i % 2 == 0) to (digit - '0'))
        }
    }
    return runs
}

/** Code128 barcode preview with the value printed under the bars. */
@Composable
fun BarcodePreview(value: String, modifier: Modifier = Modifier, barHeight: Dp = 64.dp) {
    val trimmed = value.trim()
    Column(
        modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (trimmed.isEmpty()) {
            Text("Barcode will appear here", color = Grey, fontSize = 12.sp)
        } else if (!isCode128Encodable(trimmed)) {
            Text(
                "Barcode preview unavailable for \"$trimmed\"",
                color = Grey, fontSize = 12.sp
            )
        } else {
            val runs = code128Runs(trimmed)
            val totalModules = runs.sumOf { it.second } + 20 // 10-module quiet zones
            Canvas(Modifier.fillMaxWidth().height(barHeight)) {
                val module = size.width / totalModules
                var x = module * 10f
                runs.forEach { (isBar, width) ->
                    if (isBar) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(x, 0f),
                            size = Size(module * width, size.height)
                        )
                    }
                    x += module * width
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                trimmed,
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

/** Labelled SKU + Barcode lines (barcode mirrors the SKU when not sent). */
@Composable
fun SkuBarcodeLines(sku: String?, barcode: String?) {
    val skuText = sku?.takeIf { it.isNotBlank() } ?: "-"
    val barcodeText = barcode?.takeIf { it.isNotBlank() }
        ?: sku?.takeIf { it.isNotBlank() } ?: "-"
    Text("SKU: $skuText", color = Grey, fontSize = 12.sp)
    Text("Barcode: $barcodeText", color = Grey, fontSize = 12.sp)
}

/** Labelled SKU + Barcode rows for detail cards. */
@Composable
fun SkuBarcodeRows(sku: String?, barcode: String?) {
    val skuText = sku?.takeIf { it.isNotBlank() } ?: "-"
    val barcodeText = barcode?.takeIf { it.isNotBlank() }
        ?: sku?.takeIf { it.isNotBlank() } ?: "-"
    KeyValue("SKU", skuText)
    KeyValue("Barcode", barcodeText)
}

@Composable
fun BarcodeCard(value: String?) {
    if (value.isNullOrBlank()) return
    Box(Modifier.fillMaxWidth()) {
        BarcodePreview(value)
    }
}
