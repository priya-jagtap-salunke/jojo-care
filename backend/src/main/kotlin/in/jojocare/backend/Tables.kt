package `in`.jojocare.backend

import org.jetbrains.exposed.sql.Table

object Users : Table("users") {
    val id = varchar("id", 64)
    val role = varchar("role", 20)
    val fullName = varchar("full_name", 200)
    val email = varchar("email", 255).nullable().uniqueIndex()
    val phone = varchar("phone", 20).nullable().uniqueIndex()
    val passwordHash = varchar("password_hash", 120).nullable()
    val status = varchar("status", 20)
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object Clients : Table("clients") {
    val id = varchar("id", 64)
    val clientCode = varchar("client_code", 32).uniqueIndex()
    val alternatePhone = varchar("alternate_phone", 20)
    val address = varchar("address", 500)
    val city = varchar("city", 120)
    val pincode = varchar("pincode", 12)
    val latitude = double("latitude").nullable()
    val longitude = double("longitude").nullable()
    val radiusMeters = integer("radius_meters")
    val notes = text("notes")
    override val primaryKey = PrimaryKey(id)
}

object Babies : Table("babies") {
    val id = varchar("id", 64)
    val clientId = varchar("client_id", 64).index()
    val name = varchar("name", 200)
    val dateOfBirth = varchar("date_of_birth", 20)
    val gender = varchar("gender", 20)
    val notes = text("notes")
    override val primaryKey = PrimaryKey(id)
}

object Employees : Table("employees") {
    val id = varchar("id", 64)
    val employeeCode = varchar("employee_code", 32).uniqueIndex()
    val address = varchar("address", 500)
    val emergencyContact = varchar("emergency_contact", 40)
    val designation = varchar("designation", 120)
    val joiningDate = varchar("joining_date", 20)
    val verificationStatus = varchar("verification_status", 20)
    val baseAmountOverride = long("base_amount_override").nullable()
    val policyId = varchar("policy_id", 64).nullable()
    val visibleToClients = bool("visible_to_clients")
    val experienceYears = integer("experience_years")
    val languages = varchar("languages", 200)
    val bio = text("bio")
    val photoMediaId = varchar("photo_media_id", 64).nullable()
    override val primaryKey = PrimaryKey(id)
}

object Services : Table("services") {
    val id = varchar("id", 64)
    val name = varchar("name", 160)
    val description = text("description")
    val durationLabel = varchar("duration_label", 160)
    val shiftsLabel = varchar("shifts_label", 160)
    val inclusions = text("inclusions")
    val exclusions = text("exclusions")
    val active = bool("active")
    val sortOrder = integer("sort_order")
    override val primaryKey = PrimaryKey(id)
}

object Plans : Table("plans") {
    val id = varchar("id", 64)
    val serviceId = varchar("service_id", 64).index()
    val name = varchar("name", 160)
    val pricePaise = long("price_paise")
    val billingUnit = varchar("billing_unit", 20)
    val active = bool("active")
    override val primaryKey = PrimaryKey(id)
}

object Bookings : Table("bookings") {
    val id = varchar("id", 64)
    val clientId = varchar("client_id", 64).index()
    val serviceId = varchar("service_id", 64)
    val planId = varchar("plan_id", 64)
    val status = varchar("status", 32).index()
    val address = varchar("address", 500)
    val city = varchar("city", 120)
    val pincode = varchar("pincode", 12)
    val latitude = double("latitude").nullable()
    val longitude = double("longitude").nullable()
    val startDate = varchar("start_date", 20)
    val endDate = varchar("end_date", 20)
    val shiftStart = varchar("shift_start", 8)
    val shiftEnd = varchar("shift_end", 8)
    val notes = text("notes")
    val preferredEmployeeId = varchar("preferred_employee_id", 64).nullable()
    val assignedEmployeeId = varchar("assigned_employee_id", 64).nullable()
    val cancelReason = text("cancel_reason")
    val createdAt = long("created_at")
    val updatedAt = long("updated_at")
    override val primaryKey = PrimaryKey(id)
}

object BookingCandidates : Table("booking_candidates") {
    val id = varchar("id", 64)
    val bookingId = varchar("booking_id", 64).index()
    val employeeId = varchar("employee_id", 64)
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
    init {
        uniqueIndex(bookingId, employeeId)
    }
}

object Assignments : Table("assignments") {
    val id = varchar("id", 64)
    val bookingId = varchar("booking_id", 64).index()
    val employeeId = varchar("employee_id", 64).index()
    val clientId = varchar("client_id", 64).index()
    val startDate = varchar("start_date", 20)
    val endDate = varchar("end_date", 20)
    val shiftStart = varchar("shift_start", 8)
    val shiftEnd = varchar("shift_end", 8)
    val status = varchar("status", 20)
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object Media : Table("media") {
    val id = varchar("id", 64)
    val ownerUserId = varchar("owner_user_id", 64).index()
    val kind = varchar("kind", 40)
    val contentType = varchar("content_type", 80)
    val byteSize = integer("byte_size")
    val storagePath = varchar("storage_path", 300)
    val payload = blob("payload").nullable()
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object Attendance : Table("attendance") {
    val id = varchar("id", 64)
    val employeeId = varchar("employee_id", 64).index()
    val clientId = varchar("client_id", 64).index()
    val assignmentId = varchar("assignment_id", 64)
    val workDate = varchar("work_date", 20)
    val shiftStart = varchar("shift_start", 8)
    val shiftEnd = varchar("shift_end", 8)
    val checkInAt = long("check_in_at").nullable()
    val checkOutAt = long("check_out_at").nullable()
    val checkInLat = double("check_in_lat").nullable()
    val checkInLng = double("check_in_lng").nullable()
    val checkOutLat = double("check_out_lat").nullable()
    val checkOutLng = double("check_out_lng").nullable()
    val checkInAccuracy = double("check_in_accuracy").nullable()
    val checkOutAccuracy = double("check_out_accuracy").nullable()
    val checkInPhotoId = varchar("check_in_photo_id", 64).nullable()
    val checkOutPhotoId = varchar("check_out_photo_id", 64).nullable()
    val checkInDistance = integer("check_in_distance").nullable()
    val checkOutDistance = integer("check_out_distance").nullable()
    val lateMinutes = integer("late_minutes")
    val earlyMinutes = integer("early_minutes")
    val workedMinutes = integer("worked_minutes")
    val scheduledMinutes = integer("scheduled_minutes")
    val status = varchar("status", 20)
    val reviewStatus = varchar("review_status", 20)
    val clockSkew = bool("clock_skew")
    val adminOverride = bool("admin_override")
    val adminNote = text("admin_note")
    val createdAt = long("created_at")
    val updatedAt = long("updated_at")
    override val primaryKey = PrimaryKey(id)
    init {
        uniqueIndex("ux_attendance", employeeId, clientId, workDate)
    }
}

object CaptureChallenges : Table("capture_challenges") {
    val nonce = varchar("nonce", 80)
    val employeeId = varchar("employee_id", 64).index()
    val purpose = varchar("purpose", 20)
    val expiresAt = long("expires_at")
    val used = bool("used")
    override val primaryKey = PrimaryKey(nonce)
}

object Policies : Table("salary_policies") {
    val id = varchar("id", 64)
    val name = varchar("name", 160)
    val isDefault = bool("is_default")
    val salaryType = varchar("salary_type", 20)
    val baseAmountPaise = long("base_amount_paise")
    val standardHoursPerDay = integer("standard_hours_per_day")
    val standardDaysPerMonth = integer("standard_days_per_month")
    val graceMinutes = integer("grace_minutes")
    val lateDeductionPerMinutePaise = long("late_per_minute_paise")
    val earlyDeductionPerMinutePaise = long("early_per_minute_paise")
    val overtimeMultiplierBps = integer("overtime_multiplier_bps")
    val overtimeEnabled = bool("overtime_enabled")
    val fullDayThresholdBps = integer("full_day_threshold_bps")
    val halfDayThresholdBps = integer("half_day_threshold_bps")
    val halfDayPayBps = integer("half_day_pay_bps")
    val includePendingComplete = bool("include_pending_complete")
    val paidLeave = bool("paid_leave")
    val active = bool("active")
    override val primaryKey = PrimaryKey(id)
}

object PayrollRuns : Table("payroll_runs") {
    val id = varchar("id", 64)
    val periodYear = integer("period_year")
    val periodMonth = integer("period_month")
    val status = varchar("status", 20)
    val createdAt = long("created_at")
    val approvedAt = long("approved_at").nullable()
    val approvedBy = varchar("approved_by", 64).nullable()
    override val primaryKey = PrimaryKey(id)
    init {
        uniqueIndex(periodYear, periodMonth)
    }
}

object Slips : Table("salary_slips") {
    val id = varchar("id", 64)
    val runId = varchar("run_id", 64).index()
    val employeeId = varchar("employee_id", 64).index()
    val employeeName = varchar("employee_name", 200)
    val salaryType = varchar("salary_type", 20)
    val policyName = varchar("policy_name", 160)
    val basePayPaise = long("base_pay_paise")
    val overtimePaise = long("overtime_paise")
    val bonusPaise = long("bonus_paise")
    val deductionPaise = long("deduction_paise")
    val advancePaise = long("advance_paise")
    val latePenaltyPaise = long("late_penalty_paise")
    val earlyPenaltyPaise = long("early_penalty_paise")
    val netPaise = long("net_paise")
    val approvedFullDays = integer("approved_full_days")
    val approvedHalfDays = integer("approved_half_days")
    val paidLeaveDays = integer("paid_leave_days")
    val approvedMinutes = integer("approved_minutes")
    val overtimeMinutes = integer("overtime_minutes")
    val notes = text("notes")
    override val primaryKey = PrimaryKey(id)
}

object Adjustments : Table("adjustments") {
    val id = varchar("id", 64)
    val employeeId = varchar("employee_id", 64).index()
    val periodYear = integer("period_year")
    val periodMonth = integer("period_month")
    val kind = varchar("kind", 20)
    val amountPaise = long("amount_paise")
    val note = varchar("note", 400)
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object Leaves : Table("leave_requests") {
    val id = varchar("id", 64)
    val employeeId = varchar("employee_id", 64).index()
    val startDate = varchar("start_date", 20)
    val endDate = varchar("end_date", 20)
    val type = varchar("type", 20)
    val reason = text("reason")
    val status = varchar("status", 20)
    val reviewNote = text("review_note")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object Documents : Table("documents") {
    val id = varchar("id", 64)
    val mediaId = varchar("media_id", 64)
    val subjectType = varchar("subject_type", 20)
    val subjectId = varchar("subject_id", 64).index()
    val title = varchar("title", 200)
    val uploadedBy = varchar("uploaded_by", 64)
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object Invoices : Table("invoices") {
    val id = varchar("id", 64)
    val bookingId = varchar("booking_id", 64).index()
    val clientId = varchar("client_id", 64).index()
    val amountPaise = long("amount_paise")
    val status = varchar("status", 20)
    val issuedAt = long("issued_at")
    val dueDate = varchar("due_date", 20)
    val description = varchar("description", 400)
    override val primaryKey = PrimaryKey(id)
}

object Payments : Table("payments") {
    val id = varchar("id", 64)
    val invoiceId = varchar("invoice_id", 64).index()
    val clientId = varchar("client_id", 64).index()
    val amountPaise = long("amount_paise")
    val method = varchar("method", 20)
    val note = varchar("note", 400)
    val receivedAt = long("received_at")
    val recordedBy = varchar("recorded_by", 64)
    override val primaryKey = PrimaryKey(id)
}

object Tickets : Table("tickets") {
    val id = varchar("id", 64)
    val userId = varchar("user_id", 64).index()
    val subject = varchar("subject", 200)
    val status = varchar("status", 20)
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object TicketMessages : Table("ticket_messages") {
    val id = varchar("id", 64)
    val ticketId = varchar("ticket_id", 64).index()
    val senderId = varchar("sender_id", 64)
    val body = text("body")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object Notifications : Table("notifications") {
    val id = varchar("id", 64)
    val userId = varchar("user_id", 64).index()
    val title = varchar("title", 200)
    val body = text("body")
    val isRead = bool("is_read")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object AuditLogs : Table("audit_logs") {
    val id = varchar("id", 64)
    val actorId = varchar("actor_id", 64)
    val action = varchar("action", 60)
    val entity = varchar("entity", 40)
    val entityId = varchar("entity_id", 64)
    val detail = text("detail")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object OtpCodes : Table("otp_codes") {
    val id = varchar("id", 64)
    val phone = varchar("phone", 20).index()
    val purpose = varchar("purpose", 32)
    val codeHash = varchar("code_hash", 128)
    val expiresAt = long("expires_at")
    val attempts = integer("attempts")
    val consumed = bool("consumed")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object RefreshTokens : Table("refresh_tokens") {
    val id = varchar("id", 64)
    val userId = varchar("user_id", 64).index()
    val tokenHash = varchar("token_hash", 128).uniqueIndex()
    val expiresAt = long("expires_at")
    val revoked = bool("revoked")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object LoginAttempts : Table("login_attempts") {
    val id = varchar("id", 64)
    val key = varchar("attempt_key", 200).index()
    val success = bool("success")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object Consents : Table("monitoring_consents") {
    val id = varchar("id", 64)
    val employeeId = varchar("employee_id", 64).index()
    val policyVersion = varchar("policy_version", 20)
    val accepted = bool("accepted")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object WorkSessions : Table("work_sessions") {
    val id = varchar("id", 64)
    val employeeId = varchar("employee_id", 64).index()
    val consentId = varchar("consent_id", 64).nullable()
    val shiftDate = varchar("shift_date", 20)
    val startedAt = long("started_at")
    val endedAt = long("ended_at")
    val jojoForegroundSeconds = integer("jojo_foreground_seconds")
    val deviceActiveSeconds = integer("device_active_seconds")
    val recordedSource = varchar("source", 20)
    val note = varchar("note", 300)
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

object PasswordResets : Table("password_resets") {
    val id = varchar("id", 64)
    val userId = varchar("user_id", 64).index()
    val tokenHash = varchar("token_hash", 128)
    val expiresAt = long("expires_at")
    val consumed = bool("consumed")
    override val primaryKey = PrimaryKey(id)
}

object Counters : Table("app_counters") {
    val name = varchar("name", 40)
    val currentValue = integer("current_value")
    override val primaryKey = PrimaryKey(name)
}
