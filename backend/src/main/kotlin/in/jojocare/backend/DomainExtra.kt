package `in`.jojocare.backend

import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.or
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.update
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

const val MONITORING_POLICY = """JOJO CARE work-session monitoring

What is recorded
During a shift, and only after you accept this policy, the app can store:
- that you consented, and when
- the start and end of the work session
- how many minutes JOJO CARE itself was on screen
- the total time the screen was on, as a single number

What is never recorded
- messages, photos, passwords, or keystrokes
- the names of personal apps
- anything outside the shift session you submit
- anything if you decline

Check-in photos and location are separate. They are required for attendance and are shared with the assigned family and JOJO CARE administrators.

You can decline monitoring and still check in. If you decline, administrators see attendance only, not screen time.

A notification stays visible while a work session is being recorded. This phone is not secretly monitored.

On a personal Android phone the system does not let an ordinary app measure work reliably in the background, so figures can be incomplete. A company-owned device managed with Android Enterprise can send the same aggregate numbers through an admin-visible source marked enterprise. JOJO CARE does not collect personal app content in either case."""

fun monitoringPolicy() = MonitoringPolicy(AppConfig.POLICY_VERSION, "Work session monitoring", MONITORING_POLICY)

fun adminDashboard(adminId: String): AdminDashboard = dbTx {
    rollBookings()
    val day = today()
    val clients = Users.select { Users.role eq "CLIENT" }.toList()
    val employees = Users.select { Users.role eq "EMPLOYEE" }.toList()
    val attendanceToday = Attendance.select { Attendance.workDate eq day.toString() }.map { toAttendance(it) }
    val onDuty = attendanceToday.count { it.checkInAt != null && it.checkOutAt == null && it.reviewStatus != "REJECTED" }
    val services = Bookings.select { Bookings.status inList listOf("ACTIVE", "CONFIRMED", "REPLACEMENT_REQUESTED") }
        .count { onDate(it[Bookings.startDate], it[Bookings.endDate], day) }
    val pending = Attendance.select { (Attendance.status eq "COMPLETE") and (Attendance.reviewStatus eq "PENDING") }.count().toInt()
    val incomplete = Attendance.select { (Attendance.status eq "INCOMPLETE") and (Attendance.reviewStatus neq "REJECTED") }.count().toInt()
    val missing = Assignments.select { Assignments.status eq "ACTIVE" }.count { row ->
        onDate(row[Assignments.startDate], row[Assignments.endDate], day) && Attendance.select {
            (Attendance.employeeId eq row[Assignments.employeeId]) and (Attendance.clientId eq row[Assignments.clientId]) and (Attendance.workDate eq day.toString())
        }.empty()
    }
    val run = PayrollRuns.select {
        (PayrollRuns.periodYear eq day.year) and (PayrollRuns.periodMonth eq day.monthValue) and (PayrollRuns.status eq "APPROVED")
    }.singleOrNull()
    val payroll = if (run == null) 0L else Slips.select { Slips.runId eq run[PayrollRuns.id] }.sumOf { it[Slips.netPaise] }
    AdminDashboard(
        totalClients = clients.size,
        activeClients = clients.count { it[Users.status] == "ACTIVE" },
        totalEmployees = employees.size,
        employeesOnDuty = onDuty,
        todayServices = services,
        pendingApprovals = pending,
        incompleteAttendance = incomplete,
        missingToday = missing,
        monthNetPayrollPaise = payroll,
        openTickets = Tickets.select { Tickets.status eq "OPEN" }.count().toInt(),
        unreadNotifications = unreadCount(adminId),
        todayAttendance = attendanceToday.take(30),
    )
}

fun clientDashboard(clientId: String): ClientDashboard = dbTx {
    rollBookings()
    val profile = toClientDto(clientId)
    val booking = profile.activeBookingId?.let { toBookingDto(it, "CLIENT") }
    val recent = Attendance.select { Attendance.clientId eq clientId }
        .sortedByDescending { it[Attendance.workDate] }
        .take(20)
        .map { toAttendance(it) }
    ClientDashboard(
        profile = profile,
        booking = booking,
        todayAttendance = recent.firstOrNull { it.workDate == today().toString() },
        recentAttendance = recent,
        invoices = Invoices.select { Invoices.clientId eq clientId }.map { toInvoice(it) },
        unreadNotifications = unreadCount(clientId),
    )
}

fun employeeDashboard(employeeId: String): EmployeeDashboard = dbTx {
    rollBookings()
    EmployeeDashboard(toEmployeeDto(employeeId, true), scheduleOn(employeeId, today()), unreadCount(employeeId), consented(employeeId))
}

fun employeeSchedule(employeeId: String, from: String, to: String): List<ScheduleItem> = dbTx {
    val start = LocalDate.parse(Validate.date(from.ifBlank { today().toString() }))
    val end = LocalDate.parse(Validate.date(to.ifBlank { start.plusDays(6).toString() }))
    val items = mutableListOf<ScheduleItem>()
    var cursor = start
    while (!cursor.isAfter(end)) {
        items += scheduleOn(employeeId, cursor)
        cursor = cursor.plusDays(1)
    }
    items
}

fun listNotifications(userId: String): List<NotificationDto> = dbTx {
    Notifications.select { Notifications.userId eq userId }
        .orderBy(Notifications.createdAt to SortOrder.DESC)
        .take(100)
        .map { NotificationDto(it[Notifications.id], it[Notifications.title], it[Notifications.body], it[Notifications.isRead], it[Notifications.createdAt]) }
}

fun markNotification(userId: String, id: String): Ack = dbTx {
    Notifications.update({ (Notifications.id eq id) and (Notifications.userId eq userId) }) { it[isRead] = true }
    Ack()
}

fun broadcast(actorId: String, body: BroadcastBody): Ack = dbTx {
    if (body.role !in setOf("CLIENT", "EMPLOYEE", "ADMIN", "ALL")) bad("Choose a role.")
    val title = Validate.text(body.title, "Title", max = 120)
    val text = Validate.text(body.body, "Message", max = 1000)
    val roles = if (body.role == "ALL") listOf("CLIENT", "EMPLOYEE", "ADMIN") else listOf(body.role)
    roles.forEach { notifyRole(it, title, text) }
    audit(actorId, "BROADCAST", "notification", body.role, title)
    Ack(message = "Notification sent")
}

fun listTickets(actor: Actor): List<TicketDto> = dbTx {
    Tickets.select { if (actor.role == "ADMIN") Tickets.createdAt greater 0 else Tickets.userId eq actor.userId }
        .orderBy(Tickets.createdAt to SortOrder.DESC)
        .map { toTicket(it) }
}

fun getTicket(actor: Actor, id: String): TicketDetail = dbTx {
    val ticket = Tickets.select { Tickets.id eq id }.singleOrNull() ?: notFound()
    if (actor.role != "ADMIN" && ticket[Tickets.userId] != actor.userId) forbidden()
    TicketDetail(
        toTicket(ticket),
        TicketMessages.select { TicketMessages.ticketId eq id }.orderBy(TicketMessages.createdAt to SortOrder.ASC).map {
            TicketMessageDto(it[TicketMessages.id], it[TicketMessages.senderId], userName(it[TicketMessages.senderId]), it[TicketMessages.body], it[TicketMessages.createdAt])
        },
    )
}

fun createTicket(actor: Actor, body: TicketWrite): TicketDetail = dbTx {
    if (actor.role == "ADMIN") bad("Reply from the support queue instead of opening a ticket as admin.")
    val subject = Validate.text(body.subject, "Subject", max = 160)
    val message = Validate.text(body.message, "Message", max = 2000)
    val idValue = newId()
    val now = epochMs()
    Tickets.insert {
        it[id] = idValue
        it[userId] = actor.userId
        it[Tickets.subject] = subject
        it[status] = "OPEN"
        it[createdAt] = now
    }
    TicketMessages.insert {
        it[id] = newId()
        it[ticketId] = idValue
        it[senderId] = actor.userId
        it[TicketMessages.body] = message
        it[createdAt] = now
    }
    notifyRole("ADMIN", "Support request", subject)
    getTicket(actor, idValue)
}

fun replyTicket(actor: Actor, id: String, message: String): TicketDetail = dbTx {
    val ticket = Tickets.select { Tickets.id eq id }.singleOrNull() ?: notFound()
    if (actor.role != "ADMIN" && ticket[Tickets.userId] != actor.userId) forbidden()
    val text = Validate.text(message, "Message", max = 2000)
    TicketMessages.insert {
        it[TicketMessages.id] = newId()
        it[ticketId] = id
        it[senderId] = actor.userId
        it[body] = text
        it[createdAt] = epochMs()
    }
    if (ticket[Tickets.status] == "CLOSED" && actor.role != "ADMIN") {
        Tickets.update({ Tickets.id eq id }) { it[status] = "OPEN" }
    }
    val target = if (actor.role == "ADMIN") ticket[Tickets.userId] else null
    if (target != null) notify(target, "Support reply", text.take(140))
    else notifyRole("ADMIN", "Support reply", "${userName(actor.userId)} replied.")
    getTicket(actor, id)
}

fun closeTicket(actorId: String, id: String): TicketDetail = dbTx {
    if (Tickets.select { Tickets.id eq id }.empty()) notFound()
    Tickets.update({ Tickets.id eq id }) { it[status] = "CLOSED" }
    audit(actorId, "TICKET_CLOSE", "ticket", id, "")
    getTicket(Actor(actorId, "ADMIN"), id)
}

private fun toTicket(row: org.jetbrains.exposed.sql.ResultRow) = TicketDto(
    id = row[Tickets.id],
    userId = row[Tickets.userId],
    userName = userName(row[Tickets.userId]),
    subject = row[Tickets.subject],
    status = row[Tickets.status],
    createdAt = row[Tickets.createdAt],
)

fun listInvoices(clientId: String?): List<InvoiceDto> = dbTx {
    Invoices.select { if (clientId == null) Invoices.issuedAt greater 0 else Invoices.clientId eq clientId }
        .map { toInvoice(it) }
}

fun listPayments(clientId: String?): List<PaymentDto> = dbTx {
    Payments.select { if (clientId == null) Payments.receivedAt greater 0 else Payments.clientId eq clientId }
        .orderBy(Payments.receivedAt to SortOrder.DESC)
        .map {
            PaymentDto(it[Payments.id], it[Payments.invoiceId], it[Payments.clientId], it[Payments.amountPaise], it[Payments.method], it[Payments.note], it[Payments.receivedAt])
        }
}

fun recordPayment(actorId: String, body: PaymentWrite): PaymentDto = dbTx {
    if (body.method !in setOf("CASH", "UPI", "BANK", "CARD")) bad("Method must be cash, UPI, bank, or card.")
    if (body.amountPaise <= 0) bad("Enter an amount.")
    val invoice = Invoices.select { Invoices.id eq body.invoiceId }.singleOrNull() ?: notFound("Invoice not found.")
    if (invoice[Invoices.status] in setOf("CANCELLED", "PAID")) bad("This invoice is ${invoice[Invoices.status].lowercase()}.")
    val remaining = invoice[Invoices.amountPaise] - paidPaise(invoice[Invoices.id])
    if (body.amountPaise > remaining) bad("This is more than the outstanding ${inr(remaining)}.")
    val idValue = newId()
    val now = epochMs()
    Payments.insert {
        it[id] = idValue
        it[invoiceId] = invoice[Invoices.id]
        it[clientId] = invoice[Invoices.clientId]
        it[amountPaise] = body.amountPaise
        it[method] = body.method
        it[note] = body.note.trim().take(400)
        it[receivedAt] = now
        it[recordedBy] = actorId
    }
    refreshInvoice(invoice[Invoices.id])
    audit(actorId, "PAYMENT_RECORD", "payment", idValue, inr(body.amountPaise))
    notify(invoice[Invoices.clientId], "Payment recorded", "${inr(body.amountPaise)} was recorded by ${body.method}.")
    PaymentDto(idValue, invoice[Invoices.id], invoice[Invoices.clientId], body.amountPaise, body.method, body.note.trim(), now)
}

fun listLeaves(employeeId: String?): List<LeaveDto> = dbTx {
    Leaves.select { if (employeeId == null) Leaves.createdAt greater 0 else Leaves.employeeId eq employeeId }
        .orderBy(Leaves.createdAt to SortOrder.DESC)
        .map { toLeave(it) }
}

fun requestLeave(employeeId: String, body: LeaveWrite): LeaveDto = dbTx {
    if (body.type !in setOf("PAID", "UNPAID", "SICK")) bad("Leave type must be paid, unpaid, or sick.")
    val start = LocalDate.parse(Validate.date(body.startDate))
    val end = LocalDate.parse(Validate.date(body.endDate))
    if (end.isBefore(start)) bad("End date cannot be before the start date.")
    val days = ChronoUnitDays(start, end)
    if (days > 31) bad("Ask for at most 31 days at a time.")
    val idValue = newId()
    Leaves.insert {
        it[id] = idValue
        it[Leaves.employeeId] = employeeId
        it[startDate] = start.toString()
        it[endDate] = end.toString()
        it[type] = body.type
        it[reason] = body.reason.trim().take(1000)
        it[status] = "PENDING"
        it[reviewNote] = ""
        it[createdAt] = epochMs()
    }
    notifyRole("ADMIN", "Leave request", "${userName(employeeId)} requested ${body.type.lowercase()} leave.")
    toLeave(Leaves.select { Leaves.id eq idValue }.single())
}

private fun ChronoUnitDays(start: LocalDate, end: LocalDate) = java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1

fun reviewLeave(actorId: String, id: String, body: LeaveReviewBody): LeaveDto = dbTx {
    if (body.decision !in setOf("APPROVED", "REJECTED")) bad("Decision must be approved or rejected.")
    val row = Leaves.select { Leaves.id eq id }.singleOrNull() ?: notFound()
    Leaves.update({ Leaves.id eq id }) {
        it[status] = body.decision
        it[reviewNote] = body.note.trim().take(1000)
    }
    audit(actorId, "LEAVE_REVIEW", "leave", id, body.decision)
    notify(row[Leaves.employeeId], "Leave ${body.decision.lowercase()}", "Your leave from ${row[Leaves.startDate]} was ${body.decision.lowercase()}.")
    toLeave(Leaves.select { Leaves.id eq id }.single())
}

private fun toLeave(row: org.jetbrains.exposed.sql.ResultRow) = LeaveDto(
    id = row[Leaves.id],
    employeeId = row[Leaves.employeeId],
    employeeName = userName(row[Leaves.employeeId]),
    startDate = row[Leaves.startDate],
    endDate = row[Leaves.endDate],
    type = row[Leaves.type],
    reason = row[Leaves.reason],
    status = row[Leaves.status],
    reviewNote = row[Leaves.reviewNote],
    createdAt = row[Leaves.createdAt],
)

fun saveConsent(employeeId: String, body: ConsentBody): Ack = dbTx {
    if (body.policyVersion != AppConfig.POLICY_VERSION) bad("Open the latest monitoring policy and read it before continuing.")
    val idValue = newId()
    Consents.insert {
        it[id] = idValue
        it[Consents.employeeId] = employeeId
        it[policyVersion] = body.policyVersion
        it[accepted] = body.accepted
        it[createdAt] = epochMs()
    }
    audit(employeeId, "MONITORING_CONSENT", "consent", idValue, "accepted=${body.accepted}")
    Ack(message = if (body.accepted) "Monitoring consent saved" else "You declined screen-time monitoring. Attendance still works.")
}

fun saveWorkSession(employeeId: String, body: SessionBody, source: String, note: String): Ack = dbTx {
    val consent = Consents.select { (Consents.employeeId eq employeeId) and (Consents.accepted eq true) and (Consents.policyVersion eq AppConfig.POLICY_VERSION) }
        .orderBy(Consents.createdAt to SortOrder.DESC).firstOrNull()
        ?: bad("This employee has not accepted the monitoring policy.")
    val day = LocalDate.parse(Validate.date(body.shiftDate))
    if (day.isAfter(today()) || day.isBefore(today().minusDays(1))) bad("Work sessions can only be submitted for the current shift.")
    if (body.endedAt < body.startedAt) bad("Session end is before the start.")
    val span = ((body.endedAt - body.startedAt) / 1000L).toInt()
    if (span > 16 * 60 * 60) bad("A work session cannot be longer than 16 hours.")
    WorkSessions.insert {
        it[id] = newId()
        it[WorkSessions.employeeId] = employeeId
        it[consentId] = consent[Consents.id]
        it[shiftDate] = day.toString()
        it[startedAt] = body.startedAt
        it[endedAt] = body.endedAt
        it[jojoForegroundSeconds] = body.jojoForegroundSeconds.coerceIn(0, span)
        it[deviceActiveSeconds] = body.deviceActiveSeconds.coerceIn(0, span)
        it[WorkSessions.recordedSource] = source
        it[WorkSessions.note] = note.take(300)
        it[createdAt] = epochMs()
    }
    Ack(message = "Work session saved")
}

fun monitoringRows(): MonitoringList = dbTx {
    val since = today().minusDays(30).toString()
    val items = WorkSessions.select { WorkSessions.shiftDate greaterEq since }.map {
        MonitoringRow(
            id = it[WorkSessions.id],
            employeeId = it[WorkSessions.employeeId],
            employeeName = userName(it[WorkSessions.employeeId]),
            shiftDate = it[WorkSessions.shiftDate],
            startedAt = it[WorkSessions.startedAt],
            endedAt = it[WorkSessions.endedAt],
            jojoForegroundSeconds = it[WorkSessions.jojoForegroundSeconds],
            deviceActiveSeconds = it[WorkSessions.deviceActiveSeconds],
            source = it[WorkSessions.recordedSource],
            note = it[WorkSessions.note],
        )
    }
    val active = Users.select { (Users.role eq "EMPLOYEE") and (Users.status eq "ACTIVE") }.count().toInt()
    val consented = Users.select { (Users.role eq "EMPLOYEE") and (Users.status eq "ACTIVE") }.count { consented(it[Users.id]) }
    MonitoringList(items, consented, active)
}

fun addDocument(actor: Actor, subjectType: String, subjectId: String, title: String, bytes: ByteArray): DocumentDto {
    if (subjectType !in setOf("CLIENT", "EMPLOYEE")) bad("Unknown document owner.")
    if (actor.role != "ADMIN" && subjectId != actor.userId) forbidden()
    if (actor.role == "CLIENT" && subjectType != "CLIENT") forbidden()
    if (actor.role == "EMPLOYEE" && subjectType != "EMPLOYEE") forbidden()
    var written: Path? = null
    try {
        return dbTx {
            val name = Validate.text(title, "Document title", max = 160)
            val (mediaId, path) = storeFile(actor.userId, "DOCUMENT", bytes, true)
            written = path
            val idValue = newId()
            Documents.insert {
                it[id] = idValue
                it[Documents.mediaId] = mediaId
                it[Documents.subjectType] = subjectType
                it[Documents.subjectId] = subjectId
                it[Documents.title] = name
                it[uploadedBy] = actor.userId
                it[createdAt] = epochMs()
            }
            audit(actor.userId, "DOCUMENT_UPLOAD", "document", idValue, name)
            DocumentDto(idValue, name, subjectType, subjectId, mediaUrl(mediaId)!!, epochMs())
        }
    } catch (e: Exception) {
        written?.let { Files.deleteIfExists(it) }
        throw e
    }
}

fun listDocuments(actor: Actor, subjectType: String, subjectId: String): List<DocumentDto> = dbTx {
    if (actor.role != "ADMIN" && subjectId != actor.userId) forbidden()
    Documents.select { (Documents.subjectType eq subjectType) and (Documents.subjectId eq subjectId) }.map {
        DocumentDto(it[Documents.id], it[Documents.title], subjectType, subjectId, mediaUrl(it[Documents.mediaId])!!, it[Documents.createdAt])
    }
}

fun overview(fromRaw: String, toRaw: String): OverviewReport = dbTx {
    val from = LocalDate.parse(Validate.date(fromRaw.ifBlank { today().withDayOfMonth(1).toString() }))
    val to = LocalDate.parse(Validate.date(toRaw.ifBlank { today().toString() }))
    val fromMs = from.atStartOfDay(ShiftTime.zone).toInstant().toEpochMilli()
    val toMs = to.plusDays(1).atStartOfDay(ShiftTime.zone).toInstant().toEpochMilli()
    val newClients = Users.select { (Users.role eq "CLIENT") and (Users.createdAt greaterEq fromMs) }
        .count { it[Users.createdAt] < toMs }
    val bookings = Bookings.select { Bookings.createdAt greaterEq fromMs }.filter { it[Bookings.createdAt] < toMs }
    val attendance = Attendance.select { Attendance.workDate greaterEq from.toString() }.filter { it[Attendance.workDate] <= to.toString() }
    val payments = Payments.select { Payments.receivedAt greaterEq fromMs }.filter { it[Payments.receivedAt] < toMs }
    val outstanding = Invoices.select { Invoices.status inList listOf("UNPAID", "PARTIAL", "REFUND_DUE") }.sumOf {
        (it[Invoices.amountPaise] - paidPaise(it[Invoices.id])).coerceAtLeast(0)
    }
    OverviewReport(
        from = from.toString(),
        to = to.toString(),
        newClients = newClients,
        newBookings = bookings.size,
        confirmedBookings = bookings.count { it[Bookings.status] in setOf("CONFIRMED", "ACTIVE", "COMPLETED") },
        cancelledBookings = bookings.count { it[Bookings.status] == "CANCELLED" },
        attendanceComplete = attendance.count { it[Attendance.status] == "COMPLETE" },
        attendanceIncomplete = attendance.count { it[Attendance.status] == "INCOMPLETE" },
        attendanceApproved = attendance.count { it[Attendance.reviewStatus] == "APPROVED" },
        revenuePaise = payments.sumOf { it[Payments.amountPaise] },
        outstandingPaise = outstanding,
        openTickets = Tickets.select { Tickets.status eq "OPEN" }.count().toInt(),
    )
}

fun listAudit(): List<AuditDto> = dbTx {
    AuditLogs.select { AuditLogs.createdAt greater 0 }.orderBy(AuditLogs.createdAt to SortOrder.DESC).take(200).map {
        AuditDto(it[AuditLogs.id], it[AuditLogs.actorId], userName(it[AuditLogs.actorId]).ifBlank { it[AuditLogs.actorId] }, it[AuditLogs.action], it[AuditLogs.entity], it[AuditLogs.entityId], it[AuditLogs.detail], it[AuditLogs.createdAt])
    }
}

fun mediaFor(actor: Actor, id: String): Pair<ByteArray, String> = dbTx {
    val row = Media.select { Media.id eq id }.singleOrNull() ?: notFound("File not found.")
    if (!canRead(actor, row)) forbidden("You cannot view this file.")
    val path = AppConfig.uploadDir.resolve(row[Media.storagePath]).normalize()
    val fromDisk = if (path.startsWith(AppConfig.uploadDir.normalize()) && Files.exists(path)) Files.readAllBytes(path) else null
    val bytes = fromDisk ?: row[Media.payload]?.bytes ?: notFound("File not found.")
    bytes to row[Media.contentType]
}

private fun canRead(actor: Actor, row: org.jetbrains.exposed.sql.ResultRow): Boolean {
    if (actor.role == "ADMIN") return true
    val id = row[Media.id]
    if (row[Media.ownerUserId] == actor.userId) return true
    val attendance = Attendance.select { (Attendance.checkInPhotoId eq id) or (Attendance.checkOutPhotoId eq id) }.firstOrNull()
    if (attendance != null) return actor.userId == attendance[Attendance.employeeId] || actor.userId == attendance[Attendance.clientId]
    val emp = Employees.select { Employees.photoMediaId eq id }.singleOrNull()
    if (emp != null) {
        if (actor.userId == emp[Employees.id]) return true
        if (actor.role == "CLIENT" && emp[Employees.visibleToClients] && emp[Employees.verificationStatus] == "VERIFIED") return true
        if (actor.role == "CLIENT") {
            return Assignments.select {
                (Assignments.employeeId eq emp[Employees.id]) and (Assignments.clientId eq actor.userId) and (Assignments.status eq "ACTIVE")
            }.any()
        }
    }
    val doc = Documents.select { Documents.mediaId eq id }.singleOrNull()
    return doc != null && doc[Documents.subjectId] == actor.userId
}
