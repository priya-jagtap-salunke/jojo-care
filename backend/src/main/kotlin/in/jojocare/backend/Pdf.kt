package `in`.jojocare.backend

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font

fun salarySlipPdf(slip: SlipDto): ByteArray {
    val lines = listOf(
        "JOJO CARE",
        "Salary slip",
        "Employee: ${slip.employeeName}",
        "Period: ${slip.month}/${slip.year}  Status: ${slip.runStatus}",
        "Policy: ${slip.policyName} (${slip.salaryType})",
        "Full days: ${slip.approvedFullDays}   Partial days: ${slip.approvedHalfDays}   Paid leave: ${slip.paidLeaveDays}",
        "Approved minutes: ${slip.approvedMinutes}   Overtime minutes: ${slip.overtimeMinutes}",
        "Base: ${inr(slip.basePayPaise)}",
        "Overtime: ${inr(slip.overtimePaise)}",
        "Bonus: ${inr(slip.bonusPaise)}",
        "Deductions: ${inr(slip.deductionPaise)}",
        "Advance: ${inr(slip.advancePaise)}",
        "Late penalty: ${inr(slip.latePenaltyPaise)}",
        "Early departure: ${inr(slip.earlyPenaltyPaise)}",
        "Net pay: ${inr(slip.netPaise)}",
        "Notes:",
    ) + slip.notes.split('\n')
    PDDocument().use { doc ->
        val page = PDPage()
        doc.addPage(page)
        PDPageContentStream(doc, page).use { stream ->
            var y = 760f
            lines.map { it.replace("₹", "INR ").take(95) }.forEach { line ->
                stream.beginText()
                stream.setFont(if (line == "JOJO CARE") PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA, if (line == "JOJO CARE") 18f else 11f)
                stream.newLineAtOffset(48f, y)
                stream.showText(line.ifBlank { " " })
                stream.endText()
                y -= 18f
            }
        }
        val out = java.io.ByteArrayOutputStream()
        doc.save(out)
        return out.toByteArray()
    }
}
