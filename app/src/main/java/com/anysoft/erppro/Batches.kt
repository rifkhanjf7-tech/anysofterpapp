@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

/**
 * POS batch selection (API 2.9, v2.5) — mirrors web desktop POS:
 * a batch picker when a variant has more than one batch in stock, an
 * Auto FIFO option, a separate cart line per variant+batch, the batch
 * selling price, and quantity capped at the batch remaining qty.
 *
 * Cart model: a FIFO line keeps explicit [BatchAllocation]s (recomputed
 * FIFO whenever its qty changes); a chosen-batch line has one allocation;
 * a split across batches becomes one line per batch so each line keeps
 * its own batch price and cap (like web). A resumed held bill may carry
 * several allocations on one line ("split" mode) — preserved as-is.
 */

data class BatchOption(
    val id: Int,
    val batchNo: String,
    val mfgDate: String? = null,
    val expiryDate: String? = null,
    val purchaseDate: String? = null,
    val remainingQty: Double = 0.0,
    val costPrice: Double = 0.0,
    val sellingPrice: Double = 0.0
)

data class BatchAllocation(
    val batchId: Int,
    val batchNo: String,
    val qty: Double,
    val expiryDate: String? = null,
    val sellingPrice: Double = 0.0
)

fun parseBatchOption(o: JSONObject): BatchOption? {
    val id = o.i("id").takeIf { it > 0 } ?: o.i("batch_id").takeIf { it > 0 } ?: return null
    return BatchOption(
        id = id,
        batchNo = o.s("batch_no") ?: o.s("batch_number") ?: o.s("name") ?: "#$id",
        mfgDate = o.s("mfg_date") ?: o.s("manufacture_date") ?: o.s("manufacturing_date"),
        expiryDate = o.s("expiry_date") ?: o.s("exp_date") ?: o.s("expiry"),
        purchaseDate = o.s("purchase_date"),
        remainingQty = when {
            o.has("remaining_qty") -> o.d("remaining_qty")
            o.has("remaining") -> o.d("remaining")
            o.has("stock") -> o.d("stock")
            else -> o.d("quantity")
        },
        costPrice = o.d("cost_price").takeIf { it > 0 } ?: o.d("cost"),
        sellingPrice = o.d("selling_price").takeIf { it > 0 } ?: o.d("price")
    )
}

/** Tolerant parse of the pos/batches payload: {batches:[...]} or a bare list. */
fun parseBatchOptions(any: Any?): List<BatchOption> {
    val rows = when (any) {
        is JSONObject -> any.arr("batches").ifEmpty { jsonListOf(any) }
        else -> jsonListOf(any)
    }
    return rows.mapNotNull { parseBatchOption(it) }
}

/** GET pos/batches?variant_id=ID (FIFO order from the server). */
suspend fun loadPosBatches(variantId: Int): List<BatchOption> =
    parseBatchOptions(Api.getRoute("pos/batches&variant_id=$variantId"))

/**
 * Batch allocations carried by a sale / held-bill line: batches[] (sale
 * detail), batch_allocations[] (checkout/hold echo) or legacy batch_id.
 */
fun saleLineBatches(li: JSONObject): List<BatchAllocation> {
    val rows = li.arr("batches").ifEmpty { li.arr("batch_allocations") }
    val allocations = rows.mapNotNull { row ->
        val id = row.i("batch_id").takeIf { it > 0 } ?: row.i("id").takeIf { it > 0 }
            ?: return@mapNotNull null
        val q = row.d("qty").takeIf { it > 0 } ?: row.d("quantity")
        if (q <= 0) return@mapNotNull null
        BatchAllocation(
            batchId = id,
            batchNo = row.s("batch_no") ?: row.s("batch_number") ?: "#$id",
            qty = q,
            expiryDate = row.s("expiry_date") ?: row.s("exp_date"),
            sellingPrice = row.d("selling_price").takeIf { it > 0 } ?: row.d("price")
        )
    }
    if (allocations.isNotEmpty()) return allocations
    val legacyId = li.i("batch_id").takeIf { it > 0 } ?: return emptyList()
    val lineQty = li.d("quantity").takeIf { it > 0 } ?: li.d("qty").takeIf { it > 0 } ?: 1.0
    return listOf(
        BatchAllocation(
            batchId = legacyId,
            batchNo = li.s("batch_no") ?: "#$legacyId",
            qty = lineQty,
            expiryDate = li.s("batch_expiry_date") ?: li.s("expiry_date")
        )
    )
}

/** "Batch B-101" / "Batch B-101 x2, Batch B-102 x1" for invoice + cart. */
fun batchTextOf(allocations: List<BatchAllocation>, lineQty: Double): String? {
    if (allocations.isEmpty()) return null
    return allocations.joinToString(", ") { alloc ->
        if (allocations.size == 1 && alloc.qty == lineQty) "Batch ${alloc.batchNo}"
        else "Batch ${alloc.batchNo} x${qty(alloc.qty)}"
    }
}

/** Batch qty already reserved by other cart lines of this variant.
 *  Non-batch lines (batch list was unavailable when added) are assumed to
 *  take FIFO stock, so they reserve the oldest batches first. */
fun reservedByBatchFor(
    cart: List<CartItem>,
    variantId: Int?,
    batches: List<BatchOption>,
    excludeIndex: Int = -1
): Map<Int, Double> {
    val reserved = mutableMapOf<Int, Double>()
    cart.forEachIndexed { idx, item ->
        if (idx == excludeIndex || item.isCustom || item.isService) return@forEachIndexed
        if (variantId != null && item.variantId != variantId) return@forEachIndexed
        if (item.batchAllocations.isNotEmpty()) {
            item.batchAllocations.forEach { alloc ->
                reserved[alloc.batchId] = (reserved[alloc.batchId] ?: 0.0) + alloc.qty
            }
        } else if (item.batchMode == null && batches.isNotEmpty()) {
            var left = item.qty
            for (batch in batches) {
                if (left <= 0) break
                val free = (batch.remainingQty - (reserved[batch.id] ?: 0.0))
                    .coerceAtLeast(0.0)
                val take = minOf(free, left)
                if (take > 0) {
                    reserved[batch.id] = (reserved[batch.id] ?: 0.0) + take
                    left -= take
                }
            }
        }
    }
    return reserved
}

fun batchAvailable(batch: BatchOption, reserved: Map<Int, Double>): Double =
    (batch.remainingQty - (reserved[batch.id] ?: 0.0)).coerceAtLeast(0.0)

/** Oldest-first allocation of [qty] across [batches] (server FIFO order). */
fun fifoAllocations(
    batches: List<BatchOption>,
    qty: Double,
    reserved: Map<Int, Double> = emptyMap()
): List<BatchAllocation> {
    var left = qty
    val out = mutableListOf<BatchAllocation>()
    for (batch in batches) {
        if (left <= 0) break
        val take = minOf(batchAvailable(batch, reserved), left)
        if (take > 0) {
            out.add(
                BatchAllocation(
                    batch.id, batch.batchNo, take, batch.expiryDate, batch.sellingPrice
                )
            )
            left -= take
        }
    }
    return out
}

fun batchPrice(batch: BatchOption?, fallback: Double): Double =
    batch?.sellingPrice?.takeIf { it > 0 } ?: fallback

/** One cart line for a FIFO / chosen-batch selection. Split selections
 *  use [splitBatchLines] instead (one line per batch). */
fun withBatchSelection(
    base: CartItem,
    mode: String,
    allocations: List<BatchAllocation>,
    batches: List<BatchOption>
): CartItem {
    val totalQty = allocations.sumOf { it.qty }
    val firstBatch = allocations.firstOrNull()?.let { alloc ->
        batches.firstOrNull { it.id == alloc.batchId }
    }
    return base.copy(
        qty = totalQty,
        unitPrice = batchPrice(firstBatch, base.unitPrice),
        batchMode = mode,
        batchAllocations = allocations,
        batchOptions = batches
    )
}

/** Split selection -> one cart line per batch (own price + cap each).
 *  An amount discount is prorated by qty so it is never duplicated;
 *  picked serials are distributed across the lines by qty. */
fun splitBatchLines(
    base: CartItem,
    allocations: List<BatchAllocation>,
    batches: List<BatchOption>
): List<CartItem> {
    val totalQty = allocations.sumOf { it.qty }.takeIf { it > 0 } ?: 1.0
    var serialFrom = 0
    return allocations.filter { it.qty > 0 }.map { alloc ->
        val batch = batches.firstOrNull { it.id == alloc.batchId }
        val serialCount = alloc.qty.toInt().coerceAtLeast(0)
        val lineSerials = base.serials.drop(serialFrom).take(serialCount)
        val lineSerialIds = base.serialIds.drop(serialFrom).take(serialCount)
        serialFrom += serialCount
        base.copy(
            qty = alloc.qty,
            unitPrice = batchPrice(batch, base.unitPrice),
            discountValue = if (base.discountType == "amount") {
                base.discountValue * alloc.qty / totalQty
            } else base.discountValue,
            serials = lineSerials,
            serialIds = lineSerialIds,
            batchMode = "specific",
            batchAllocations = listOf(alloc),
            batchOptions = batches
        )
    }
}

/**
 * Recompute a batch line's allocations for [newQty] against stock
 * reserved by other lines. FIFO re-allocates oldest-first; a chosen
 * batch stays on that batch; a resumed split stays within its batches.
 * Qty is reduced to what the allocations can cover.
 */
fun reallocateBatchItem(
    item: CartItem,
    newQty: Double,
    reservedOther: Map<Int, Double>
): CartItem {
    if (item.batchMode == null) return item.copy(qty = newQty)
    val options = item.batchOptions.ifEmpty {
        item.batchAllocations.map { alloc ->
            BatchOption(
                id = alloc.batchId, batchNo = alloc.batchNo,
                expiryDate = alloc.expiryDate, remainingQty = alloc.qty,
                sellingPrice = alloc.sellingPrice
            )
        }
    }
    val allocations = when (item.batchMode) {
        "specific" -> {
            val alloc = item.batchAllocations.firstOrNull()
            if (alloc == null) emptyList()
            else {
                val batch = options.firstOrNull { it.id == alloc.batchId }
                val cap = if (batch != null) batchAvailable(batch, reservedOther)
                else alloc.qty
                listOf(alloc.copy(qty = minOf(newQty, cap)))
            }
        }
        "split" -> {
            val ids = item.batchAllocations.map { it.batchId }.toSet()
            fifoAllocations(options.filter { it.id in ids }, newQty, reservedOther)
        }
        else -> fifoAllocations(options, newQty, reservedOther) // fifo
    }.filter { it.qty > 0 }
    val covered = allocations.sumOf { it.qty }
    return item.copy(
        qty = if (covered > 0) covered else newQty,
        batchAllocations = allocations,
        batchOptions = options
    )
}

/**
 * Effective qty cap for cart line [index]: batch remaining (FIFO = all
 * batches minus specific allocations, chosen batch = that batch) and
 * the variant stock/serial cap shared across lines of the variant.
 */
fun effectiveCartCap(cart: List<CartItem>, index: Int): Double? {
    val item = cart.getOrNull(index) ?: return null
    if (item.isCustom || item.isService) return null
    val otherVariantQty = cart.filterIndexed { i, other ->
        i != index && !other.isCustom && !other.isService &&
            other.variantId == item.variantId && other.productId == item.productId
    }.sumOf { it.qty }
    val variantCap = item.stockCap?.let { (it - otherVariantQty).coerceAtLeast(0.0) }
    if (item.batchMode == null) return variantCap ?: item.stockCap
    val options = item.batchOptions.ifEmpty {
        item.batchAllocations.map { alloc ->
            BatchOption(alloc.batchId, alloc.batchNo, remainingQty = alloc.qty)
        }
    }
    val reserved = reservedByBatchFor(cart, item.variantId, options, excludeIndex = index)
    val batchCap = when (item.batchMode) {
        "specific" -> item.batchAllocations.firstOrNull()?.let { alloc ->
            options.firstOrNull { it.id == alloc.batchId }
                ?.let { batchAvailable(it, reserved) } ?: alloc.qty
        } ?: 0.0
        "split" -> {
            val ids = item.batchAllocations.map { it.batchId }.toSet()
            options.filter { it.id in ids }.sumOf { batchAvailable(it, reserved) }
        }
        else -> options.sumOf { batchAvailable(it, reserved) } // fifo
    }
    return listOfNotNull(batchCap, variantCap).minOrNull()
}

/** Checkout / hold payload fields for a cart line (API 2.9 contract). */
fun putBatchPayload(target: JSONObject, item: CartItem) {
    if (item.batchAllocations.isEmpty()) return
    val arr = JSONArray()
    item.batchAllocations.filter { it.qty > 0 }.forEach { alloc ->
        arr.put(
            JSONObject()
                .put("batch_id", alloc.batchId)
                .put("batch_no", alloc.batchNo)
                .put("qty", alloc.qty)
        )
    }
    if (arr.length() > 0) target.put("batch_allocations", arr)
    if (item.batchAllocations.size == 1) {
        target.put("batch_id", item.batchAllocations[0].batchId)
    }
}

/** Batch rows on a sale-detail item card. */
@Composable
fun SaleBatchRows(allocations: List<BatchAllocation>) {
    if (allocations.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        allocations.forEach { alloc ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Badge("Batch ${alloc.batchNo}", AmberLight, Amber)
                Spacer(Modifier.width(6.dp))
                Text(
                    "x${qty(alloc.qty)}",
                    color = Grey, fontSize = 12.sp,
                    maxLines = 1, softWrap = false
                )
            }
            alloc.expiryDate?.let { expiry ->
                Text(
                    "Exp ${prettyDate(expiry)}",
                    color = Grey, fontSize = 12.sp,
                    maxLines = 1, softWrap = false
                )
            }
        }
    }
}

// ---------------------------------------------------------------- picker

@Composable
private fun BatchInfoLines(batch: BatchOption, available: Double) {
    val dates = listOfNotNull(
        batch.expiryDate?.let { "Exp ${prettyDate(it)}" },
        batch.mfgDate?.let { "Mfg ${prettyDate(it)}" }
    ).joinToString("  •  ")
    if (dates.isNotBlank()) {
        Text(dates, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Text(
        "Available ${qty(available)}" +
            if (batch.costPrice > 0) "  •  Cost ${rs(batch.costPrice)}" else "",
        color = if (available > 0) Grey else Red, fontSize = 12.sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis
    )
}

/**
 * Batch picker body (dialog content, also rendered directly in
 * screenshot tests). Modes: Auto FIFO (preselected), Choose batch,
 * Split qty (allocation steppers per batch summing to the quantity).
 * [fixedQty] = change-batch for a cart line: quantity stays as in cart.
 */
@Composable
fun BatchPickerContent(
    baseItem: CartItem,
    batches: List<BatchOption>,
    reserved: Map<Int, Double>,
    maxQty: Double,
    initialQty: Double,
    fixedQty: Boolean,
    initialMode: String = "fifo",
    initialAllocations: List<BatchAllocation> = emptyList(),
    confirmLabel: String = "Add to cart",
    onConfirm: (List<CartItem>) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf(initialMode) }
    var targetQty by remember { mutableStateOf(initialQty.coerceAtLeast(1.0)) }
    var selectedId by remember {
        mutableStateOf(
            initialAllocations.singleOrNull()?.batchId
                ?: batches.firstOrNull { batchAvailable(it, reserved) > 0 }?.id
                ?: batches.firstOrNull()?.id
        )
    }
    var splitAlloc by remember {
        mutableStateOf(
            if (initialAllocations.size > 1) {
                initialAllocations.associate { it.batchId to it.qty }
            } else {
                fifoAllocations(batches, initialQty, reserved)
                    .associate { it.batchId to it.qty }
            }
        )
    }
    val totalAvailable = batches.sumOf { batchAvailable(it, reserved) }
    val fifoCap = minOf(totalAvailable, maxQty)
    val selectedBatch = batches.firstOrNull { it.id == selectedId }
    val selectedAvailable = selectedBatch?.let { batchAvailable(it, reserved) } ?: 0.0
    val splitTotal = splitAlloc.values.sum()
    val fifoPreview = fifoAllocations(batches, targetQty, reserved)

    fun setTarget(q: Double) {
        targetQty = q.coerceAtLeast(1.0)
        if (mode == "split") {
            splitAlloc = fifoAllocations(batches, targetQty, reserved)
                .associate { it.batchId to it.qty }
        }
    }

    val confirmEnabled = when (mode) {
        "specific" -> selectedBatch != null && targetQty <= selectedAvailable &&
            targetQty <= maxQty
        "split" -> splitTotal == targetQty && splitTotal > 0
        else -> targetQty <= fifoCap && fifoPreview.sumOf { it.qty } == targetQty
    }

    Column(
        Modifier.fillMaxWidth().heightIn(max = 620.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            baseItem.displayName, fontWeight = FontWeight.SemiBold, color = Ink,
            fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        Text(
            "${batches.size} batches  •  ${qty(totalAvailable)} available",
            color = Grey, fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        // Mode selector
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "fifo" to "Auto FIFO",
                "specific" to "Choose batch",
                "split" to "Split qty"
            ).forEach { (key, label) ->
                val selected = mode == key
                Box(
                    Modifier.weight(1f).height(44.dp)
                        .background(if (selected) Blue else Bg, RoundedCornerShape(12.dp))
                        .clickable {
                            mode = key
                            if (key == "split" && splitAlloc.isEmpty()) {
                                splitAlloc = fifoAllocations(batches, targetQty, reserved)
                                    .associate { it.batchId to it.qty }
                            }
                        }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label, color = if (selected) Color.White else Ink,
                        fontWeight = FontWeight.Bold, fontSize = 12.sp,
                        maxLines = 1, softWrap = false
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Quantity", fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp)
                Text(
                    when {
                        fixedQty -> "Stays ${qty(targetQty)} — change qty in the cart"
                        mode == "fifo" -> "Oldest batch first, max ${qty(fifoCap)}"
                        mode == "specific" -> "Max ${qty(minOf(selectedAvailable, maxQty))} in this batch"
                        else -> "Allocate ${qty(targetQty)} across batches"
                    },
                    color = Grey, fontSize = 12.sp
                )
            }
            if (fixedQty) {
                Badge("Qty ${qty(targetQty)}", BlueLight, Blue)
            } else {
                QtyStepper(
                    targetQty, { setTarget(it) }, min = 1.0,
                    max = when (mode) {
                        "specific" -> minOf(selectedAvailable, maxQty).coerceAtLeast(1.0)
                        else -> fifoCap.coerceAtLeast(1.0)
                    }
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        when (mode) {
            "fifo" -> {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(BlueLight).padding(12.dp)
                ) {
                    Text(
                        "Auto FIFO — oldest stock sells first",
                        fontWeight = FontWeight.Bold, color = Blue, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    if (fifoPreview.isEmpty()) {
                        Text("No batch stock available.", color = Red, fontSize = 13.sp)
                    } else {
                        fifoPreview.forEach { alloc ->
                            val batch = batches.firstOrNull { it.id == alloc.batchId }
                            Text(
                                "Batch ${alloc.batchNo} x${qty(alloc.qty)}" +
                                    (batch?.expiryDate?.let { "  •  Exp ${prettyDate(it)}" } ?: "") +
                                    "\nSell ${rs(batchPrice(batch, baseItem.unitPrice))}",
                                color = Ink, fontSize = 13.sp, lineHeight = 17.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Or choose a specific batch / split the quantity above.",
                    color = Grey, fontSize = 12.sp
                )
            }
            "specific" -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    batches.forEach { batch ->
                        val available = batchAvailable(batch, reserved)
                        val selected = batch.id == selectedId
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (selected) BlueLight else Bg)
                                .border(
                                    1.dp, if (selected) Blue else GreyLight,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable(enabled = available > 0) { selectedId = batch.id }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape)
                                    .background(if (selected) Blue else Color.White)
                                    .border(1.dp, if (selected) Blue else Grey, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Filled.Check, contentDescription = null,
                                        tint = Color.White, modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "Batch ${batch.batchNo}",
                                        fontWeight = FontWeight.Bold,
                                        color = if (available > 0) Ink else Grey,
                                        fontSize = 14.sp, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        rs(batchPrice(batch, baseItem.unitPrice)),
                                        fontWeight = FontWeight.Bold, color = Blue,
                                        fontSize = 13.sp, maxLines = 1, softWrap = false
                                    )
                                }
                                BatchInfoLines(batch, available)
                            }
                        }
                    }
                }
                if (selectedBatch != null && targetQty > selectedAvailable) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Only ${qty(selectedAvailable)} in Batch ${selectedBatch.batchNo}. " +
                            "Reduce qty, or use Split qty to take from more batches.",
                        color = Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            else -> { // split
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    batches.forEach { batch ->
                        val available = batchAvailable(batch, reserved)
                        val allocated = splitAlloc[batch.id] ?: 0.0
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (allocated > 0) BlueLight else Bg)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Batch ${batch.batchNo}",
                                    fontWeight = FontWeight.Bold, color = Ink,
                                    fontSize = 13.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(6.dp))
                                QtyStepper(
                                    allocated,
                                    { q ->
                                        splitAlloc = splitAlloc +
                                            (batch.id to q.coerceIn(0.0, available))
                                    },
                                    min = 0.0, max = available
                                )
                            }
                            BatchInfoLines(batch, available)
                            Text(
                                "Sell ${rs(batchPrice(batch, baseItem.unitPrice))}",
                                color = Blue, fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1, softWrap = false
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            splitTotal == targetQty ->
                                "Allocated ${qty(splitTotal)} of ${qty(targetQty)}"
                            splitTotal < targetQty ->
                                "Allocated ${qty(splitTotal)} of ${qty(targetQty)} — " +
                                    "add ${qty(targetQty - splitTotal)} more"
                            else ->
                                "Allocated ${qty(splitTotal)} of ${qty(targetQty)} — " +
                                    "remove ${qty(splitTotal - targetQty)}"
                        },
                        color = if (splitTotal == targetQty) Green else Red,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        splitAlloc = fifoAllocations(batches, targetQty, reserved)
                            .associate { it.batchId to it.qty }
                    }) {
                        Text("Auto fill FIFO", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                Text(
                    "Each batch becomes its own cart line with its batch price.",
                    color = Grey, fontSize = 12.sp
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(13.dp)
            ) { Text("Cancel", fontWeight = FontWeight.Bold) }
            Button(
                onClick = {
                    val lines = when (mode) {
                        "specific" -> {
                            val batch = selectedBatch ?: return@Button
                            listOf(
                                withBatchSelection(
                                    baseItem, "specific",
                                    listOf(
                                        BatchAllocation(
                                            batch.id, batch.batchNo, targetQty,
                                            batch.expiryDate, batch.sellingPrice
                                        )
                                    ),
                                    batches
                                )
                            )
                        }
                        "split" -> splitBatchLines(
                            baseItem,
                            batches.mapNotNull { batch ->
                                (splitAlloc[batch.id] ?: 0.0).takeIf { it > 0 }?.let { q ->
                                    BatchAllocation(
                                        batch.id, batch.batchNo, q,
                                        batch.expiryDate, batch.sellingPrice
                                    )
                                }
                            },
                            batches
                        )
                        else -> listOf(
                            withBatchSelection(baseItem, "fifo", fifoPreview, batches)
                        )
                    }
                    if (lines.isNotEmpty()) onConfirm(lines)
                },
                enabled = confirmEnabled,
                modifier = Modifier.weight(1.4f).height(48.dp),
                shape = RoundedCornerShape(13.dp)
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
fun BatchPickerDialog(
    title: String,
    baseItem: CartItem,
    batches: List<BatchOption>,
    reserved: Map<Int, Double>,
    maxQty: Double,
    initialQty: Double,
    fixedQty: Boolean,
    initialMode: String = "fifo",
    initialAllocations: List<BatchAllocation> = emptyList(),
    confirmLabel: String = "Add to cart",
    onConfirm: (List<CartItem>) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            BatchPickerContent(
                baseItem = baseItem, batches = batches, reserved = reserved,
                maxQty = maxQty, initialQty = initialQty, fixedQty = fixedQty,
                initialMode = initialMode, initialAllocations = initialAllocations,
                confirmLabel = confirmLabel,
                onConfirm = onConfirm, onDismiss = onDismiss
            )
        },
        confirmButton = {},
        dismissButton = {}
    )
}
