package `in`.jojocare.backend

import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.statements.api.ExposedBlob
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greater
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.transactions.TransactionManager
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.YearMonth

private val tables = arrayOf(
    Users, Clients, Babies, Employees, Services, Plans, Bookings, BookingCandidates, Assignments,
    Media, Attendance, CaptureChallenges, Policies, PayrollRuns, Slips, Adjustments, Leaves,
    Documents, Invoices, Payments, Tickets, TicketMessages, Notifications, AuditLogs, OtpCodes,
    RefreshTokens, LoginAttempts, Consents, WorkSessions, PasswordResets, Counters,
)

fun <T> dbTx(block: () -> T): T {
    if (TransactionManager.currentOrNull() != null) return block()
    return transaction { block() }
}

fun initDb() {
    AppConfig.assertSafe()
    Files.createDirectories(AppConfig.dataDir)
    Files.createDirectories(AppConfig.uploadDir)
    val driver = if (AppConfig.jdbcUrl.startsWith("jdbc:postgresql")) "org.postgresql.Driver" else "org.h2.Driver"
    var last: Exception? = null
    for (attempt in 1..10) {
        try {
            Database.connect(AppConfig.jdbcUrl, driver = driver, user = AppConfig.jdbcUser, password = AppConfig.jdbcPassword)
            transaction {
                SchemaUtils.create(*tables)
                runCatching { SchemaUtils.createMissingTablesAndColumns(*tables) }
                seed()
            }
            last = null
            break
        } catch (error: Exception) {
            last = error
            println("Database not ready (attempt $attempt): ${error.message}")
            if (attempt < 10) Thread.sleep(4_000)
        }
    }
    if (last != null) throw last
    if (AppConfig.env != "production" && AppConfig.jdbcUrl.startsWith("jdbc:h2")) {
        println("JOJO CARE is using a local H2 database at ${AppConfig.dataDir}. Set JDBC_URL to PostgreSQL before production.")
    }
}

private data class SeedService(
    val id: String,
    val name: String,
    val description: String,
    val duration: String,
    val shifts: String,
    val inclusions: String,
    val exclusions: String,
    val price: Long,
    val unit: String,
    val sort: Int,
)

private fun seed() {
    if (Policies.select { Policies.id eq "policy-standard" }.empty()) {
        Policies.insert {
            it[id] = "policy-standard"
            it[name] = "Standard monthly"
            it[isDefault] = true
            it[salaryType] = "MONTHLY"
            it[baseAmountPaise] = 1_800_000
            it[standardHoursPerDay] = 8
            it[standardDaysPerMonth] = 26
            it[graceMinutes] = 10
            it[lateDeductionPerMinutePaise] = 0
            it[earlyDeductionPerMinutePaise] = 0
            it[overtimeMultiplierBps] = 15_000
            it[overtimeEnabled] = false
            it[fullDayThresholdBps] = 9_000
            it[halfDayThresholdBps] = 5_000
            it[halfDayPayBps] = 5_000
            it[includePendingComplete] = false
            it[paidLeave] = true
            it[active] = true
        }
    }
    if (Services.select { Services.id eq "svc-live-in" }.empty()) {
        catalog().forEach { svc ->
            Services.insert {
                it[id] = svc.id
                it[name] = svc.name
                it[description] = svc.description
                it[durationLabel] = svc.duration
                it[shiftsLabel] = svc.shifts
                it[inclusions] = svc.inclusions
                it[exclusions] = svc.exclusions
                it[active] = true
                it[sortOrder] = svc.sort
            }
            Plans.insert {
                it[id] = "${svc.id}-standard"
                it[serviceId] = svc.id
                it[name] = "Standard"
                it[pricePaise] = svc.price
                it[billingUnit] = svc.unit
                it[active] = true
            }
        }
        println("Seeded JOJO CARE service catalogue. Prices are editable by an admin and are not fixed.")
    }
    if (Users.select { Users.email eq AppConfig.adminEmail }.empty()) {
        if (AppConfig.adminInitialPassword.isBlank()) error("Set ADMIN_INITIAL_PASSWORD to create the first admin.")
        val idValue = newId()
        Users.insert {
            it[id] = idValue
            it[role] = "ADMIN"
            it[fullName] = "JOJO Admin"
            it[email] = AppConfig.adminEmail
            it[phone] = null
            it[passwordHash] = Passwords.hash(AppConfig.adminInitialPassword)
            it[status] = "ACTIVE"
            it[createdAt] = epochMs()
        }
        println("Default admin created: ${AppConfig.adminEmail} / ${AppConfig.adminInitialPassword}")
        println("Change this password after the first login.")
    }
}

private fun catalog() = listOf(
    SeedService(
        "svc-live-in", "24-hour Live-in Nanny",
        "A caregiver who stays at home and looks after your baby through the day and night, so you can rest, work, or recover.",
        "Live-in, 24 hours", "Round the clock, at your home",
        "Baby care through the day and night\nFeeding support, nappy changes, and sleep routines\nAge-appropriate play\nA daily update for parents",
        "Medical treatment and medicines\nHeavy household work",
        2_466_000, "MONTH", 1,
    ),
    SeedService(
        "svc-day", "Day Nanny",
        "Daytime care at home while you work or step out. The hours are agreed before care begins.",
        "6–12 hours a day", "Day shifts agreed with the family",
        "Feeding, hygiene, sleep, and play\nA handover at the end of the shift",
        "Overnight stay\nMedical care\nCooking for the whole family",
        1_566_000, "MONTH", 2,
    ),
    SeedService(
        "svc-instant", "Instant Nanny",
        "A single visit when you need an extra pair of hands for a few hours.",
        "One visit", "Scheduled at short notice",
        "Care for the booked hours\nFeeding and hygiene support\nA short update before the caregiver leaves",
        "Not a monthly placement\nNo overnight care",
        56_000, "VISIT", 3,
    ),
    SeedService(
        "svc-japa", "Japa Nanny / Postnatal Care",
        "Care for a new mother and her newborn through the japa period: baby care, rest for the mother, and gentle daily routines.",
        "24-hour postnatal care", "Live-in during recovery",
        "Newborn care\nBaby massage and bathing, as trained\nSupport for the mother's rest\nSimple postnatal meals for the mother, where agreed",
        "Medical or nursing procedures\nMedicine\nCare of other family members unless it is written into the booking",
        3_066_000, "MONTH", 4,
    ),
    SeedService(
        "svc-japa-daily", "Daily Japa Care",
        "A trained caregiver visits each day for postnatal routines: baby massage and bath, and support for the mother's recovery.",
        "1 to 1.5 hours a day", "A short daily home visit",
        "Daily baby massage and bath\nA short check on feeding and comfort\nMother massage where she is comfortable",
        "Full-day childcare\nOvernight care\nMedical treatment",
        1_266_000, "MONTH", 5,
    ),
    SeedService(
        "svc-japa-full", "Full Day Japa Care",
        "Day-long postnatal care at home for the baby and the new mother, without an overnight stay.",
        "8 to 10 hours a day", "Daytime postnatal support",
        "Baby care through the day\nMassage and bathing\nFeeding support\nTime for the mother to rest",
        "Overnight care\nMedical procedures\nGeneral housework for the whole house",
        2_066_000, "MONTH", 6,
    ),
    SeedService(
        "svc-governess", "Premium Governess",
        "An English-speaking governess for play, early learning, and calm routines, with screen-free engagement.",
        "Monthly engagement", "Daytime, agreed with the family",
        "Play and early learning\nReading and routines\nEnglish conversation",
        "Medical care\nHousehold cleaning\nTravel outside the city only if the booking says so",
        3_086_000, "MONTH", 7,
    ),
)

fun audit(actorId: String, action: String, entity: String, entityId: String, detail: String) {
    AuditLogs.insert {
        it[id] = newId()
        it[AuditLogs.actorId] = actorId
        it[AuditLogs.action] = action
        it[AuditLogs.entity] = entity
        it[AuditLogs.entityId] = entityId
        it[AuditLogs.detail] = detail.take(2000)
        it[createdAt] = epochMs()
    }
}

fun notify(userId: String, title: String, body: String) {
    Notifications.insert {
        it[id] = newId()
        it[Notifications.userId] = userId
        it[Notifications.title] = title.take(180)
        it[Notifications.body] = body.take(2000)
        it[isRead] = false
        it[createdAt] = epochMs()
    }
}

fun notifyRole(role: String, title: String, body: String) {
    Users.select { (Users.role eq role) and (Users.status eq "ACTIVE") }.forEach { row ->
        notify(row[Users.id], title, body)
    }
}

fun nextCode(counter: String, prefix: String): String {
    val row = Counters.select { Counters.name eq counter }.singleOrNull()
    val next = (row?.get(Counters.currentValue) ?: 1000) + 1
    if (row == null) {
        Counters.insert {
            it[name] = counter
            it[currentValue] = next
        }
    } else {
        Counters.update({ Counters.name eq counter }) { it[currentValue] = next }
    }
    return "$prefix-$next"
}

fun userRow(id: String): ResultRow =
    Users.select { Users.id eq id }.singleOrNull() ?: notFound("Account not found.")

fun userName(id: String?): String {
    if (id.isNullOrBlank()) return ""
    return Users.select { Users.id eq id }.singleOrNull()?.get(Users.fullName) ?: ""
}

fun mediaUrl(id: String?): String? = id?.let { "/api/v1/media/$it" }

fun storeFile(ownerId: String, kind: String, bytes: ByteArray, allowPdf: Boolean): Pair<String, Path> {
    if (bytes.isEmpty()) bad("The file was empty.")
    if (bytes.size > 6 * 1024 * 1024) bad("File is larger than 6 MB.")
    val ext = when {
        bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "jpg"
        bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() -> "png"
        bytes.size >= 12 && bytes.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "RIFF" &&
            bytes.copyOfRange(8, 12).toString(Charsets.US_ASCII) == "WEBP" -> "webp"
        allowPdf && bytes.size > 5 && bytes.copyOfRange(0, 5).toString(Charsets.US_ASCII) == "%PDF-" -> "pdf"
        else -> bad(if (allowPdf) "Upload a JPEG, PNG, WEBP, or PDF." else "Use a live camera photo in JPEG or PNG.")
    }
    val mediaId = newId()
    val rel = "${YearMonth.now(ShiftTime.zone)}/$mediaId.$ext"
    val path = AppConfig.uploadDir.resolve(rel)
    Files.createDirectories(path.parent)
    Files.write(path, bytes)
    Media.insert {
        it[id] = mediaId
        it[ownerUserId] = ownerId
        it[Media.kind] = kind
        it[contentType] = when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "pdf" -> "application/pdf"
            else -> "image/jpeg"
        }
        it[byteSize] = bytes.size
        it[storagePath] = rel
        it[payload] = ExposedBlob(bytes)
        it[createdAt] = epochMs()
    }
    return mediaId to path
}

fun datesOverlap(start: LocalDate, end: LocalDate, from: LocalDate, to: LocalDate): Boolean =
    !start.isAfter(to) && !from.isAfter(end)

fun onDate(start: String, end: String, date: LocalDate): Boolean {
    val from = LocalDate.parse(start)
    val to = LocalDate.parse(end)
    return !date.isBefore(from) && !date.isAfter(to)
}

fun rollBookings() {
    val day = today()
    Bookings.select { Bookings.status inList listOf("CONFIRMED", "ACTIVE") }.forEach { row ->
        val end = LocalDate.parse(row[Bookings.endDate])
        val start = LocalDate.parse(row[Bookings.startDate])
        val idValue = row[Bookings.id]
        when {
            end.isBefore(day) -> {
                Bookings.update({ Bookings.id eq idValue }) {
                    it[status] = "COMPLETED"
                    it[updatedAt] = epochMs()
                }
                Assignments.update({ (Assignments.bookingId eq idValue) and (Assignments.status eq "ACTIVE") }) {
                    it[status] = "ENDED"
                }
            }
            row[Bookings.status] == "CONFIRMED" && !start.isAfter(day) -> {
                Bookings.update({ Bookings.id eq idValue }) {
                    it[status] = "ACTIVE"
                    it[updatedAt] = epochMs()
                }
            }
        }
    }
}

fun policyRow(employeeId: String?): ResultRow {
    if (employeeId != null) {
        val emp = Employees.select { Employees.id eq employeeId }.singleOrNull()
        val pid = emp?.get(Employees.policyId)
        if (!pid.isNullOrBlank()) {
            Policies.select { Policies.id eq pid }.singleOrNull()?.let { return it }
        }
    }
    return Policies.select { Policies.isDefault eq true }.firstOrNull()
        ?: Policies.select { Policies.active eq true }.firstOrNull()
        ?: notFound("Create a salary policy before calculating pay.")
}

fun policyInput(row: ResultRow, baseOverride: Long?): SalaryPolicyInput = SalaryPolicyInput(
    salaryType = row[Policies.salaryType],
    baseAmountPaise = baseOverride ?: row[Policies.baseAmountPaise],
    standardHoursPerDay = row[Policies.standardHoursPerDay],
    standardDaysPerMonth = row[Policies.standardDaysPerMonth],
    lateDeductionPerMinutePaise = row[Policies.lateDeductionPerMinutePaise],
    earlyDeductionPerMinutePaise = row[Policies.earlyDeductionPerMinutePaise],
    overtimeMultiplierBps = row[Policies.overtimeMultiplierBps],
    overtimeEnabled = row[Policies.overtimeEnabled],
    fullDayThresholdBps = row[Policies.fullDayThresholdBps],
    halfDayThresholdBps = row[Policies.halfDayThresholdBps],
    halfDayPayBps = row[Policies.halfDayPayBps],
    paidLeave = row[Policies.paidLeave],
)

fun toPolicyDto(row: ResultRow) = PolicyDto(
    id = row[Policies.id],
    name = row[Policies.name],
    isDefault = row[Policies.isDefault],
    salaryType = row[Policies.salaryType],
    baseAmountPaise = row[Policies.baseAmountPaise],
    standardHoursPerDay = row[Policies.standardHoursPerDay],
    standardDaysPerMonth = row[Policies.standardDaysPerMonth],
    graceMinutes = row[Policies.graceMinutes],
    lateDeductionPerMinutePaise = row[Policies.lateDeductionPerMinutePaise],
    earlyDeductionPerMinutePaise = row[Policies.earlyDeductionPerMinutePaise],
    overtimeMultiplierBps = row[Policies.overtimeMultiplierBps],
    overtimeEnabled = row[Policies.overtimeEnabled],
    fullDayThresholdBps = row[Policies.fullDayThresholdBps],
    halfDayThresholdBps = row[Policies.halfDayThresholdBps],
    halfDayPayBps = row[Policies.halfDayPayBps],
    includePendingComplete = row[Policies.includePendingComplete],
    paidLeave = row[Policies.paidLeave],
    active = row[Policies.active],
)

fun preferredBooking(clientId: String): ResultRow? {
    val rows = Bookings.select { Bookings.clientId eq clientId }.orderBy(Bookings.createdAt to SortOrder.DESC).toList()
    val rank = listOf("ACTIVE", "REPLACEMENT_REQUESTED", "CONFIRMED", "INTERVIEW", "PROFILES_SHARED", "REQUESTED")
    return rank.firstNotNullOfOrNull { status -> rows.firstOrNull { it[Bookings.status] == status } }
}

fun invoiceStatus(bookingId: String): String =
    Invoices.select { Invoices.bookingId eq bookingId }.firstOrNull()?.get(Invoices.status) ?: "NONE"

fun paidPaise(invoiceId: String): Long =
    Payments.select { Payments.invoiceId eq invoiceId }.sumOf { it[Payments.amountPaise] }

fun toClientDto(id: String): ClientDto {
    val user = userRow(id)
    val client = Clients.select { Clients.id eq id }.singleOrNull() ?: notFound("Client profile not found.")
    val babies = Babies.select { Babies.clientId eq id }.joinToString(", ") { it[Babies.name] }
    val booking = preferredBooking(id)
    val employeeId = booking?.get(Bookings.assignedEmployeeId)
    return ClientDto(
        id = id,
        clientCode = client[Clients.clientCode],
        fullName = user[Users.fullName],
        phone = user[Users.phone],
        email = user[Users.email],
        alternatePhone = client[Clients.alternatePhone],
        address = client[Clients.address],
        city = client[Clients.city],
        pincode = client[Clients.pincode],
        latitude = client[Clients.latitude],
        longitude = client[Clients.longitude],
        radiusMeters = client[Clients.radiusMeters],
        status = user[Users.status],
        notes = client[Clients.notes],
        activeBookingId = booking?.get(Bookings.id),
        serviceName = booking?.let { Services.select { Services.id eq it[Bookings.serviceId] }.singleOrNull()?.get(Services.name) },
        planName = booking?.let { Plans.select { Plans.id eq it[Bookings.planId] }.singleOrNull()?.get(Plans.name) },
        shiftStart = booking?.get(Bookings.shiftStart),
        shiftEnd = booking?.get(Bookings.shiftEnd),
        startDate = booking?.get(Bookings.startDate),
        endDate = booking?.get(Bookings.endDate),
        employeeId = employeeId,
        employeeName = employeeId?.let { userName(it) },
        paymentStatus = booking?.let { invoiceStatus(it[Bookings.id]) },
        babySummary = babies,
    )
}

fun toCard(id: String, revealPhone: Boolean): CaregiverCard {
    val user = userRow(id)
    val emp = Employees.select { Employees.id eq id }.singleOrNull() ?: notFound("Caregiver not found.")
    return CaregiverCard(
        id = id,
        fullName = user[Users.fullName],
        designation = emp[Employees.designation],
        experienceYears = emp[Employees.experienceYears],
        languages = emp[Employees.languages],
        bio = emp[Employees.bio],
        photoUrl = mediaUrl(emp[Employees.photoMediaId]),
        verificationStatus = emp[Employees.verificationStatus],
        phone = if (revealPhone) user[Users.phone] else null,
    )
}

fun toEmployeeDto(id: String, revealPay: Boolean): EmployeeDto {
    val user = userRow(id)
    val emp = Employees.select { Employees.id eq id }.singleOrNull() ?: notFound("Employee not found.")
    val policy = if (revealPay) policyRow(id) else null
    val assigned = Assignments.select { (Assignments.employeeId eq id) and (Assignments.status eq "ACTIVE") }.count().toInt()
    return EmployeeDto(
        id = id,
        employeeCode = emp[Employees.employeeCode],
        fullName = user[Users.fullName],
        phone = user[Users.phone],
        email = user[Users.email],
        address = emp[Employees.address],
        emergencyContact = emp[Employees.emergencyContact],
        designation = emp[Employees.designation],
        joiningDate = emp[Employees.joiningDate],
        status = user[Users.status],
        verificationStatus = emp[Employees.verificationStatus],
        photoUrl = mediaUrl(emp[Employees.photoMediaId]),
        experienceYears = emp[Employees.experienceYears],
        languages = emp[Employees.languages],
        bio = emp[Employees.bio],
        visibleToClients = emp[Employees.visibleToClients],
        policyId = if (revealPay) policy?.get(Policies.id) else null,
        policyName = if (revealPay) policy?.get(Policies.name) else null,
        baseAmountPaise = if (revealPay) emp[Employees.baseAmountOverride] ?: policy!![Policies.baseAmountPaise] else 0,
        salaryType = if (revealPay) policy?.get(Policies.salaryType) ?: "" else "",
        assignedClients = assigned,
    )
}

fun toPlan(row: ResultRow) = PlanDto(
    id = row[Plans.id],
    serviceId = row[Plans.serviceId],
    name = row[Plans.name],
    pricePaise = row[Plans.pricePaise],
    billingUnit = row[Plans.billingUnit],
    active = row[Plans.active],
)

fun toService(row: ResultRow, activeOnly: Boolean): ServiceDto {
    val plans = Plans.select { Plans.serviceId eq row[Services.id] }
        .filter { !activeOnly || it[Plans.active] }
        .map { toPlan(it) }
    return ServiceDto(
        id = row[Services.id],
        name = row[Services.name],
        description = row[Services.description],
        durationLabel = row[Services.durationLabel],
        shiftsLabel = row[Services.shiftsLabel],
        inclusions = row[Services.inclusions],
        exclusions = row[Services.exclusions],
        active = row[Services.active],
        sortOrder = row[Services.sortOrder],
        plans = plans,
    )
}

fun toBookingDto(id: String, role: String): BookingDto {
    val row = Bookings.select { Bookings.id eq id }.singleOrNull() ?: notFound("Booking not found.")
    val service = Services.select { Services.id eq row[Bookings.serviceId] }.singleOrNull()
    val plan = Plans.select { Plans.id eq row[Bookings.planId] }.singleOrNull()
    val assigned = row[Bookings.assignedEmployeeId]
    val reveal = role == "ADMIN" || role == "CLIENT"
    val candidates = if (role == "EMPLOYEE") emptyList() else {
        BookingCandidates.select { BookingCandidates.bookingId eq id }.map { toCard(it[BookingCandidates.employeeId], role == "ADMIN") }
    }
    return BookingDto(
        id = id,
        clientId = row[Bookings.clientId],
        clientName = userName(row[Bookings.clientId]),
        serviceId = row[Bookings.serviceId],
        serviceName = service?.get(Services.name) ?: "Service",
        planId = row[Bookings.planId],
        planName = plan?.get(Plans.name) ?: "Plan",
        pricePaise = if (role == "EMPLOYEE") 0 else plan?.get(Plans.pricePaise) ?: 0,
        status = row[Bookings.status],
        address = row[Bookings.address],
        city = row[Bookings.city],
        pincode = row[Bookings.pincode],
        latitude = row[Bookings.latitude],
        longitude = row[Bookings.longitude],
        startDate = row[Bookings.startDate],
        endDate = row[Bookings.endDate],
        shiftStart = row[Bookings.shiftStart],
        shiftEnd = row[Bookings.shiftEnd],
        notes = row[Bookings.notes],
        assignedEmployeeId = assigned,
        assignedEmployeeName = assigned?.let { userName(it) },
        assignedEmployeePhone = if (reveal && assigned != null) userRow(assigned)[Users.phone] else null,
        preferredEmployeeId = row[Bookings.preferredEmployeeId],
        cancelReason = row[Bookings.cancelReason],
        paymentStatus = invoiceStatus(id),
        candidates = candidates,
        createdAt = row[Bookings.createdAt],
    )
}

fun toAttendance(row: ResultRow): AttendanceDto {
    val client = Clients.select { Clients.id eq row[Attendance.clientId] }.singleOrNull()
    return AttendanceDto(
        id = row[Attendance.id],
        employeeId = row[Attendance.employeeId],
        employeeName = userName(row[Attendance.employeeId]),
        clientId = row[Attendance.clientId],
        clientName = userName(row[Attendance.clientId]),
        clientAddress = listOf(client?.get(Clients.address).orEmpty(), client?.get(Clients.city).orEmpty())
            .filter { it.isNotBlank() }.joinToString(", "),
        clientLat = client?.get(Clients.latitude),
        clientLng = client?.get(Clients.longitude),
        workDate = row[Attendance.workDate],
        shiftStart = row[Attendance.shiftStart],
        shiftEnd = row[Attendance.shiftEnd],
        checkInAt = row[Attendance.checkInAt],
        checkOutAt = row[Attendance.checkOutAt],
        checkInLat = row[Attendance.checkInLat],
        checkInLng = row[Attendance.checkInLng],
        checkOutLat = row[Attendance.checkOutLat],
        checkOutLng = row[Attendance.checkOutLng],
        checkInPhotoUrl = mediaUrl(row[Attendance.checkInPhotoId]),
        checkOutPhotoUrl = mediaUrl(row[Attendance.checkOutPhotoId]),
        checkInDistanceMeters = row[Attendance.checkInDistance],
        checkOutDistanceMeters = row[Attendance.checkOutDistance],
        lateMinutes = row[Attendance.lateMinutes],
        earlyMinutes = row[Attendance.earlyMinutes],
        workedMinutes = row[Attendance.workedMinutes],
        scheduledMinutes = row[Attendance.scheduledMinutes],
        status = row[Attendance.status],
        reviewStatus = row[Attendance.reviewStatus],
        clockSkew = row[Attendance.clockSkew],
        adminOverride = row[Attendance.adminOverride],
        adminNote = row[Attendance.adminNote],
    )
}

fun toInvoice(row: ResultRow) = InvoiceDto(
    id = row[Invoices.id],
    bookingId = row[Invoices.bookingId],
    clientId = row[Invoices.clientId],
    clientName = userName(row[Invoices.clientId]),
    amountPaise = row[Invoices.amountPaise],
    paidPaise = paidPaise(row[Invoices.id]),
    status = row[Invoices.status],
    issuedAt = row[Invoices.issuedAt],
    dueDate = row[Invoices.dueDate],
    description = row[Invoices.description],
)

fun ensureInvoice(bookingId: String) {
    if (Invoices.select { Invoices.bookingId eq bookingId }.any()) return
    val booking = Bookings.select { Bookings.id eq bookingId }.single()
    val plan = Plans.select { Plans.id eq booking[Bookings.planId] }.single()
    val service = Services.select { Services.id eq booking[Bookings.serviceId] }.single()
    Invoices.insert {
        it[id] = newId()
        it[Invoices.bookingId] = bookingId
        it[clientId] = booking[Bookings.clientId]
        it[amountPaise] = plan[Plans.pricePaise]
        it[status] = "UNPAID"
        it[issuedAt] = epochMs()
        it[dueDate] = booking[Bookings.startDate]
        it[description] = "${service[Services.name]} · ${plan[Plans.name]} · ${booking[Bookings.startDate]} to ${booking[Bookings.endDate]}"
    }
}

fun refreshInvoice(invoiceId: String) {
    val invoice = Invoices.select { Invoices.id eq invoiceId }.single()
    if (invoice[Invoices.status] == "CANCELLED") return
    val paid = paidPaise(invoiceId)
    val status = when {
        paid <= 0L -> "UNPAID"
        paid < invoice[Invoices.amountPaise] -> "PARTIAL"
        else -> "PAID"
    }
    Invoices.update({ Invoices.id eq invoiceId }) { it[Invoices.status] = status }
}

fun scheduleOn(employeeId: String, date: LocalDate): List<ScheduleItem> {
    return Assignments.select { (Assignments.employeeId eq employeeId) and (Assignments.status eq "ACTIVE") }
        .filter { onDate(it[Assignments.startDate], it[Assignments.endDate], date) }
        .map { row ->
            val client = Clients.select { Clients.id eq row[Assignments.clientId] }.single()
            val user = userRow(row[Assignments.clientId])
            val booking = Bookings.select { Bookings.id eq row[Assignments.bookingId] }.single()
            val service = Services.select { Services.id eq booking[Bookings.serviceId] }.singleOrNull()
            val attendance = Attendance.select {
                (Attendance.employeeId eq employeeId) and
                    (Attendance.clientId eq row[Assignments.clientId]) and
                    (Attendance.workDate eq date.toString())
            }.singleOrNull()
            ScheduleItem(
                assignmentId = row[Assignments.id],
                clientId = row[Assignments.clientId],
                clientName = user[Users.fullName],
                address = client[Clients.address],
                city = client[Clients.city],
                latitude = client[Clients.latitude],
                longitude = client[Clients.longitude],
                radiusMeters = client[Clients.radiusMeters],
                phone = user[Users.phone],
                serviceName = service?.get(Services.name) ?: "",
                shiftStart = row[Assignments.shiftStart],
                shiftEnd = row[Assignments.shiftEnd],
                startDate = row[Assignments.startDate],
                endDate = row[Assignments.endDate],
                workDate = date.toString(),
                attendance = attendance?.let { toAttendance(it) },
            )
        }
}

fun consented(employeeId: String): Boolean {
    val row = Consents.select { Consents.employeeId eq employeeId }
        .orderBy(Consents.createdAt to SortOrder.DESC)
        .firstOrNull() ?: return false
    return row[Consents.accepted] && row[Consents.policyVersion] == AppConfig.POLICY_VERSION
}

fun unreadCount(userId: String): Int =
    Notifications.select { (Notifications.userId eq userId) and (Notifications.isRead eq false) }.count().toInt()

fun assertUniqueContact(email: String?, phone: String?, exceptUserId: String? = null) {
    if (email != null) {
        val existing = Users.select { Users.email eq email }.singleOrNull()
        if (existing != null && existing[Users.id] != exceptUserId) bad("An account with this email already exists.")
    }
    if (phone != null) {
        val existing = Users.select { Users.phone eq phone }.singleOrNull()
        if (existing != null && existing[Users.id] != exceptUserId) bad("An account with this mobile number already exists.")
    }
}

fun issueSession(user: ResultRow): AuthResponse {
    val refresh = Tokens.random()
    RefreshTokens.insert {
        it[id] = newId()
        it[userId] = user[Users.id]
        it[tokenHash] = Tokens.sha256(refresh)
        it[expiresAt] = epochMs() + 30L * 24 * 60 * 60 * 1000
        it[revoked] = false
        it[createdAt] = epochMs()
    }
    return AuthResponse(
        accessToken = Tokens.access(user[Users.id], user[Users.role]),
        refreshToken = refresh,
        role = user[Users.role],
        userId = user[Users.id],
        name = user[Users.fullName],
        phone = user[Users.phone],
        email = user[Users.email],
    )
}

fun recordAttempt(key: String, success: Boolean) {
    LoginAttempts.insert {
        it[id] = newId()
        it[LoginAttempts.key] = key
        it[LoginAttempts.success] = success
        it[createdAt] = epochMs()
    }
}

fun ensureNotLocked(key: String) {
    val since = epochMs() - 15 * 60 * 1000
    val fails = LoginAttempts.select {
        (LoginAttempts.key eq key) and (LoginAttempts.success eq false) and (LoginAttempts.createdAt greater since)
    }.count()
    if (fails >= 8) tooMany("Too many attempts. Try again in 15 minutes.")
}
