package `in`.jojocare.backend

import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.update
import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun listPolicies(): List<PolicyDto> = dbTx { Policies.select { Policies.name neq "" }.map { toPolicyDto(it) } }

fun savePolicy(actorId: String, id: String?, body: PolicyWrite): PolicyDto = dbTx {
    if (body.salaryType !in setOf("MONTHLY", "DAILY", "HOURLY")) bad("Salary type must be monthly, daily, or hourly.")
    if (body.baseAmountPaise < 0) bad("Base pay cannot be negative.")
    if (body.standardDaysPerMonth !in 1..31 || body.standardHoursPerDay !in 1..24) bad("Check the standard days and hours.")
    if (body.fullDayThresholdBps !in 1..10_000 || body.halfDayThresholdBps !in 0..10_000) bad("Day thresholds must be between 0 and 100 percent.")
    val name = Validate.text(body.name, "Policy name", max = 160)
    if (body.isDefault) {
        Policies.update({ Policies.isDefault eq true }) { it[isDefault] = false }
    }
    val idValue = id ?: newId()
    if (id == null) {
        Policies.insert {
            it[Policies.id] = idValue
            fillPolicy(it, body, name)
        }
    } else {
        if (Policies.select { Policies.id eq id }.empty()) notFound("Policy not found.")
        Policies.update({ Policies.id eq id }) { fillPolicy(it, body, name) }
    }
    if (Policies.select { Policies.isDefault eq true }.empty()) {
        Policies.update({ Policies.id eq idValue }) { it[isDefault] = true }
    }
    audit(actorId, "POLICY_UPDATE", "policy", idValue, name)
    toPolicyDto(Policies.select { Policies.id eq idValue }.single())
}

private fun fillPolicy(it: org.jetbrains.exposed.sql.statements.UpdateBuilder<*>, body: PolicyWrite, name: String) {
    it[Policies.name] = name
    it[Policies.isDefault] = body.isDefault
    it[Policies.salaryType] = body.salaryType
    it[Policies.baseAmountPaise] = body.baseAmountPaise
    it[Policies.standardHoursPerDay] = body.standardHoursPerDay
    it[Policies.standardDaysPerMonth] = body.standardDaysPerMonth
    it[Policies.graceMinutes] = body.graceMinutes.coerceAtLeast(0)
    it[Policies.lateDeductionPerMinutePaise] = body.lateDeductionPerMinutePaise.coerceAtLeast(0)
    it[Policies.earlyDeductionPerMinutePaise] = body.earlyDeductionPerMinutePaise.coerceAtLeast(0)
    it[Policies.overtimeMultiplierBps] = body.overtimeMultiplierBps.coerceAtLeast(0)
    it[Policies.overtimeEnabled] = body.overtimeEnabled
    it[Policies.fullDayThresholdBps] = body.fullDayThresholdBps
    it[Policies.halfDayThresholdBps] = body.halfDayThresholdBps
    it[Policies.halfDayPayBps] = body.halfDayPayBps.coerceIn(0, 10_000)
    it[Policies.includePendingComplete] = body.includePendingComplete
    it[Policies.paidLeave] = body.paidLeave
    it[Policies.active] = body.active
}

fun listAdjustments(year: Int, month: Int): List<AdjustmentDto> = dbTx {
    Adjustments.select { (Adjustments.periodYear eq year) and (Adjustments.periodMonth eq month) }.map { toAdjustment(it) }
}

fun addAdjustment(actorId: String, body: AdjustmentWrite): AdjustmentDto = dbTx {
    if (body.kind !in setOf("BONUS", "DEDUCTION", "ADVANCE")) bad("Kind must be bonus, deduction, or advance.")
    if (body.amountPaise <= 0) bad("Amount must be greater than zero.")
    if (body.month !in 1..12) bad("Month must be from 1 to 12.")
    if (Employees.select { Employees.id eq body.employeeId }.empty()) notFound("Employee not found.")
    val idValue = newId()
    Adjustments.insert {
        it[id] = idValue
        it[employeeId] = body.employeeId
        it[periodYear] = body.year
        it[periodMonth] = body.month
        it[kind] = body.kind
        it[amountPaise] = body.amountPaise
        it[note] = body.note.trim().take(400)
        it[createdAt] = epochMs()
    }
    audit(actorId, "PAYROLL_ADJUST", "adjustment", idValue, "${body.kind} ${inr(body.amountPaise)}")
    toAdjustment(Adjustments.select { Adjustments.id eq idValue }.single())
}

private fun toAdjustment(row: org.jetbrains.exposed.sql.ResultRow) = AdjustmentDto(
    id = row[Adjustments.id],
    employeeId = row[Adjustments.employeeId],
    employeeName = userName(row[Adjustments.employeeId]),
    year = row[Adjustments.periodYear],
    month = row[Adjustments.periodMonth],
    kind = row[Adjustments.kind],
    amountPaise = row[Adjustments.amountPaise],
    note = row[Adjustments.note],
    createdAt = row[Adjustments.createdAt],
)

fun listPayroll(): List<PayrollRunDto> = dbTx {
    PayrollRuns.select { PayrollRuns.createdAt greater 0 }.map { run ->
        val slips = Slips.select { Slips.runId eq run[PayrollRuns.id] }.toList()
        PayrollRunDto(
            id = run[PayrollRuns.id],
            year = run[PayrollRuns.periodYear],
            month = run[PayrollRuns.periodMonth],
            status = run[PayrollRuns.status],
            createdAt = run[PayrollRuns.createdAt],
            approvedAt = run[PayrollRuns.approvedAt],
            slipCount = slips.size,
            totalNetPaise = slips.sumOf { it[Slips.netPaise] },
        )
    }.sortedByDescending { it.year * 100 + it.month }
}

fun calculatePayroll(actorId: String, year: Int, month: Int): PayrollRunDto = dbTx {
    if (month !in 1..12 || year !in 2024..2100) bad("Choose a valid month.")
    val existing = PayrollRuns.select { (PayrollRuns.periodYear eq year) and (PayrollRuns.periodMonth eq month) }.singleOrNull()
    if (existing != null && existing[PayrollRuns.status] == "APPROVED") {
        bad("This month is already approved. Approved payroll is locked.")
    }
    val runId = existing?.get(PayrollRuns.id) ?: newId()
    if (existing == null) {
        PayrollRuns.insert {
            it[id] = runId
            it[periodYear] = year
            it[periodMonth] = month
            it[status] = "DRAFT"
            it[createdAt] = epochMs()
            it[approvedAt] = null
            it[approvedBy] = null
        }
    } else {
        Slips.deleteWhere { Slips.runId eq runId }
    }
    val start = LocalDate.of(year, month, 1)
    val end = start.plusMonths(1).minusDays(1)
    Users.select { (Users.role eq "EMPLOYEE") and (Users.status eq "ACTIVE") }.forEach { user ->
        val slip = computeSlip(user[Users.id], user[Users.fullName], year, month, start, end, runId, "DRAFT")
        insertSlip(slip)
    }
    audit(actorId, "PAYROLL_CALCULATE", "payroll", runId, "$year-$month")
    listPayroll().first { it.id == runId }
}

private data class SlipDraft(val dto: SlipDto)

private fun computeSlip(
    employeeId: String,
    employeeName: String,
    year: Int,
    month: Int,
    start: LocalDate,
    end: LocalDate,
    runId: String,
    runStatus: String,
): SlipDto {
    val emp = Employees.select { Employees.id eq employeeId }.single()
    val policy = policyRow(employeeId)
    val facts = Attendance.select {
        (Attendance.employeeId eq employeeId) and (Attendance.workDate greaterEq start.toString()) and (Attendance.workDate lessEq end.toString())
    }.map { row ->
        val counted = row[Attendance.status] == "COMPLETE" && (
            row[Attendance.reviewStatus] == "APPROVED" ||
                (policy[Policies.includePendingComplete] && row[Attendance.reviewStatus] == "PENDING")
            )
        AttendanceFact(counted, row[Attendance.workedMinutes], row[Attendance.scheduledMinutes].coerceAtLeast(1), row[Attendance.lateMinutes], row[Attendance.earlyMinutes])
    }
    val leaves = Leaves.select { (Leaves.employeeId eq employeeId) and (Leaves.status eq "APPROVED") }.mapNotNull { row ->
        val from = maxOf(LocalDate.parse(row[Leaves.startDate]), start)
        val to = minOf(LocalDate.parse(row[Leaves.endDate]), end)
        if (from.isAfter(to)) null else LeaveFact((ChronoUnit.DAYS.between(from, to) + 1).toInt(), policy[Policies.paidLeave] && row[Leaves.type] != "UNPAID")
    }
    val adjustments = Adjustments.select {
        (Adjustments.employeeId eq employeeId) and (Adjustments.periodYear eq year) and (Adjustments.periodMonth eq month)
    }.map { AdjustmentInput(it[Adjustments.kind], it[Adjustments.amountPaise]) }
    val result = SalaryEngine.calculate(policyInput(policy, emp[Employees.baseAmountOverride]), facts, leaves, adjustments)
    val overrides = Attendance.select {
        (Attendance.employeeId eq employeeId) and (Attendance.workDate greaterEq start.toString()) and (Attendance.workDate lessEq end.toString()) and (Attendance.adminOverride eq true)
    }.count()
    val notes = result.notes.toMutableList()
    if (overrides > 0) notes += "$overrides day(s) include an admin correction."
    return SlipDto(
        id = newId(),
        runId = runId,
        employeeId = employeeId,
        employeeName = employeeName,
        year = year,
        month = month,
        runStatus = runStatus,
        salaryType = policy[Policies.salaryType],
        policyName = policy[Policies.name],
        basePayPaise = result.basePayPaise,
        overtimePaise = result.overtimePaise,
        bonusPaise = result.bonusPaise,
        deductionPaise = result.deductionPaise,
        advancePaise = result.advancePaise,
        latePenaltyPaise = result.latePenaltyPaise,
        earlyPenaltyPaise = result.earlyPenaltyPaise,
        netPaise = result.netPaise,
        approvedFullDays = result.approvedFullDays,
        approvedHalfDays = result.approvedHalfDays,
        paidLeaveDays = result.paidLeaveDays,
        approvedMinutes = result.approvedMinutes,
        overtimeMinutes = result.overtimeMinutes,
        notes = notes.joinToString("\n"),
    )
}

private fun insertSlip(slip: SlipDto) {
    Slips.insert {
        it[id] = slip.id
        it[runId] = slip.runId
        it[employeeId] = slip.employeeId
        it[employeeName] = slip.employeeName
        it[salaryType] = slip.salaryType
        it[policyName] = slip.policyName
        it[basePayPaise] = slip.basePayPaise
        it[overtimePaise] = slip.overtimePaise
        it[bonusPaise] = slip.bonusPaise
        it[deductionPaise] = slip.deductionPaise
        it[advancePaise] = slip.advancePaise
        it[latePenaltyPaise] = slip.latePenaltyPaise
        it[earlyPenaltyPaise] = slip.earlyPenaltyPaise
        it[netPaise] = slip.netPaise
        it[approvedFullDays] = slip.approvedFullDays
        it[approvedHalfDays] = slip.approvedHalfDays
        it[paidLeaveDays] = slip.paidLeaveDays
        it[approvedMinutes] = slip.approvedMinutes
        it[overtimeMinutes] = slip.overtimeMinutes
        it[notes] = slip.notes
    }
}

fun slipsForRun(runId: String): List<SlipDto> = dbTx {
    val run = PayrollRuns.select { PayrollRuns.id eq runId }.singleOrNull() ?: notFound()
    Slips.select { Slips.runId eq runId }.map { toSlip(it, run) }
}

fun toSlip(row: org.jetbrains.exposed.sql.ResultRow, run: org.jetbrains.exposed.sql.ResultRow) = SlipDto(
    id = row[Slips.id],
    runId = row[Slips.runId],
    employeeId = row[Slips.employeeId],
    employeeName = row[Slips.employeeName],
    year = run[PayrollRuns.periodYear],
    month = run[PayrollRuns.periodMonth],
    runStatus = run[PayrollRuns.status],
    salaryType = row[Slips.salaryType],
    policyName = row[Slips.policyName],
    basePayPaise = row[Slips.basePayPaise],
    overtimePaise = row[Slips.overtimePaise],
    bonusPaise = row[Slips.bonusPaise],
    deductionPaise = row[Slips.deductionPaise],
    advancePaise = row[Slips.advancePaise],
    latePenaltyPaise = row[Slips.latePenaltyPaise],
    earlyPenaltyPaise = row[Slips.earlyPenaltyPaise],
    netPaise = row[Slips.netPaise],
    approvedFullDays = row[Slips.approvedFullDays],
    approvedHalfDays = row[Slips.approvedHalfDays],
    paidLeaveDays = row[Slips.paidLeaveDays],
    approvedMinutes = row[Slips.approvedMinutes],
    overtimeMinutes = row[Slips.overtimeMinutes],
    notes = row[Slips.notes],
)

fun approvePayroll(actorId: String, runId: String): PayrollRunDto = dbTx {
    val run = PayrollRuns.select { PayrollRuns.id eq runId }.singleOrNull() ?: notFound()
    if (run[PayrollRuns.status] == "APPROVED") bad("This payroll is already approved.")
    PayrollRuns.update({ PayrollRuns.id eq runId }) {
        it[status] = "APPROVED"
        it[approvedAt] = epochMs()
        it[approvedBy] = actorId
    }
    Slips.select { Slips.runId eq runId }.forEach { slip ->
        notify(slip[Slips.employeeId], "Salary slip ready", "Your salary for ${run[PayrollRuns.periodMonth]}/${run[PayrollRuns.periodYear]} has been approved.")
    }
    audit(actorId, "PAYROLL_APPROVE", "payroll", runId, "")
    listPayroll().first { it.id == runId }
}

fun salarySummary(employeeId: String): SalarySummary = dbTx {
    val policy = toPolicyDto(policyRow(employeeId))
    val slips = Slips.select { Slips.employeeId eq employeeId }.mapNotNull { row ->
        val run = PayrollRuns.select { PayrollRuns.id eq row[Slips.runId] }.singleOrNull() ?: return@mapNotNull null
        if (run[PayrollRuns.status] != "APPROVED") null else toSlip(row, run)
    }
    val adjustments = Adjustments.select { Adjustments.employeeId eq employeeId }.map { toAdjustment(it) }
    val today = today()
    val start = today.withDayOfMonth(1)
    val end = start.plusMonths(1).minusDays(1)
    val estimate = computeSlip(employeeId, userName(employeeId), today.year, today.monthValue, start, end, "estimate", "ESTIMATE")
    SalarySummary(policy, slips, adjustments, estimate)
}

fun slipForPdf(slipId: String, actor: Actor): SlipDto = dbTx {
    val row = Slips.select { Slips.id eq slipId }.singleOrNull() ?: notFound("Salary slip not found.")
    val run = PayrollRuns.select { PayrollRuns.id eq row[Slips.runId] }.single()
    if (actor.role == "EMPLOYEE" && (row[Slips.employeeId] != actor.userId || run[PayrollRuns.status] != "APPROVED")) forbidden()
    if (actor.role == "CLIENT") forbidden()
    toSlip(row, run)
}

fun payrollCsv(runId: String): String = dbTx {
    val run = PayrollRuns.select { PayrollRuns.id eq runId }.singleOrNull() ?: notFound()
    val header = "employee,type,policy,full_days,half_days,leave_days,base_inr,overtime_inr,bonus_inr,deduction_inr,advance_inr,late_inr,early_inr,net_inr"
    val lines = Slips.select { Slips.runId eq runId }.joinToString("\n") { row ->
        listOf(
            row[Slips.employeeName], row[Slips.salaryType], row[Slips.policyName],
            row[Slips.approvedFullDays], row[Slips.approvedHalfDays], row[Slips.paidLeaveDays],
            money(row[Slips.basePayPaise]), money(row[Slips.overtimePaise]), money(row[Slips.bonusPaise]),
            money(row[Slips.deductionPaise]), money(row[Slips.advancePaise]), money(row[Slips.latePenaltyPaise]),
            money(row[Slips.earlyPenaltyPaise]), money(row[Slips.netPaise]),
        ).joinToString(",") { it.toString().replace(",", " ") }
    }
    "period,${run[PayrollRuns.periodYear]}-${run[PayrollRuns.periodMonth]},status,${run[PayrollRuns.status]}\n$header\n$lines\n"
}

private fun money(paise: Long) = "${paise / 100}.${(kotlin.math.abs(paise) % 100).toString().padStart(2, '0')}"
