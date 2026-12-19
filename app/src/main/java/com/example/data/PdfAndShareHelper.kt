package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

object PdfAndShareHelper {

    private fun fitText(text: String, paint: Paint, maxWidth: Float): String {
        val clean = text.replace('\n', ' ').trim()
        if (paint.measureText(clean) <= maxWidth) return clean
        val ellipsis = "..."
        var end = clean.length
        while (end > 0 && paint.measureText(clean.substring(0, end) + ellipsis) > maxWidth) {
            end -= 1
        }
        return if (end > 0) clean.substring(0, end) + ellipsis else clean.take(1)
    }

    fun generateQrBitmap(content: String, sizePx: Int = 360): Bitmap? {
        return try {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bmp.setPixel(x, y, if (matrix[x, y]) Color.parseColor("#0B1F3A") else Color.WHITE)
                }
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    fun buildReceiptLines(contribution: Contribution): List<Pair<String, String>> = buildList {
        add("Receipt Code:" to contribution.receiptCode)
        add("Transaction ID:" to contribution.id)
        add("Round:" to contribution.roundName)
        if (contribution.isDevelopmentFund()) {
            add("Fund Category:" to "ROUND 4 — GROUP DEVELOPMENT FUND (TSh 50,000 / member)")
            add("Fund Isolation:" to "Separated from individual beneficiary payouts")
        }
        add("Contributor:" to contribution.contributorName)
        add("Recipient:" to contribution.recipientName)
        add("Amount:" to SecurityUtils.formatTsh(contribution.amount))
        add("Payment Method:" to contribution.paymentMethod)
        add("Verification Status:" to contribution.status)
        if (contribution.referenceNote.isNotBlank()) {
            add("Reference Note:" to contribution.referenceNote.take(50))
        }
    }

    fun buildFinancialReportSections(
        members: List<Member>,
        rounds: List<Round>,
        contributions: List<Contribution>,
        expenses: List<DevFundExpense>
    ): FinancialReportLines {
        val payoutContribs = contributions.filter { !it.isDevelopmentFund() }
        val completedPayoutTotal = payoutContribs.filter { it.status == ContributionStatus.COMPLETED.name }.sumOf { it.amount }
        val adminVerifiedOnly = contributions.filter { it.status == ContributionStatus.ADMIN_VERIFIED.name }.sumOf { it.amount }
        val signedOnly = contributions.filter { it.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name }.sumOf { it.amount }
        val pendingSign = contributions.filter { it.status == ContributionStatus.PENDING_SIGNATURE.name }.sumOf { it.amount }
        val devSummary = DevelopmentFundCalculator.computeSummary(members, rounds, contributions, expenses)

        val statusLines = listOf(
            "• Member Payouts Completed (Excludes Dev Fund): ${SecurityUtils.formatTsh(completedPayoutTotal)}",
            "• Group Development Fund Verified Inflow: ${SecurityUtils.formatTsh(devSummary.verifiedTotalAmount)}",
            "• Admin Verified (Awaiting Final Lock): ${SecurityUtils.formatTsh(adminVerifiedOnly)}",
            "• Signed / Paid (Awaiting Admin Verification): ${SecurityUtils.formatTsh(signedOnly)}",
            "• Pending Signature: ${SecurityUtils.formatTsh(pendingSign)}"
        )

        val memberPayoutLines = MemberOrder.sortedFoundingFirst(members).map { member ->
            val contributed = payoutContribs.filter { it.contributorMemberId == member.id && it.status == ContributionStatus.COMPLETED.name }.sumOf { it.amount }
            val received = payoutContribs.filter { it.recipientMemberId == member.id && it.status == ContributionStatus.COMPLETED.name }.sumOf { it.amount }
            "• ${member.fullName} (@${member.username}): Payout Contributed ${SecurityUtils.formatTsh(contributed)} | Received ${SecurityUtils.formatTsh(received)}"
        }

        val roundLines = rounds.sortedBy { it.roundNumber }.map { r ->
            val isDev = r.isDevelopmentFund()
            val effectiveTarget = if (isDev && r.roundNumber == 4L) devSummary.expectedTotal else r.targetAmount
            val collected = contributions.filter {
                it.roundId == r.id &&
                    (it.status == ContributionStatus.COMPLETED.name || (isDev && it.status == ContributionStatus.ADMIN_VERIFIED.name))
            }.sumOf { it.amount }
            "• R${r.roundNumber}: ${r.roundName} [${r.status}] — ${SecurityUtils.formatTsh(collected)} / ${SecurityUtils.formatTsh(effectiveTarget)}"
        }

        val devFundLines = buildList {
            add("• Formula: ${devSummary.registeredMemberCount} registered members × ${SecurityUtils.formatTsh(devSummary.perMemberContribution)} = ${SecurityUtils.formatTsh(devSummary.expectedTotal)}")
            add("• Verified: ${SecurityUtils.formatTsh(devSummary.verifiedTotalAmount)} | Paid: ${SecurityUtils.formatTsh(devSummary.paidAwaitingAdminAmount)} | Remaining: ${SecurityUtils.formatTsh(devSummary.remainingToExpected)}")
            add("• Approved Spent: ${SecurityUtils.formatTsh(devSummary.approvedSpent)} | Net Dev Fund Balance: ${SecurityUtils.formatTsh(devSummary.netFundBalance)}")
            devSummary.memberRows.forEach { row ->
                val txNote = row.contribution?.receiptCode?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                add("  - ${row.member.fullName}: ${SecurityUtils.formatTsh(row.expectedAmount)} — ${row.status.name}$txNote")
            }
        }

        return FinancialReportLines(
            statusLines = statusLines,
            memberPayoutLines = memberPayoutLines,
            roundLines = roundLines,
            devFundLines = devFundLines
        )
    }

    data class FinancialReportLines(
        val statusLines: List<String>,
        val memberPayoutLines: List<String>,
        val roundLines: List<String>,
        val devFundLines: List<String>
    )

    fun generateReceiptPdf(context: Context, contribution: Contribution): File {
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            val navyPaint = Paint().apply { color = Color.parseColor("#0B1F3A") }
            val goldPaint = Paint().apply { color = Color.parseColor("#C9A227"); strokeWidth = 3f }
            val titlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subtitlePaint = Paint().apply {
                color = Color.parseColor("#F5DF98")
                textSize = 12f
            }
            val headingPaint = Paint().apply {
                color = Color.parseColor("#0B1F3A")
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val labelPaint = Paint().apply {
                color = Color.parseColor("#475569")
                textSize = 12f
            }
            val valuePaint = Paint().apply {
                color = Color.parseColor("#0F172A")
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val verifiedPaint = Paint().apply {
                color = Color.parseColor("#0E9F6E")
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            // Header banner
            canvas.drawRect(0f, 0f, 595f, 110f, navyPaint)
            canvas.drawLine(0f, 110f, 595f, 110f, goldPaint)
            canvas.drawText("CIRCLE FUND", 40f, 52f, titlePaint)
            canvas.drawText("Together We Grow.  |  Official Digital Receipt", 40f, 78f, subtitlePaint)

            var y = 150f
            canvas.drawText("TRANSACTION SUMMARY", 40f, y, headingPaint)
            y += 28f

            buildReceiptLines(contribution).forEach { (label, value) ->
                canvas.drawText(fitText(label, labelPaint, 170f), 40f, y, labelPaint)
                canvas.drawText(fitText(value, valuePaint, 335f), 220f, y, valuePaint)
                y += 24f
            }

            y += 14f
            canvas.drawLine(40f, y, 555f, y, goldPaint)
            y += 30f

            canvas.drawText("VERIFICATION & SIGNATURES", 40f, y, headingPaint)
            y += 26f
            canvas.drawText(
                fitText("1. Contributor Signature: ${if (contribution.contributorSigned) "CONFIRMED (${contribution.contributorSignedAtLabel})" else "PENDING"}", if (contribution.contributorSigned) verifiedPaint else labelPaint, 515f),
                40f, y, if (contribution.contributorSigned) verifiedPaint else labelPaint
            )
            y += 22f
            canvas.drawText(
                fitText("2. Admin Verification: ${if (contribution.adminVerified) "VERIFIED by ${contribution.adminVerifierName} (${contribution.adminVerifiedAtLabel})" else "PENDING"}", if (contribution.adminVerified) verifiedPaint else labelPaint, 515f),
                40f, y, if (contribution.adminVerified) verifiedPaint else labelPaint
            )
            y += 22f
            val step3Label = if (contribution.isDevelopmentFund()) {
                "3. Group Dev Fund Ledger Confirmation (Admin Only)"
            } else {
                "3. Recipient Acknowledgment"
            }
            canvas.drawText(
                fitText("$step3Label: ${if (contribution.recipientConfirmed) "CONFIRMED (${contribution.recipientConfirmedAtLabel})" else "PENDING"}", if (contribution.recipientConfirmed) verifiedPaint else labelPaint, 515f),
                40f, y, if (contribution.recipientConfirmed) verifiedPaint else labelPaint
            )
            y += 32f

            val qrBmp = generateQrBitmap(SecurityUtils.buildSanitizedQrPayload(contribution), 180)
            if (qrBmp != null) {
                canvas.drawBitmap(qrBmp, 40f, y, null)
                canvas.drawText("Scan QR to verify receipt integrity", 235f, y + 40f, labelPaint)
                canvas.drawText("Code: ${contribution.receiptCode}", 235f, y + 62f, valuePaint)
            }

            doc.finishPage(page)
            val file = File(context.cacheDir, "CircleFund_Receipt_${contribution.receiptCode}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            return file
        } finally {
            doc.close()
        }
    }

    fun generateFinancialReportPdf(
        context: Context,
        groupName: String,
        cycleTitle: String,
        members: List<Member>,
        rounds: List<Round>,
        contributions: List<Contribution>,
        expenses: List<DevFundExpense>
    ): File {
        val doc = PdfDocument()
        try {
            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
            var canvas = page.canvas

            val navyPaint = Paint().apply { color = Color.parseColor("#0B1F3A") }
            val goldPaint = Paint().apply { color = Color.parseColor("#C9A227"); strokeWidth = 2.5f }
            val titlePaint = Paint().apply {
                color = Color.WHITE; textSize = 22f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subtitlePaint = Paint().apply { color = Color.parseColor("#F5DF98"); textSize = 12f }
            val headingPaint = Paint().apply {
                color = Color.parseColor("#0B1F3A"); textSize = 14f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint().apply { color = Color.parseColor("#1E293B"); textSize = 11f }

            canvas.drawRect(0f, 0f, 595f, 96f, navyPaint)
            canvas.drawLine(0f, 96f, 595f, 96f, goldPaint)
            canvas.drawText(fitText("$groupName — FINANCIAL REPORT", titlePaint, 515f), 40f, 46f, titlePaint)
            canvas.drawText(fitText("$cycleTitle  |  Generated ${SecurityUtils.nowLabel()}", subtitlePaint, 515f), 40f, 72f, subtitlePaint)

            var y = 130f
            fun ensureSpace(needed: Float = 26f) {
                if (y + needed > 790f) {
                    doc.finishPage(page)
                    pageNumber += 1
                    page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
                    canvas = page.canvas
                    y = 52f
                }
            }

            val sections = buildFinancialReportSections(members, rounds, contributions, expenses)

            canvas.drawText("1. STATUS BREAKDOWN (STRICT SEPARATION)", 40f, y, headingPaint); y += 20f
            sections.statusLines.forEach { line ->
                ensureSpace()
                canvas.drawText(fitText(line, bodyPaint, 507f), 48f, y, bodyPaint); y += 17f
            }
            y += 7f

            ensureSpace(50f)
            canvas.drawText("2. INDIVIDUAL MEMBER BENEFICIARY PAYOUTS (ROUNDS 1–3)", 40f, y, headingPaint); y += 20f
            sections.memberPayoutLines.forEach { line ->
                ensureSpace()
                canvas.drawText(fitText(line, bodyPaint, 507f), 48f, y, bodyPaint); y += 17f
            }

            y += 10f
            ensureSpace(50f)
            canvas.drawText("3. ROUNDS OVERVIEW", 40f, y, headingPaint); y += 20f
            sections.roundLines.forEach { line ->
                ensureSpace()
                canvas.drawText(fitText(line, bodyPaint, 507f), 48f, y, bodyPaint); y += 17f
            }

            y += 10f
            ensureSpace(90f)
            canvas.drawText("4. ROUND 4 — GROUP DEVELOPMENT FUND (TSH 50,000 / MEMBER)", 40f, y, headingPaint); y += 20f
            sections.devFundLines.forEach { line ->
                ensureSpace()
                canvas.drawText(fitText(line, bodyPaint, 507f), 48f, y, bodyPaint); y += 16f
            }

            doc.finishPage(page)
            val file = File(context.cacheDir, "CircleFund_Report_${SecurityUtils.todayLabel()}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            return file
        } finally {
            doc.close()
        }
    }

    fun exportBackupJsonFile(
        context: Context,
        members: List<Member>,
        cycles: List<Cycle>,
        rounds: List<Round>,
        contributions: List<Contribution>,
        expenses: List<DevFundExpense>,
        auditLogs: List<AuditLog>
    ): File {
        val devSummary = DevelopmentFundCalculator.computeSummary(members, rounds, contributions, expenses)
        val root = JSONObject().apply {
            put("app", "CIRCLE FUND")
            put("exportedAt", SecurityUtils.nowLabel())
            put("members", JSONArray(members.map { m ->
                JSONObject().put("id", m.id).put("fullName", m.fullName).put("username", m.username).put("role", m.role).put("status", m.status)
            }))
            put("cycles", JSONArray(cycles.map { c ->
                JSONObject().put("id", c.id).put("cycleNumber", c.cycleNumber).put("title", c.title).put("status", c.status)
            }))
            put("rounds", JSONArray(rounds.map { r ->
                JSONObject().put("id", r.id).put("roundNumber", r.roundNumber).put("roundName", r.roundName).put("roundType", r.roundType).put("targetAmount", r.targetAmount).put("perMemberTarget", r.perMemberTarget).put("amountCollected", r.amountCollected).put("status", r.status)
            }))
            put("contributions", JSONArray(contributions.map { c ->
                JSONObject().put("id", c.id).put("receiptCode", c.receiptCode).put("roundId", c.roundId).put("contributor", c.contributorName).put("recipient", c.recipientName).put("isDevelopmentFund", c.isDevelopmentFund()).put("amount", c.amount).put("status", c.status)
            }))
            put("round4DevelopmentFund", JSONObject().apply {
                put("registeredMembers", devSummary.registeredMemberCount)
                put("perMemberTsh", devSummary.perMemberContribution)
                put("expectedTotal", devSummary.expectedTotal)
                put("verifiedTotal", devSummary.verifiedTotalAmount)
                put("paidAwaitingAdmin", devSummary.paidAwaitingAdminAmount)
                put("approvedSpent", devSummary.approvedSpent)
                put("netFundBalance", devSummary.netFundBalance)
                put("memberStatuses", JSONArray(devSummary.memberRows.map { row ->
                    JSONObject()
                        .put("memberId", row.member.id)
                        .put("fullName", row.member.fullName)
                        .put("expectedAmount", row.expectedAmount)
                        .put("status", row.status.name)
                }))
            })
            put("devFundExpenses", JSONArray(expenses.map { e ->
                JSONObject().put("id", e.id).put("amount", e.amount).put("description", e.description).put("status", e.status)
            }))
            put("auditLogCount", auditLogs.size)
        }
        val file = File(context.cacheDir, "CircleFund_Backup_${SecurityUtils.todayLabel()}.json")
        file.writeText(root.toString(2))
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String, textMessage: String? = null) {
        com.example.auth.BackgroundLockSuppressor.suppressNextStop(60_000L)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (!textMessage.isNullOrBlank()) {
                putExtra(Intent.EXTRA_TEXT, textMessage)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun shareText(context: Context, title: String, text: String) {
        com.example.auth.BackgroundLockSuppressor.suppressNextStop(60_000L)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
