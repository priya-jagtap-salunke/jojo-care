package `in`.jojocare.app.data

import kotlinx.serialization.Serializable

@Serializable
data class ErrorBody(val error: String)

@Serializable
data class Ack(val ok: Boolean = true, val message: String = "Saved")

@Serializable
data class Health(val status: String, val service: String = "jojo-care", val time: Long)

@Serializable
data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val role: String,
    val userId: String,
    val name: String,
    val phone: String? = null,
    val email: String? = null,
)

@Serializable
data class OtpResponse(val message: String, val devOtp: String? = null, val expiresInSeconds: Int = 300)

@Serializable
data class ResetTokenResponse(val resetToken: String)

@Serializable
data class PasswordLoginBody(val email: String, val password: String)

@Serializable
data class RegisterBody(
    val fullName: String,
    val phone: String,
    val email: String,
    val password: String,
    val address: String = "",
    val city: String = "",
    val pincode: String = "",
    val alternatePhone: String = "",
)

@Serializable
data class PhoneBody(val phone: String)

@Serializable
data class OtpVerifyBody(val phone: String, val code: String)

@Serializable
data class ResetBody(val resetToken: String, val newPassword: String)

@Serializable
data class ChangePasswordBody(val currentPassword: String, val newPassword: String)

@Serializable
data class RefreshBody(val refreshToken: String)

@Serializable
data class MeResponse(
    val userId: String,
    val role: String,
    val name: String,
    val phone: String? = null,
    val email: String? = null,
    val status: String,
)

@Serializable
data class ClientDto(
    val id: String,
    val clientCode: String = "",
    val fullName: String,
    val phone: String? = null,
    val email: String? = null,
    val alternatePhone: String = "",
    val address: String = "",
    val city: String = "",
    val pincode: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val radiusMeters: Int = 150,
    val status: String,
    val notes: String = "",
    val activeBookingId: String? = null,
    val serviceName: String? = null,
    val planName: String? = null,
    val shiftStart: String? = null,
    val shiftEnd: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val employeeId: String? = null,
    val employeeName: String? = null,
    val paymentStatus: String? = null,
    val babySummary: String = "",
)

@Serializable
data class ClientWrite(
    val fullName: String,
    val phone: String,
    val email: String = "",
    val password: String = "",
    val alternatePhone: String = "",
    val address: String = "",
    val city: String = "",
    val pincode: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val radiusMeters: Int = 150,
    val notes: String = "",
    val status: String = "ACTIVE",
)

@Serializable
data class ClientSelfUpdate(
    val fullName: String,
    val alternatePhone: String = "",
    val address: String = "",
    val city: String = "",
    val pincode: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val notes: String = "",
)

@Serializable
data class CreatedClient(val client: ClientDto, val temporaryPassword: String? = null)

@Serializable
data class ClientList(val items: List<ClientDto>)

@Serializable
data class BabyDto(
    val id: String,
    val clientId: String,
    val name: String,
    val dateOfBirth: String = "",
    val gender: String = "",
    val notes: String = "",
)

@Serializable
data class BabyWrite(val name: String, val dateOfBirth: String = "", val gender: String = "", val notes: String = "")

@Serializable
data class BabyList(val items: List<BabyDto>)

@Serializable
data class EmployeeDto(
    val id: String,
    val employeeCode: String,
    val fullName: String,
    val phone: String? = null,
    val email: String? = null,
    val address: String = "",
    val emergencyContact: String = "",
    val designation: String = "",
    val joiningDate: String = "",
    val status: String,
    val verificationStatus: String,
    val photoUrl: String? = null,
    val experienceYears: Int = 0,
    val languages: String = "",
    val bio: String = "",
    val visibleToClients: Boolean = false,
    val policyId: String? = null,
    val policyName: String? = null,
    val baseAmountPaise: Long = 0,
    val salaryType: String = "",
    val assignedClients: Int = 0,
)

@Serializable
data class EmployeeWrite(
    val fullName: String,
    val phone: String,
    val email: String = "",
    val address: String = "",
    val emergencyContact: String = "",
    val designation: String = "Caregiver",
    val joiningDate: String = "",
    val status: String = "ACTIVE",
    val experienceYears: Int = 0,
    val languages: String = "",
    val bio: String = "",
    val visibleToClients: Boolean = false,
    val policyId: String = "",
    val baseAmountPaise: Long = 0,
)

@Serializable
data class EmployeeSelfUpdate(val address: String = "", val emergencyContact: String = "")

@Serializable
data class EmployeeList(val items: List<EmployeeDto>)

@Serializable
data class VerifyBody(val status: String, val visibleToClients: Boolean = true, val note: String = "")

@Serializable
data class CaregiverCard(
    val id: String,
    val fullName: String,
    val designation: String = "",
    val experienceYears: Int = 0,
    val languages: String = "",
    val bio: String = "",
    val photoUrl: String? = null,
    val verificationStatus: String = "",
    val phone: String? = null,
)

@Serializable
data class CaregiverList(val items: List<CaregiverCard>)

@Serializable
data class PlanDto(
    val id: String,
    val serviceId: String,
    val name: String,
    val pricePaise: Long,
    val billingUnit: String,
    val active: Boolean,
)

@Serializable
data class ServiceDto(
    val id: String,
    val name: String,
    val description: String,
    val durationLabel: String,
    val shiftsLabel: String,
    val inclusions: String,
    val exclusions: String,
    val active: Boolean,
    val sortOrder: Int = 0,
    val plans: List<PlanDto> = emptyList(),
)

@Serializable
data class ServiceWrite(
    val name: String,
    val description: String,
    val durationLabel: String,
    val shiftsLabel: String,
    val inclusions: String = "",
    val exclusions: String = "",
    val active: Boolean = true,
    val sortOrder: Int = 0,
)

@Serializable
data class PlanWrite(
    val serviceId: String,
    val name: String,
    val pricePaise: Long,
    val billingUnit: String,
    val active: Boolean = true,
)

@Serializable
data class ServiceList(val items: List<ServiceDto>)

@Serializable
data class BookingDto(
    val id: String,
    val clientId: String,
    val clientName: String,
    val serviceId: String,
    val serviceName: String,
    val planId: String,
    val planName: String,
    val pricePaise: Long = 0,
    val status: String,
    val address: String = "",
    val city: String = "",
    val pincode: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val startDate: String,
    val endDate: String,
    val shiftStart: String,
    val shiftEnd: String,
    val notes: String = "",
    val assignedEmployeeId: String? = null,
    val assignedEmployeeName: String? = null,
    val assignedEmployeePhone: String? = null,
    val preferredEmployeeId: String? = null,
    val cancelReason: String = "",
    val paymentStatus: String = "NONE",
    val candidates: List<CaregiverCard> = emptyList(),
    val createdAt: Long = 0,
)

@Serializable
data class BookingWrite(
    val serviceId: String,
    val planId: String,
    val address: String,
    val city: String = "",
    val pincode: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val startDate: String,
    val endDate: String,
    val shiftStart: String,
    val shiftEnd: String,
    val notes: String = "",
    val babyName: String = "",
    val babyDob: String = "",
)

@Serializable
data class BookingList(val items: List<BookingDto>)

@Serializable
data class CandidateBody(val employeeIds: List<String>)

@Serializable
data class AssignBody(val employeeId: String, val note: String = "")

@Serializable
data class StatusBody(val status: String, val note: String = "")

@Serializable
data class CancelBody(val reason: String = "")

@Serializable
data class PreferBody(val employeeId: String)

@Serializable
data class AttendanceDto(
    val id: String,
    val employeeId: String,
    val employeeName: String,
    val clientId: String,
    val clientName: String,
    val clientAddress: String = "",
    val clientLat: Double? = null,
    val clientLng: Double? = null,
    val workDate: String,
    val shiftStart: String = "",
    val shiftEnd: String = "",
    val checkInAt: Long? = null,
    val checkOutAt: Long? = null,
    val checkInLat: Double? = null,
    val checkInLng: Double? = null,
    val checkOutLat: Double? = null,
    val checkOutLng: Double? = null,
    val checkInPhotoUrl: String? = null,
    val checkOutPhotoUrl: String? = null,
    val checkInDistanceMeters: Int? = null,
    val checkOutDistanceMeters: Int? = null,
    val lateMinutes: Int = 0,
    val earlyMinutes: Int = 0,
    val workedMinutes: Int = 0,
    val scheduledMinutes: Int = 0,
    val status: String,
    val reviewStatus: String,
    val clockSkew: Boolean = false,
    val adminOverride: Boolean = false,
    val adminNote: String = "",
)

@Serializable
data class AttendanceList(val items: List<AttendanceDto>)

@Serializable
data class MissingAttendance(
    val employeeId: String,
    val employeeName: String,
    val clientId: String,
    val clientName: String,
    val shiftStart: String,
    val shiftEnd: String,
    val workDate: String,
)

@Serializable
data class MissingList(val items: List<MissingAttendance>)

@Serializable
data class ReviewBody(val decision: String, val note: String = "")

@Serializable
data class CorrectBody(
    val checkInAt: Long? = null,
    val checkOutAt: Long? = null,
    val note: String,
    val markComplete: Boolean = false,
)

@Serializable
data class ChallengeResponse(val nonce: String, val expiresAt: Long)

@Serializable
data class AdminDashboard(
    val totalClients: Int,
    val activeClients: Int,
    val totalEmployees: Int,
    val employeesOnDuty: Int,
    val todayServices: Int,
    val pendingApprovals: Int,
    val incompleteAttendance: Int,
    val missingToday: Int = 0,
    val monthNetPayrollPaise: Long,
    val openTickets: Int,
    val unreadNotifications: Int = 0,
    val todayAttendance: List<AttendanceDto> = emptyList(),
)

@Serializable
data class ClientDashboard(
    val profile: ClientDto,
    val booking: BookingDto? = null,
    val todayAttendance: AttendanceDto? = null,
    val recentAttendance: List<AttendanceDto> = emptyList(),
    val invoices: List<InvoiceDto> = emptyList(),
    val unreadNotifications: Int = 0,
)

@Serializable
data class ScheduleItem(
    val assignmentId: String,
    val clientId: String,
    val clientName: String,
    val address: String = "",
    val city: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val radiusMeters: Int = 150,
    val phone: String? = null,
    val serviceName: String = "",
    val shiftStart: String = "",
    val shiftEnd: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val workDate: String = "",
    val attendance: AttendanceDto? = null,
)

@Serializable
data class ScheduleList(val items: List<ScheduleItem>)

@Serializable
data class EmployeeDashboard(
    val profile: EmployeeDto,
    val today: List<ScheduleItem> = emptyList(),
    val unreadNotifications: Int = 0,
    val monitoringConsented: Boolean = false,
)

@Serializable
data class InvoiceDto(
    val id: String,
    val bookingId: String,
    val clientId: String,
    val clientName: String = "",
    val amountPaise: Long,
    val paidPaise: Long = 0,
    val status: String,
    val issuedAt: Long,
    val dueDate: String = "",
    val description: String = "",
)

@Serializable
data class InvoiceList(val items: List<InvoiceDto>)

@Serializable
data class PaymentDto(
    val id: String,
    val invoiceId: String,
    val clientId: String,
    val amountPaise: Long,
    val method: String,
    val note: String = "",
    val receivedAt: Long,
)

@Serializable
data class PaymentList(val items: List<PaymentDto>)

@Serializable
data class PaymentWrite(val invoiceId: String, val amountPaise: Long, val method: String, val note: String = "")

@Serializable
data class TicketDto(
    val id: String,
    val userId: String,
    val userName: String = "",
    val subject: String,
    val status: String,
    val createdAt: Long,
)

@Serializable
data class TicketMessageDto(
    val id: String,
    val senderId: String,
    val senderName: String,
    val body: String,
    val createdAt: Long,
)

@Serializable
data class TicketDetail(val ticket: TicketDto, val messages: List<TicketMessageDto>)

@Serializable
data class TicketList(val items: List<TicketDto>)

@Serializable
data class TicketWrite(val subject: String, val message: String)

@Serializable
data class ReplyBody(val message: String)

@Serializable
data class NotificationDto(
    val id: String,
    val title: String,
    val body: String,
    val read: Boolean,
    val createdAt: Long,
)

@Serializable
data class NotificationList(val items: List<NotificationDto>)

@Serializable
data class BroadcastBody(val role: String, val title: String, val body: String)

@Serializable
data class LeaveDto(
    val id: String,
    val employeeId: String,
    val employeeName: String = "",
    val startDate: String,
    val endDate: String,
    val type: String,
    val reason: String = "",
    val status: String,
    val reviewNote: String = "",
    val createdAt: Long = 0,
)

@Serializable
data class LeaveList(val items: List<LeaveDto>)

@Serializable
data class LeaveWrite(val startDate: String, val endDate: String, val type: String, val reason: String = "")

@Serializable
data class LeaveReviewBody(val decision: String, val note: String = "")

@Serializable
data class PolicyDto(
    val id: String,
    val name: String,
    val isDefault: Boolean = false,
    val salaryType: String,
    val baseAmountPaise: Long,
    val standardHoursPerDay: Int,
    val standardDaysPerMonth: Int,
    val graceMinutes: Int,
    val lateDeductionPerMinutePaise: Long,
    val earlyDeductionPerMinutePaise: Long,
    val overtimeMultiplierBps: Int,
    val overtimeEnabled: Boolean,
    val fullDayThresholdBps: Int,
    val halfDayThresholdBps: Int,
    val halfDayPayBps: Int,
    val includePendingComplete: Boolean,
    val paidLeave: Boolean,
    val active: Boolean,
)

@Serializable
data class PolicyWrite(
    val name: String,
    val isDefault: Boolean = false,
    val salaryType: String,
    val baseAmountPaise: Long,
    val standardHoursPerDay: Int = 8,
    val standardDaysPerMonth: Int = 26,
    val graceMinutes: Int = 10,
    val lateDeductionPerMinutePaise: Long = 0,
    val earlyDeductionPerMinutePaise: Long = 0,
    val overtimeMultiplierBps: Int = 15000,
    val overtimeEnabled: Boolean = false,
    val fullDayThresholdBps: Int = 9000,
    val halfDayThresholdBps: Int = 5000,
    val halfDayPayBps: Int = 5000,
    val includePendingComplete: Boolean = false,
    val paidLeave: Boolean = true,
    val active: Boolean = true,
)

@Serializable
data class PolicyList(val items: List<PolicyDto>)

@Serializable
data class AdjustmentDto(
    val id: String,
    val employeeId: String,
    val employeeName: String = "",
    val year: Int,
    val month: Int,
    val kind: String,
    val amountPaise: Long,
    val note: String = "",
    val createdAt: Long = 0,
)

@Serializable
data class AdjustmentWrite(
    val employeeId: String,
    val year: Int,
    val month: Int,
    val kind: String,
    val amountPaise: Long,
    val note: String = "",
)

@Serializable
data class AdjustmentList(val items: List<AdjustmentDto>)

@Serializable
data class SlipDto(
    val id: String,
    val runId: String,
    val employeeId: String,
    val employeeName: String,
    val year: Int,
    val month: Int,
    val runStatus: String,
    val salaryType: String,
    val policyName: String,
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
    val notes: String = "",
)

@Serializable
data class SlipList(val items: List<SlipDto>)

@Serializable
data class PayrollRunDto(
    val id: String,
    val year: Int,
    val month: Int,
    val status: String,
    val createdAt: Long,
    val approvedAt: Long? = null,
    val slipCount: Int = 0,
    val totalNetPaise: Long = 0,
)

@Serializable
data class PayrollList(val items: List<PayrollRunDto>)

@Serializable
data class CalculateBody(val year: Int, val month: Int)

@Serializable
data class SalarySummary(
    val policy: PolicyDto,
    val slips: List<SlipDto> = emptyList(),
    val adjustments: List<AdjustmentDto> = emptyList(),
    val currentEstimate: SlipDto? = null,
)

@Serializable
data class AuditDto(
    val id: String,
    val actorId: String,
    val actorName: String = "",
    val action: String,
    val entity: String,
    val entityId: String,
    val detail: String = "",
    val createdAt: Long,
)

@Serializable
data class AuditList(val items: List<AuditDto>)

@Serializable
data class OverviewReport(
    val from: String,
    val to: String,
    val newClients: Int,
    val newBookings: Int,
    val confirmedBookings: Int,
    val cancelledBookings: Int,
    val attendanceComplete: Int,
    val attendanceIncomplete: Int,
    val attendanceApproved: Int,
    val revenuePaise: Long,
    val outstandingPaise: Long,
    val openTickets: Int,
)

@Serializable
data class MonitoringPolicy(val version: String, val title: String, val body: String)

@Serializable
data class ConsentBody(val accepted: Boolean, val policyVersion: String)

@Serializable
data class SessionBody(
    val startedAt: Long,
    val endedAt: Long,
    val jojoForegroundSeconds: Int,
    val deviceActiveSeconds: Int,
    val shiftDate: String,
)

@Serializable
data class EnterpriseUsageBody(
    val employeeId: String,
    val shiftDate: String,
    val startedAt: Long,
    val endedAt: Long,
    val jojoForegroundSeconds: Int,
    val deviceActiveSeconds: Int,
    val note: String = "",
)

@Serializable
data class MonitoringRow(
    val id: String,
    val employeeId: String,
    val employeeName: String,
    val shiftDate: String,
    val startedAt: Long,
    val endedAt: Long,
    val jojoForegroundSeconds: Int,
    val deviceActiveSeconds: Int,
    val source: String,
    val note: String = "",
)

@Serializable
data class MonitoringList(val items: List<MonitoringRow>, val consentedEmployees: Int, val activeEmployees: Int)

@Serializable
data class DocumentDto(
    val id: String,
    val title: String,
    val subjectType: String,
    val subjectId: String,
    val mediaUrl: String,
    val createdAt: Long,
)

@Serializable
data class DocumentList(val items: List<DocumentDto>)

