package `in`.jojocare.backend

data class SalaryPolicyInput(
    val salaryType: String,
    val baseAmountPaise: Long,
    val standardHoursPerDay: Int,
    val standardDaysPerMonth: Int,
    val lateDeductionPerMinutePaise: Long,
    val earlyDeductionPerMinutePaise: Long,
    val overtimeMultiplierBps: Int,
    val overtimeEnabled: Boolean,
    val fullDayThresholdBps: Int,
    val halfDayThresholdBps: Int,
    val halfDayPayBps: Int,
    val paidLeave: Boolean,
)

data class AttendanceFact(
    val counted: Boolean,
    val workedMinutes: Int,
    val scheduledMinutes: Int,
    val lateMinutes: Int,
    val earlyMinutes: Int,
)

data class LeaveFact(val days: Int, val paid: Boolean)

data class AdjustmentInput(val kind: String, val amountPaise: Long)

data class SalaryComputation(
    val basePayPaise: Long,
    val overtimePaise: Long,
    val bonusPaise: Long,
    val deductionPaise: Long,
    val advancePaise: Long,
    val latePenaltyPaise: Long,
    val earlyPenaltyPaise: Long,
    val netPaise: Long,
    val approvedFullDays: Int,
    val approvedHalfDays: Int,
    val paidLeaveDays: Int,
    val approvedMinutes: Int,
    val overtimeMinutes: Int,
    val notes: List<String>,
)

object SalaryEngine {
    fun calculate(
        policy: SalaryPolicyInput,
        facts: List<AttendanceFact>,
        leaves: List<LeaveFact>,
        adjustments: List<AdjustmentInput>,
    ): SalaryComputation {
        val hours = policy.standardHoursPerDay.coerceAtLeast(1)
        val days = policy.standardDaysPerMonth.coerceAtLeast(1)
        val daily = when (policy.salaryType) {
            "DAILY" -> policy.baseAmountPaise
            "HOURLY" -> policy.baseAmountPaise * hours
            else -> policy.baseAmountPaise / days
        }
        val hourly = when (policy.salaryType) {
            "HOURLY" -> policy.baseAmountPaise
            else -> daily / hours
        }

        var dayUnits = 0
        var fullDays = 0
        var halfDays = 0
        var approvedMinutes = 0
        var regularMinutes = 0
        var overtimeMinutes = 0
        var lateMinutes = 0
        var earlyMinutes = 0

        for (fact in facts) {
            if (!fact.counted) continue
            val scheduled = fact.scheduledMinutes.coerceAtLeast(1)
            val worked = fact.workedMinutes.coerceAtLeast(0)
            approvedMinutes += worked
            lateMinutes += fact.lateMinutes.coerceAtLeast(0)
            earlyMinutes += fact.earlyMinutes.coerceAtLeast(0)
            val regular = minOf(worked, scheduled)
            regularMinutes += regular
            if (policy.overtimeEnabled && worked > scheduled) overtimeMinutes += worked - scheduled
            val ratio = worked.toLong() * 10_000 / scheduled
            val unit = when {
                ratio >= policy.fullDayThresholdBps -> 10_000
                ratio >= policy.halfDayThresholdBps -> policy.halfDayPayBps.coerceIn(0, 10_000)
                else -> 0
            }
            dayUnits += unit
            if (unit >= 10_000) fullDays += 1
            else if (unit > 0) halfDays += 1
        }

        val paidLeaveDays = if (policy.paidLeave) leaves.filter { it.paid }.sumOf { it.days.coerceAtLeast(0) } else 0
        val leaveUnits = paidLeaveDays * 10_000
        val basePay = when (policy.salaryType) {
            "HOURLY" -> hourly * regularMinutes / 60
            "DAILY" -> daily * (dayUnits + leaveUnits) / 10_000
            else -> daily * (dayUnits + leaveUnits).coerceAtMost(days * 10_000) / 10_000
        }
        val overtimePay = if (policy.overtimeEnabled) {
            hourly * overtimeMinutes * policy.overtimeMultiplierBps.coerceAtLeast(0) / 10_000 / 60
        } else 0L

        val bonus = adjustments.filter { it.kind == "BONUS" }.sumOf { it.amountPaise.coerceAtLeast(0) }
        val deduction = adjustments.filter { it.kind == "DEDUCTION" }.sumOf { it.amountPaise.coerceAtLeast(0) }
        val advance = adjustments.filter { it.kind == "ADVANCE" }.sumOf { it.amountPaise.coerceAtLeast(0) }
        val latePenalty = lateMinutes * policy.lateDeductionPerMinutePaise.coerceAtLeast(0)
        val earlyPenalty = earlyMinutes * policy.earlyDeductionPerMinutePaise.coerceAtLeast(0)
        val raw = basePay + overtimePay + bonus - deduction - advance - latePenalty - earlyPenalty
        val notes = mutableListOf(
            "Pay uses the salary policy saved for this employee. Incomplete attendance is excluded.",
            "$fullDays full day(s), $halfDays partial day(s), $paidLeaveDays paid leave day(s).",
        )
        if (policy.salaryType == "MONTHLY") notes += "Monthly base is spread over $days standard days."
        if (overtimeMinutes > 0) notes += "Overtime $overtimeMinutes minute(s)."
        if (lateMinutes > 0 || earlyMinutes > 0) notes += "Late $lateMinutes minute(s), early departure $earlyMinutes minute(s)."
        val net = if (raw < 0) {
            notes += "Deductions were larger than earnings, so net pay was set to zero."
            0L
        } else raw

        return SalaryComputation(
            basePayPaise = basePay,
            overtimePaise = overtimePay,
            bonusPaise = bonus,
            deductionPaise = deduction,
            advancePaise = advance,
            latePenaltyPaise = latePenalty,
            earlyPenaltyPaise = earlyPenalty,
            netPaise = net,
            approvedFullDays = fullDays,
            approvedHalfDays = halfDays,
            paidLeaveDays = paidLeaveDays,
            approvedMinutes = approvedMinutes,
            overtimeMinutes = overtimeMinutes,
            notes = notes,
        )
    }
}
