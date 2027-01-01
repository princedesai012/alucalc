package com.softellix.alucalc.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.softellix.alucalc.components.AluOutlinedButton
import com.softellix.alucalc.components.AluPrimaryButton
import com.softellix.alucalc.data.model.ProjectReportResponse
import com.softellix.alucalc.data.remote.TokenStore
import com.softellix.alucalc.ui.theme.BackgroundGray
import com.softellix.alucalc.ui.theme.BorderGray
import com.softellix.alucalc.ui.theme.PrimaryDark
import com.softellix.alucalc.ui.theme.PrimaryFont
import com.softellix.alucalc.utils.LanguageManager
import com.softellix.alucalc.utils.PdfReportGenerator
import com.softellix.alucalc.viewmodels.ProjectViewModel
import com.softellix.alucalc.viewmodels.WindowItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ReportWindowModel(
    val title: String,
    val trackQty: String,
    val interlockHandleVal: Double,
    val handlePcs: Int,
    val interlockPcs: Int,
    val topSideVal: Double,
    val topSidePcs: Int,
    val topBottomVal: Double,
    val topBottomPcs: Int,
    val glassWidthVal: Double,
    val glassWidthPcs: Int,
    val glassHeightVal: Double,
    val glassHeightPcs: Int
)

@Composable
fun ReportScreen(
    viewModel: ProjectViewModel,
    onBackClick: () -> Unit,
    onMaterialPlanClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val tokenStore = remember { TokenStore(context) }
    var estimatorName by remember { mutableStateOf("Ram") }
    var storedBusiness by remember { mutableStateOf("બારીમાપ") }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.fetchReportOnBackend()
        viewModel.fetchCurrentUser()
        viewModel.fetchProjectsList()
        val name = tokenStore.getUserName()
        if (!name.isNullOrBlank() && name != "User") {
            estimatorName = name
        }
        val biz = tokenStore.getUserBusiness()
        if (!biz.isNullOrBlank()) {
            storedBusiness = biz
        }
    }

    val reportData = viewModel.reportResponse
    val addedWindows = viewModel.addedWindows

    // Show loading state while fetching report data to prevent flashing old/mock data
    if (viewModel.isLoading || (reportData == null && addedWindows.isEmpty())) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundGray),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val projectName = reportData?.projectName ?: viewModel.projectName.ifBlank { "Project Estimation" }
    
    // Resolve project number dynamically
    val projectNo = reportData?.projectNumber ?: run {
        // If not from report API directly, try to find it in the recent projects list via matching ID
        val pId = viewModel.currentProjectId ?: reportData?.projectId
        val foundProject = viewModel.recentProjectsList.find { it.id == pId } ?: viewModel.projectsList.find { it.id == pId }
        foundProject?.projectNumber
    }
    
    // Calculate fallback index if projectNo is completely missing
    val fallbackIdx = remember(viewModel.projectsList, viewModel.currentProjectId) {
        val pId = viewModel.currentProjectId
        val list = viewModel.projectsList
        val index = list.indexOfFirst { it.id == pId }
        if (index != -1) {
            100 + list.size - index
        } else {
            val idx = viewModel.recentProjectsList.indexOfFirst { it.id == pId }
            if (idx != -1) 100 + viewModel.recentProjectsList.size - idx else 101
        }
    }
    
    val displayProjectCode = if (projectNo != null) "#AP-$projectNo" else "#AP-$fallbackIdx"
    
    val projectAddress = viewModel.streetAddress.takeIf { it.isNotBlank() } ?: reportData?.projectAddress ?: ""
    val contactInfo = viewModel.contactInfo.takeIf { it.isNotBlank() } ?: reportData?.contactInformation ?: ""

    val estimator = viewModel.currentUser?.name?.takeIf { it != "User" && it.isNotBlank() }
        ?: estimatorName.takeIf { it != "User" && it.isNotBlank() }
        ?: "Ram"
    val businessName = viewModel.currentUser?.businessName?.ifBlank { null } ?: storedBusiness.ifBlank { "બારીમાપ" }

    val createdDateFormatted = remember(reportData) {
        reportData?.createdDate?.take(10) ?: SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date())
    }

    val totalUnits = if (reportData != null && reportData.windows.isNotEmpty()) {
        "${reportData.windows.sumOf { it.quantity }} Units"
    } else if (addedWindows.isNotEmpty()) {
        "${addedWindows.sumOf { it.qty.toIntOrNull() ?: 1 }} Units"
    } else {
        "0 Units"
    }
    val profileName = reportData?.selectedProfile ?: if (viewModel.selectedProfile == "65mm") "Slim 65mm" else "Reg ${viewModel.selectedProfile}"

    val windowModels = remember(reportData, addedWindows) {
        extractReportWindowModels(reportData, addedWindows)
    }

    // Delete Confirmation Dialog (High-Contrast Clean White Background)
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = Color.White,
            title = { Text(LanguageManager.tr("delete_report_title"), fontWeight = FontWeight.Bold, color = PrimaryDark) },
            text = { Text(LanguageManager.tr("delete_report_confirm"), color = Color(0xFF334155)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        val pId = viewModel.currentProjectId ?: reportData?.projectId
                        if (pId != null) {
                            viewModel.deleteProjectOnBackend(pId) {
                                Toast.makeText(context, LanguageManager.tr("deleted_success"), Toast.LENGTH_SHORT).show()
                                onBackClick()
                            }
                        } else {
                            onBackClick()
                        }
                    }
                ) {
                    Text(LanguageManager.tr("delete"), color = Color.Red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(LanguageManager.tr("cancel"), color = PrimaryFont, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundGray)
            .padding(24.dp)
            .padding(top = 16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Top Header Row with Back and Delete Trash Icon Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PrimaryFont)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(LanguageManager.tr("report"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = PrimaryFont)
            }

            IconButton(onClick = { showDeleteDialog = true }) {
                Icon(Icons.Outlined.Delete, contentDescription = "Delete Report", tint = Color.Red)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Project Summary Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, BorderGray),
            shape = RoundedCornerShape(8.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(projectName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = PrimaryFont)
                    Text(displayProjectCode, color = Color.Gray, fontSize = 14.sp)
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ReportInfoColumn(LanguageManager.tr("estimator"), estimator)
                    ReportInfoColumn(LanguageManager.tr("created_date"), createdDateFormatted)
                    ReportInfoColumn(LanguageManager.tr("total_windows"), totalUnits)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(LanguageManager.tr("calc_breakdown"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryFont)
        Spacer(modifier = Modifier.height(12.dp))

        // 1. Interlock & Handle Section
        SectionCard(title = LanguageManager.tr("sec_interlock_handle")) {
            windowModels.forEach { win ->
                SinglePieceRow(
                    title = win.title,
                    badgeText = win.trackQty,
                    valueText = "${win.interlockHandleVal}\"",
                    pcsText = "(${LanguageManager.tr("handle_short")}: ${win.handlePcs}, ${LanguageManager.tr("interlock_short")}: ${win.interlockPcs} ${LanguageManager.tr("pcs_unit")})",
                    accentColor = Color(0xFF2E7D32)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 2. Top, Bottom and Side (combining the UI section name locally)
        SectionCard(title = LanguageManager.tr("sec_top_side")) {
            windowModels.forEach { win ->
                SinglePieceRow(
                    title = win.title,
                    badgeText = win.trackQty,
                    valueText = "${win.topSideVal}\"",
                    pcsText = "(${win.topSidePcs} ${LanguageManager.tr("pcs_unit")})",
                    accentColor = Color(0xFF2E7D32)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 3. Bearing Patti (Top Bottom)
        SectionCard(title = LanguageManager.tr("sec_top_bottom")) {
            windowModels.forEach { win ->
                SinglePieceRow(
                    title = win.title,
                    badgeText = win.trackQty,
                    valueText = "${win.topBottomVal}\"",
                    pcsText = "(${win.topBottomPcs} ${LanguageManager.tr("pcs_unit")})",
                    accentColor = Color(0xFF2E7D32)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 4. Glass Dimensions (Width & Height) Section
        SectionCard(title = LanguageManager.tr("sec_glass_dimensions")) {
            windowModels.forEach { win ->
                GlassDimensionRow(
                    title = win.title,
                    badgeText = win.trackQty,
                    wVal = win.glassWidthVal,
                    wPcs = win.glassWidthPcs,
                    hVal = win.glassHeightVal,
                    hPcs = win.glassHeightPcs
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Disclaimer Note
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.Check, contentDescription = "Check", tint = Color.Gray, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                LanguageManager.tr("disclaimer_text"),
                fontSize = 11.sp,
                color = Color.Gray,
                lineHeight = 16.sp
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        AluPrimaryButton(
            text = LanguageManager.tr("material_plan_btn"),
            onClick = onMaterialPlanClick
        )
        Spacer(modifier = Modifier.height(12.dp))
        AluOutlinedButton(
            text = LanguageManager.tr("download_pdf"),
            onClick = {
                val file = PdfReportGenerator.generatePdfReport(
                    context = context,
                    projectName = projectName,
                    profileName = profileName,
                    totalUnits = totalUnits,
                    projectAddress = projectAddress,
                    contactInfo = contactInfo,
                    businessName = businessName,
                    reportData = reportData,
                    addedWindows = addedWindows
                )
                if (file != null) {
                    Toast.makeText(context, LanguageManager.tr("msg_pdf_success"), Toast.LENGTH_SHORT).show()
                    PdfReportGenerator.openOrSharePdf(context, file, isShare = false)
                } else {
                    Toast.makeText(context, LanguageManager.tr("msg_pdf_failed"), Toast.LENGTH_SHORT).show()
                }
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        AluPrimaryButton(
            text = LanguageManager.tr("share_report"),
            onClick = {
                val file = PdfReportGenerator.generatePdfReport(
                    context = context,
                    projectName = projectName,
                    profileName = profileName,
                    totalUnits = totalUnits,
                    projectAddress = projectAddress,
                    contactInfo = contactInfo,
                    businessName = businessName,
                    reportData = reportData,
                    addedWindows = addedWindows
                )
                if (file != null) {
                    PdfReportGenerator.openOrSharePdf(context, file, isShare = true)
                } else {
                    Toast.makeText(context, LanguageManager.tr("msg_pdf_share_failed"), Toast.LENGTH_SHORT).show()
                }
            }
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}

// --- Helper Data Extractor ---

fun extractReportWindowModels(
    reportData: ProjectReportResponse?,
    addedWindows: List<WindowItem>
): List<ReportWindowModel> {
    val result = mutableListOf<ReportWindowModel>()

    val apiWindows = reportData?.windows
    if (!apiWindows.isNullOrEmpty()) {
        apiWindows.forEachIndexed { index, win ->
            val calc = win.calculation
            val handle = calc?.handleHeight
            val interlockH = calc?.interlockHeight
            val topSide = calc?.topAndSide

            val qtyInt = win.quantity.coerceAtLeast(1)

            val ihVal = handle?.value ?: interlockH?.value ?: 0.0

            // Handle pieces are ALWAYS 2 per window unit (2 * quantity)
            val hPcs = handle?.totalPieces ?: (2 * qtyInt)

            // Interlock pieces vary by track type (2T = 2, 3T = 4, 4T = 6 per window unit)
            val iPcs = interlockH?.totalPieces ?: run {
                val perWinI = when {
                    win.trackType.contains("THREE", ignoreCase = true) || win.trackType == "3T" -> 4
                    win.trackType.contains("FOUR", ignoreCase = true) || win.trackType == "4T" -> 6
                    else -> 2
                }
                perWinI * qtyInt
            }

            val tsVal = topSide?.value ?: 0.0
            val tsPcs = topSide?.totalPieces ?: (4 * qtyInt)

            val tbPart = calc?.parts?.firstOrNull { it.name.equals("Top & Bottom", ignoreCase = true) }
            val tbVal = tbPart?.value ?: 0.0
            val tbPcs = tbPart?.totalPieces ?: (4 * qtyInt)

            val gwPart = calc?.parts?.firstOrNull { it.name.equals("Glass Width", ignoreCase = true) }
            val gwVal = gwPart?.value ?: 0.0
            val gwPcs = gwPart?.totalPieces ?: (1 * qtyInt)

            val ghPart = calc?.parts?.firstOrNull { it.name.equals("Glass Height", ignoreCase = true) }
            val ghVal = ghPart?.value ?: 0.0
            val ghPcs = ghPart?.totalPieces ?: (1 * qtyInt)

            result.add(
                ReportWindowModel(
                    title = "${LanguageManager.tr("window_prefix")} #${index + 1}: ${win.width}\" x ${win.height}\"",
                    trackQty = "${PdfReportGenerator.formatTrackName(win.trackType)}, ${LanguageManager.tr("qty_unit")}: ${win.quantity}",
                    interlockHandleVal = ihVal,
                    handlePcs = hPcs,
                    interlockPcs = iPcs,
                    topSideVal = tsVal,
                    topSidePcs = tsPcs,
                    topBottomVal = tbVal,
                    topBottomPcs = tbPcs,
                    glassWidthVal = gwVal,
                    glassWidthPcs = gwPcs,
                    glassHeightVal = ghVal,
                    glassHeightPcs = ghPcs
                )
            )
        }
    } else if (addedWindows.isNotEmpty()) {
        addedWindows.forEachIndexed { index, item ->
            val calc = item.calculation
            val handle = calc?.handleHeight
            val interlockH = calc?.interlockHeight
            val topSide = calc?.topAndSide

            val qtyInt = (item.qty.toIntOrNull() ?: 1).coerceAtLeast(1)

            val ihVal = handle?.value ?: interlockH?.value ?: 0.0
            val hPcs = handle?.totalPieces ?: (2 * qtyInt)

            val iPcs = interlockH?.totalPieces ?: run {
                val perWinI = when {
                    item.track.contains("THREE", ignoreCase = true) || item.track == "3T" -> 4
                    item.track.contains("FOUR", ignoreCase = true) || item.track == "4T" -> 6
                    else -> 2
                }
                perWinI * qtyInt
            }

            val tsVal = topSide?.value ?: 0.0
            val tsPcs = topSide?.totalPieces ?: (4 * qtyInt)

            val tbPart = calc?.parts?.firstOrNull { it.name.equals("Top & Bottom", ignoreCase = true) }
            val tbVal = tbPart?.value ?: 0.0
            val tbPcs = tbPart?.totalPieces ?: (4 * qtyInt)

            val gwPart = calc?.parts?.firstOrNull { it.name.equals("Glass Width", ignoreCase = true) }
            val gwVal = gwPart?.value ?: 0.0
            val gwPcs = gwPart?.totalPieces ?: (1 * qtyInt)

            val ghPart = calc?.parts?.firstOrNull { it.name.equals("Glass Height", ignoreCase = true) }
            val ghVal = ghPart?.value ?: 0.0
            val ghPcs = ghPart?.totalPieces ?: (1 * qtyInt)

            result.add(
                ReportWindowModel(
                    title = "${LanguageManager.tr("window_prefix")} #${index + 1}: ${item.widthDisplay} x ${item.heightDisplay}",
                    trackQty = "${PdfReportGenerator.formatTrackName(item.track)}, ${LanguageManager.tr("qty_unit")}: ${item.qty}",
                    interlockHandleVal = ihVal,
                    handlePcs = hPcs,
                    interlockPcs = iPcs,
                    topSideVal = tsVal,
                    topSidePcs = tsPcs,
                    topBottomVal = tbVal,
                    topBottomPcs = tbPcs,
                    glassWidthVal = gwVal,
                    glassWidthPcs = gwPcs,
                    glassHeightVal = ghVal,
                    glassHeightPcs = ghPcs
                )
            )
        }
    }

    return result
}

// --- Helper UI Composables ---

@Composable
fun SectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, BorderGray),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(18.dp)
                        .background(Color(0xFF2563EB), RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = PrimaryFont
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun SinglePieceRow(
    title: String,
    badgeText: String,
    valueText: String,
    pcsText: String,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryFont,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Surface(
                color = Color(0xFFF1F5F9),
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    badgeText,
                    fontSize = 11.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.wrapContentWidth()
        ) {
            Text(valueText, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accentColor, maxLines = 1)
            Spacer(modifier = Modifier.width(6.dp))
            Text(pcsText, fontSize = 11.sp, color = Color.Gray, maxLines = 1)
        }
    }
}

@Composable
fun GlassDimensionRow(
    title: String,
    badgeText: String,
    wVal: Double,
    wPcs: Int,
    hVal: Double,
    hPcs: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryFont,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Surface(
                color = Color(0xFFF1F5F9),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    badgeText,
                    fontSize = 11.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.wrapContentWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("W: $wVal\"", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB), maxLines = 1)
                Spacer(modifier = Modifier.width(4.dp))
                Text("($wPcs ${LanguageManager.tr("pcs_unit")})", fontSize = 11.sp, color = Color.Gray, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("H: $hVal\"", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB), maxLines = 1)
                Spacer(modifier = Modifier.width(4.dp))
                Text("($hPcs ${LanguageManager.tr("pcs_unit")})", fontSize = 11.sp, color = Color.Gray, maxLines = 1)
            }
        }
    }
}

@Composable
fun ReportInfoColumn(label: String, value: String) {
    Column {
        Text(label, fontSize = 10.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PrimaryFont)
    }
}
