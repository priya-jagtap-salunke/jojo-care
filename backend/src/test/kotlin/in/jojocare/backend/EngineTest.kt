package `in`.jojocare.backend

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EngineTest {
    private fun policy(type: String = "MONTHLY", base: Long = 260_000) = SalaryPolicyInput(
        salaryType = type,
        baseAmountPaise = base,
        standardHoursPerDay = 8,
        standardDaysPerMonth = 26,
        lateDeductionPerMinutePaise = 100,
        earlyDeductionPerMinutePaise = 50,
        overtimeMultiplierBps = 15_000,
        overtimeEnabled = true,
        fullDayThresholdBps = 9_000,
        halfDayThresholdBps = 5_000,
        halfDayPayBps = 5_000,
        paidLeave = true,
    )

    @Test
    fun incompleteAttendanceIsNotPaid() {
        val result = SalaryEngine.calculate(
            policy(),
            listOf(AttendanceFact(false, 480, 480, 30, 0)),
            emptyList(),
            emptyList(),
        )
        assertEquals(0, result.netPaise)
        assertEquals(0, result.approvedFullDays)
    }

    @Test
    fun fullDayMonthlyPay() {
        val result = SalaryEngine.calculate(
            policy(),
            listOf(AttendanceFact(true, 480, 480, 0, 0)),
            emptyList(),
            emptyList(),
        )
        assertEquals(10_000, result.basePayPaise)
        assertEquals(10_000, result.netPaise)
        assertEquals(1, result.approvedFullDays)
    }

    @Test
    fun halfDayOvertimeAndAdjustments() {
        val half = SalaryEngine.calculate(
            policy(),
            listOf(AttendanceFact(true, 240, 480, 0, 0)),
            emptyList(),
            emptyList(),
        )
        assertEquals(5_000, half.netPaise)

        val ot = SalaryEngine.calculate(
            policy(),
            listOf(AttendanceFact(true, 540, 480, 10, 0)),
            emptyList(),
            listOf(AdjustmentInput("BONUS", 5_000), AdjustmentInput("ADVANCE", 2_000)),
        )
        assertEquals(1_875, ot.overtimePaise)
        assertEquals(10_000 + 1_875 + 5_000 - 2_000 - 1_000, ot.netPaise)
    }

    @Test
    fun monthlyCapIncludesPaidLeave() {
        val days = (1..26).map { AttendanceFact(true, 480, 480, 0, 0) }
        val result = SalaryEngine.calculate(policy(base = 260_000), days, listOf(LeaveFact(3, true)), emptyList())
        assertEquals(260_000, result.netPaise)
        assertEquals(3, result.paidLeaveDays)
    }

    @Test
    fun overnightShiftIsTwelveHours() {
        val date = LocalDate.of(2026, 12, 4)
        assertEquals(12 * 60, ShiftTime.scheduledMinutes(date, "20:00", "08:00"))
        assertEquals(24 * 60, ShiftTime.scheduledMinutes(date, "09:00", "09:00"))
    }

    @Test
    fun distanceIsZeroAtTheSamePoint() {
        assertEquals(0.0, Geo.meters(19.87, 75.34, 19.87, 75.34), 0.01)
        assertTrue(Geo.meters(19.87, 75.34, 19.88, 75.34) > 1000)
    }
}
