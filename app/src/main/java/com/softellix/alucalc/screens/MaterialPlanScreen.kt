package com.softellix.alucalc.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.softellix.alucalc.ui.theme.BackgroundGray
import com.softellix.alucalc.ui.theme.PrimaryDark
import com.softellix.alucalc.ui.theme.PrimaryFont
import com.softellix.alucalc.utils.BarPlan
import com.softellix.alucalc.utils.CuttingOptimizer
import com.softellix.alucalc.utils.LanguageManager
import com.softellix.alucalc.utils.MaterialPlan
import com.softellix.alucalc.viewmodels.ProjectViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Material plan: how much handle / interlock / bearing patti stock
 * (12, 15, 16 feet bars) to order for this project and how to cut it
 * with least wastage.
 *
 * Piece lengths come from the app calculation (handle = height - 1.5 inch,
 * 2 pcs/window; interlock = same length, 2/4/6 pcs by track; bearing
 * patti = the "Top & Bottom" part). Each is different material, so each
 * gets its own cutting plan.
 */
@Composable
fun MaterialPlanScreen(
    viewModel: ProjectViewModel,
    onBackClick: () -> Unit
) {
    val reportData = viewModel.reportResponse
    val addedWindows = viewModel.addedWindows

    val pieceLists = remember(reportData, addedWindows.size) {
        extractMaterialPieces(viewModel)
    }
    val handlePieces = pieceLists.first
    val interlockPieces = pieceLists.second
    val bearingPieces = pieceLists.third
    val hasWindows = handlePieces.isNotEmpty() || interlockPieces.isNotEmpty() ||
        bearingPieces.isNotEmpty()

    var handlePlan by remember { mutableStateOf<MaterialPlan?>(null) }
    var interlockPlan by remember { mutableStateOf<MaterialPlan?>(null) }
    var bearingPlan by remember { mutableStateOf<MaterialPlan?>(null) }

    LaunchedEffect(pieceLists) {
        if (hasWindows) {
            val plans = withContext(Dispatchers.Default) {
                Triple(
                    CuttingOptimizer.solve(handlePieces),
                    CuttingOptimizer.solve(interlockPieces),
                    if (bearingPieces.isEmpty()) null
                    else CuttingOptimizer.solve(bearingPieces)
                )
            }
            handlePlan = plans.first
            interlockPlan = plans.second
            bearingPlan = plans.third
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundGray)
            .padding(24.dp)
            .padding(top = 16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PrimaryFont)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                LanguageManager.tr("material_plan_title"),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = PrimaryFont
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            LanguageManager.tr("material_plan_sub"),
            fontSize = 13.sp,
            color = Color.Gray,
            lineHeight = 18.sp
        )
        Spacer(modifier = Modifier.height(20.dp))

        when {
            !hasWindows -> {
                SectionCard(title = LanguageManager.tr("material_plan_title")) {
                    Text(
                        LanguageManager.tr("no_windows_material"),
                        fontSize = 13.sp,
                        color = Color.Gray,
                        lineHeight = 18.sp
                    )
                }
            }
            handlePlan == null || interlockPlan == null ||
                (bearingPieces.isNotEmpty() && bearingPlan == null) -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            else -> {
                MaterialPlanSection(
                    title = LanguageManager.tr("handle"),
                    plan = handlePlan!!
                )
                Spacer(modifier = Modifier.height(16.dp))
                MaterialPlanSection(
                    title = LanguageManager.tr("interlock"),
                    plan = interlockPlan!!
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (bearingPlan != null) {
                    MaterialPlanSection(
                        title = LanguageManager.tr("bearing_patti"),
                        plan = bearingPlan!!
                    )
                } else {
                    // No "Top & Bottom" part in the calculation: say so
                    // plainly instead of inventing a bearing length.
                    SectionCard(title = LanguageManager.tr("bearing_patti")) {
                        Text(
                            LanguageManager.tr("no_bearing_material"),
                            fontSize = 13.sp,
                            color = Color.Gray,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun MaterialPlanSection(title: String, plan: MaterialPlan) {
    SectionCard(title = title) {
        MaterialSummaryRow(
            LanguageManager.tr("total_pieces"),
            "${plan.totalPieces} ${LanguageManager.tr("pcs_unit")}"
        )
        MaterialSummaryRow(
            LanguageManager.tr("bars_needed"),
            plan.barsBySize.entries.joinToString(", ") { (feet, count) ->
                "$feet ${LanguageManager.tr("feet_unit")} × $count"
            }.ifBlank { "0" }
        )
        MaterialSummaryRow(
            LanguageManager.tr("total_material"),
            "${formatFeet(plan.totalStockFeet)} ${LanguageManager.tr("feet_unit")}"
        )
        MaterialSummaryRow(
            LanguageManager.tr("wastage"),
            "${formatInchDoro(plan.wastageInches)} (${formatPercent(plan.wastagePercent)}%)"
        )

        if (plan.bars.any { it.wasteInches < 0 }) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                LanguageManager.tr("oversize_warning"),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.Red,
                lineHeight = 16.sp
            )
        }

        if (plan.bars.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                LanguageManager.tr("cutting_list"),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = PrimaryDark
            )
            Spacer(modifier = Modifier.height(6.dp))

            // Group identical bar patterns so a 100-window order stays a
            // short list: "15 ft bar × 4 — 46" 4d + 46" 4d + 58" 4d".
            val grouped = plan.bars
                .groupBy { it.stockFeet to it.piecesInches }
                .entries
                .sortedWith(
                    compareByDescending<Map.Entry<Pair<Int, List<Double>>, List<BarPlan>>> {
                        it.key.first
                    }.thenByDescending { it.value.size }
                )
            grouped.forEach { (pattern, bars) ->
                val stockFeet = pattern.first
                val pieces = pattern.second
                val waste = bars.first().wasteInches
                Column(modifier = Modifier.padding(vertical = 5.dp)) {
                    Text(
                        "$stockFeet ${LanguageManager.tr("feet_unit")} " +
                            "${LanguageManager.tr("bar_unit")} × ${bars.size}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryFont
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        pieces.joinToString(" + ") { formatInchDoro(it) } +
                            "  (${LanguageManager.tr("leftover")}: ${formatInchDoro(waste)})",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun MaterialSummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, color = Color.Gray)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = PrimaryFont
        )
    }
}

/**
 * Expands the project windows into individual handle, interlock and
 * bearing patti piece lengths (inches). Handle/interlock prefer the
 * backend calculation values and fall back to height - 1.5 inch with
 * 2 handle pcs and 2/4/6 interlock pcs by track. Bearing patti comes
 * only from the calculation "Top & Bottom" part (value x totalPieces);
 * a window without that part is skipped, never guessed.
 */
private fun extractMaterialPieces(
    viewModel: ProjectViewModel
): Triple<List<Double>, List<Double>, List<Double>> {
    val handlePieces = mutableListOf<Double>()
    val interlockPieces = mutableListOf<Double>()
    val bearingPieces = mutableListOf<Double>()

    fun interlockPerWindow(track: String): Int = when {
        track.contains("THREE", ignoreCase = true) || track == "3T" -> 4
        track.contains("FOUR", ignoreCase = true) || track == "4T" -> 6
        else -> 2
    }

    fun addPieces(
        heightInches: Double,
        quantity: Int,
        track: String,
        handleValue: Double?,
        handleTotalPieces: Int?,
        interlockValue: Double?,
        interlockTotalPieces: Int?,
        bearingValue: Double?,
        bearingTotalPieces: Int?
    ) {
        val qty = quantity.coerceAtLeast(1)
        val fallbackLength = heightInches - 1.5
        val handleLength = handleValue?.takeIf { it > 0 } ?: fallbackLength
        val interlockLength = interlockValue?.takeIf { it > 0 } ?: fallbackLength
        val handleCount = handleTotalPieces?.takeIf { it > 0 } ?: (2 * qty)
        val interlockCount = interlockTotalPieces?.takeIf { it > 0 }
            ?: (interlockPerWindow(track) * qty)
        if (handleLength > 0) repeat(handleCount) { handlePieces.add(handleLength) }
        if (interlockLength > 0) repeat(interlockCount) { interlockPieces.add(interlockLength) }
        // Bearing patti: only the calculated "Top & Bottom" part counts.
        if (bearingValue != null && bearingValue > 0 &&
            bearingTotalPieces != null && bearingTotalPieces > 0
        ) {
            repeat(bearingTotalPieces) { bearingPieces.add(bearingValue) }
        }
    }

    val apiWindows = viewModel.reportResponse?.windows
    if (!apiWindows.isNullOrEmpty()) {
        apiWindows.forEach { win ->
            val bearingPart = win.calculation?.parts?.firstOrNull {
                it.name.equals("Top & Bottom", ignoreCase = true)
            }
            addPieces(
                heightInches = win.height,
                quantity = win.quantity,
                track = win.trackType,
                handleValue = win.calculation?.handleHeight?.value,
                handleTotalPieces = win.calculation?.handleHeight?.totalPieces,
                interlockValue = win.calculation?.interlockHeight?.value,
                interlockTotalPieces = win.calculation?.interlockHeight?.totalPieces,
                bearingValue = bearingPart?.value,
                bearingTotalPieces = bearingPart?.totalPieces
            )
        }
    } else {
        viewModel.addedWindows.forEach { item ->
            val bearingPart = item.calculation?.parts?.firstOrNull {
                it.name.equals("Top & Bottom", ignoreCase = true)
            }
            addPieces(
                heightInches = item.decimalHeight,
                quantity = item.qty.toIntOrNull() ?: 1,
                track = item.track,
                handleValue = item.calculation?.handleHeight?.value,
                handleTotalPieces = item.calculation?.handleHeight?.totalPieces,
                interlockValue = item.calculation?.interlockHeight?.value,
                interlockTotalPieces = item.calculation?.interlockHeight?.totalPieces,
                bearingValue = bearingPart?.value,
                bearingTotalPieces = bearingPart?.totalPieces
            )
        }
    }
    return Triple(handlePieces, interlockPieces, bearingPieces)
}

/** 46.5 inch -> 46" 4d ; 48.0 inch -> 48" (same style as window sizes). */
private fun formatInchDoro(inches: Double): String {
    val sign = if (inches < 0) "-" else ""
    val totalDoro = (kotlin.math.abs(inches) * 8).roundToInt()
    val wholeInch = totalDoro / 8
    val doro = totalDoro % 8
    return if (doro == 0) "$sign$wholeInch\"" else "$sign$wholeInch\" ${doro}d"
}

private fun formatFeet(feet: Double): String {
    return if (feet == feet.roundToInt().toDouble()) {
        feet.roundToInt().toString()
    } else {
        String.format(Locale.US, "%.1f", feet)
    }
}

private fun formatPercent(percent: Double): String =
    String.format(Locale.US, "%.1f", percent)
