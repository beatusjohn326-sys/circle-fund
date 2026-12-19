package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.Contribution
import com.example.data.isDevelopmentFund
import com.example.data.Member
import com.example.data.PdfAndShareHelper
import com.example.data.PinVerifyResult
import com.example.data.SecurityUtils
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPending
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonRejected
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldOnContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.GoldSoftContainer
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoInfo
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.launch

@Composable
fun StatusBadge(status: String, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        "COMPLETED", "ACTIVE", "APPROVED", "PASSED", "VERIFIED" -> EmeraldContainer to EmeraldVerified
        "ADMIN_VERIFIED", "UPCOMING", "OPEN", "HISTORICAL", "PAID" -> IndigoContainer to IndigoInfo
        "PENDING_SIGNATURE", "SIGNED_BY_CONTRIBUTOR", "PENDING_APPROVAL", "PENDING",
        "WAITING_FOR_CONTRIBUTIONS", "PENDING_VERIFICATION", "WAITING_FOR_FUNDS", "PAUSED" ->
            AmberContainer to AmberPending
        "REJECTED", "DISPUTED", "DEACTIVATED" -> CrimsonContainer to CrimsonRejected
        "ARCHIVED", "CLOSED" -> GoldSoftContainer to GoldOnContainer
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Text(
            text = status.replace('_', ' '),
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color = GoldPrimary,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MemberAvatar(member: Member, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val bmp = remember(member.avatarPhotoBase64) { SecurityUtils.decodeBase64Bitmap(member.avatarPhotoBase64) }
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = member.fullName,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .border(2.dp, GoldPrimary, CircleShape)
        )
    } else {
        val initials = member.avatarEmoji.ifBlank { SecurityUtils.initialsFor(member.fullName) }
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(NavyDeep, NavyElevated)))
                .border(1.5.dp, GoldPrimary, CircleShape)
        ) {
            Text(
                text = initials,
                color = GoldBright,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun LoadingStateCard(message: String = "Syncing Circle Fund...") {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = GoldPrimary)
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun EmptyStateCard(title: String, subtitle: String, icon: ImageVector) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = GoldPrimary,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ErrorStateCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CrimsonContainer),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.ErrorOutline, contentDescription = "Error", tint = CrimsonRejected)
            Spacer(modifier = Modifier.width(10.dp))
            Text(text = message, color = CrimsonRejected, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun WorkspaceErrorRecoveryCard(
    title: String,
    message: String,
    detail: String? = null,
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
    testTagPrefix: String = "workspace_recovery"
) {
    val strings = LocalAppStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, CrimsonRejected)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = title,
                    tint = CrimsonRejected,
                    modifier = Modifier.size(42.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = CrimsonRejected
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!detail.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CrimsonContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonRejected,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = NavyDeep, contentColor = PureWhite),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("${testTagPrefix}_retry_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Retry Sync", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("${testTagPrefix}_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.unlinkDeviceBtn)
                }
            }
        }
    }
}

@Composable
fun SignaturePadDialog(
    title: String,
    statementText: String,
    amountTsh: Long,
    allowEvidencePhoto: Boolean,
    requirePin: Boolean,
    onVerifyPin: suspend (String) -> PinVerifyResult,
    onDismiss: () -> Unit,
    onConfirm: (strokesSerialized: String, evidenceBase64: String?) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var statementAccepted by remember { mutableStateOf(false) }
    var evidenceBase64 by remember { mutableStateOf<String?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = SecurityUtils.compressImageToBase64(context, uri)
            if (encoded != null) {
                evidenceBase64 = encoded
            } else {
                errorMsg = "Could not compress image. Try a smaller photo."
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = NavyDeep
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = strings.appName, color = GoldBright, style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = SecurityUtils.formatTsh(amountTsh),
                            color = PureWhite,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = strings.drawSignaturePrompt,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PureWhite)
                        .border(1.5.dp, NavyPrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    currentStroke = listOf(offset)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    currentStroke = currentStroke + change.position
                                },
                                onDragEnd = {
                                    if (currentStroke.size >= 2) {
                                        strokes.add(currentStroke)
                                    }
                                    currentStroke = emptyList()
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val all = strokes.toList() + listOf(currentStroke)
                        all.forEach { pts ->
                            if (pts.size >= 2) {
                                val path = Path().apply {
                                    moveTo(pts.first().x, pts.first().y)
                                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                                }
                                drawPath(
                                    path = path,
                                    color = NavyDeep,
                                    style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = { strokes.clear(); currentStroke = emptyList() },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .testTag("clear_signature_button")
                    ) {
                        Icon(Icons.Default.Clear, contentDescription = strings.clearSignatureBtn, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.clearSignatureBtn)
                    }
                }

                if (allowEvidencePhoto) {
                    OutlinedButton(
                        onClick = {
                            com.example.auth.BackgroundLockSuppressor.suppressNextStop(60_000L)
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("attach_evidence_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = strings.attachEvidenceBtn)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (evidenceBase64 == null) strings.attachEvidenceBtn else "Evidence Photo Attached ✓")
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = statementAccepted,
                        onCheckedChange = { statementAccepted = it },
                        modifier = Modifier.testTag("signature_statement_checkbox")
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = statementText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (requirePin) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinInput = it },
                        label = { Text(strings.enterPinPrompt) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("signing_pin_input")
                    )
                }

                if (errorMsg != null) {
                    Text(text = errorMsg!!, color = CrimsonRejected, style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (strokes.isEmpty()) {
                                errorMsg = "Please draw your signature before confirming."
                                return@Button
                            }
                            if (!statementAccepted) {
                                errorMsg = "Please confirm the verification statement."
                                return@Button
                            }
                            val serialized = strokes.joinToString(";") { stroke ->
                                stroke.joinToString(" ") { "${it.x.toInt()},${it.y.toInt()}" }
                            }
                            if (requirePin) {
                                scope.launch {
                                    when (val res = onVerifyPin(pinInput)) {
                                        PinVerifyResult.Valid, PinVerifyResult.NotConfigured ->
                                            onConfirm(serialized, evidenceBase64)
                                        is PinVerifyResult.Invalid ->
                                            errorMsg = "Incorrect PIN. ${res.remainingAttempts} attempts left."
                                        is PinVerifyResult.Locked ->
                                            errorMsg = "Too many failed attempts. Locked for ${res.secondsRemaining}s."
                                    }
                                }
                            } else {
                                onConfirm(serialized, evidenceBase64)
                            }
                        },
                        modifier = Modifier.testTag("confirm_signature_button")
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Confirm")
                    }
                }
            }
        }
    }
}

@Composable
fun ReceiptDetailDialog(
    contribution: Contribution,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val qrPayload = remember(contribution) { SecurityUtils.buildSanitizedQrPayload(contribution) }
    var qrBitmap by remember(qrPayload) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(qrPayload) {
        qrBitmap = PdfAndShareHelper.generateQrBitmap(qrPayload, 280)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NavyDeep
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.circle_fund_icon_1797067432307),
                            contentDescription = strings.appName,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.digitalReceiptTitle, color = PureWhite, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${contribution.receiptCode} • ${contribution.status}", color = GoldBright, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                ReceiptRow("Round", contribution.roundName)
                if (contribution.isDevelopmentFund()) {
                    ReceiptRow("Category", "GROUP DEVELOPMENT FUND (TSh 50,000 / member)")
                }
                ReceiptRow("Contributor", contribution.contributorName)
                ReceiptRow("Recipient", contribution.recipientName)
                ReceiptRow("Amount", SecurityUtils.formatTsh(contribution.amount))
                ReceiptRow("Method", contribution.paymentMethod)
                ReceiptRow("TX ID", contribution.id)
                if (contribution.referenceNote.isNotBlank()) {
                    ReceiptRow("Reference", contribution.referenceNote)
                }

                HorizontalDivider()

                VerificationStepLine(
                    "1. Contributor Signed",
                    contribution.contributorSigned,
                    contribution.contributorSignedAtLabel
                )
                VerificationStepLine(
                    "2. Admin Verified (${contribution.adminVerifierName.ifBlank { "Pending" }})",
                    contribution.adminVerified,
                    contribution.adminVerifiedAtLabel
                )
                VerificationStepLine(
                    if (contribution.isDevelopmentFund()) "3. Group Dev Fund Ledger Confirmed (Admin)" else "3. Recipient Confirmed",
                    contribution.recipientConfirmed,
                    contribution.recipientConfirmedAtLabel
                )

                val evidenceBmp = remember(contribution.evidenceBase64) {
                    SecurityUtils.decodeBase64Bitmap(contribution.evidenceBase64)
                }
                if (evidenceBmp != null) {
                    Text("Attached Payment Evidence", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Image(
                        bitmap = evidenceBmp.asImageBitmap(),
                        contentDescription = "Payment evidence",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }

                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(
                                bitmap = qrBitmap!!.asImageBitmap(),
                                contentDescription = "Receipt verification QR code",
                                modifier = Modifier
                                    .size(150.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, GoldPrimary, RoundedCornerShape(10.dp))
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Sanitized Verification QR (Zero PII)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val pdf = PdfAndShareHelper.generateReceiptPdf(context, contribution)
                            PdfAndShareHelper.shareFile(
                                context,
                                pdf,
                                "application/pdf",
                                strings.exportPdfBtn,
                                "CIRCLE FUND Receipt ${contribution.receiptCode} - ${SecurityUtils.formatTsh(contribution.amount)}"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_receipt_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = strings.exportPdfBtn, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.exportPdfBtn, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val categoryLine = if (contribution.isDevelopmentFund()) {
                                "Category: GROUP DEVELOPMENT FUND (Separated from member payouts)\n"
                            } else ""
                            val summary = """
                                CIRCLE FUND — Digital Receipt (${contribution.receiptCode})
                                Round: ${contribution.roundName}
                                ${categoryLine}Contributor: ${contribution.contributorName}
                                Recipient: ${contribution.recipientName}
                                Amount: ${SecurityUtils.formatTsh(contribution.amount)}
                                Status: ${contribution.status}
                                Verify Code: ${contribution.receiptCode}
                            """.trimIndent()
                            PdfAndShareHelper.shareText(context, strings.shareWhatsAppBtn, summary)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_receipt_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = strings.shareWhatsAppBtn, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.shareWhatsAppBtn, maxLines = 1)
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) { Text("Close") }
            }
        }
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VerificationStepLine(label: String, done: Boolean, timestampLabel: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = label,
            tint = if (done) EmeraldVerified else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(text = label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            if (done && timestampLabel.isNotBlank()) {
                Text(text = timestampLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun QrVerifierDialog(
    contributions: List<Contribution>,
    onVerify: (String) -> Contribution?,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var query by remember { mutableStateOf("") }
    var matched by remember { mutableStateOf<Contribution?>(null) }
    var searched by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.QrCode2, contentDescription = strings.verifyQrBtn, tint = GoldPrimary) },
        title = { Text(strings.verifyQrBtn) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste a Receipt Code (e.g., CF-HIST-R1) or scanned QR JSON payload to verify authenticity without exposing private member data.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; searched = false },
                    label = { Text("Receipt Code or QR Payload") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qr_verify_input")
                )
                if (searched) {
                    if (matched != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldContainer
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("VALID CIRCLE FUND RECEIPT ✓", color = EmeraldVerified, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                Text("Code: ${matched!!.receiptCode}", style = MaterialTheme.typography.bodySmall)
                                Text("${matched!!.contributorName} -> ${matched!!.recipientName}", style = MaterialTheme.typography.bodySmall)
                                Text("Amount: ${SecurityUtils.formatTsh(matched!!.amount)} (${matched!!.status})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Text("No matching Circle Fund receipt found (${contributions.size} records checked).", color = CrimsonRejected, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    matched = onVerify(query)
                    searched = true
                },
                modifier = Modifier.testTag("qr_verify_submit_button")
            ) {
                Text("Verify")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
