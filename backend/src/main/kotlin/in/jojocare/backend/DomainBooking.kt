package `in`.jojocare.backend

import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.update
import java.time.LocalDate

private val openStatuses = listOf("REQUESTED", "PROFILES_SHARED", "INTERVIEW", "CONFIRMED", "ACTIVE", "REPLACEMENT_REQUESTED")

fun listBookings(clientId: String?, status: String?, role: String): List<BookingDto> = dbTx {
    rollBookings()
    Bookings.select { Bookings.createdAt greater 0 }
        .orderBy(Bookings.createdAt to SortOrder.DESC)
        .filter { row ->
            (clientId == null || row[Bookings.clientId] == clientId) &&
                (status.isNullOrBlank() || status == "ALL" || row[Bookings.status] == status)
        }
        .take(200)
        .map { toBookingDto(it[Bookings.id], role) }
}

fun getBooking(id: String, actor: Actor): BookingDto = dbTx {
    val row = Bookings.select { Bookings.id eq id }.singleOrNull() ?: notFound("Booking not found.")
    when (actor.role) {
        "CLIENT" -> if (row[Bookings.clientId] != actor.userId) forbidden()
        "EMPLOYEE" -> if (row[Bookings.assignedEmployeeId] != actor.userId) forbidden()
    }
    toBookingDto(id, actor.role)
}

fun createBooking(clientId: String, body: BookingWrite): BookingDto = dbTx {
    val service = Services.select { (Services.id eq body.serviceId) and (Services.active eq true) }.singleOrNull()
        ?: bad("That service is not available.")
    val plan = Plans.select { (Plans.id eq body.planId) and (Plans.serviceId eq service[Services.id]) and (Plans.active eq true) }.singleOrNull()
        ?: bad("Choose a valid plan.")
    val start = Validate.date(body.startDate)
    val end = Validate.date(body.endDate)
    if (LocalDate.parse(end).isBefore(LocalDate.parse(start))) bad("End date cannot be before the start date.")
    val shiftStart = Validate.time(body.shiftStart)
    val shiftEnd = Validate.time(body.shiftEnd)
    val address = Validate.text(body.address, "Address", max = 500)
    val idValue = newId()
    val now = epochMs()
    Bookings.insert {
        it[id] = idValue
        it[Bookings.clientId] = clientId
        it[serviceId] = service[Services.id]
        it[planId] = plan[Plans.id]
        it[status] = "REQUESTED"
        it[Bookings.address] = address
        it[city] = body.city.trim().take(120)
        it[pincode] = Validate.pincode(body.pincode)
        it[latitude] = body.latitude
        it[longitude] = body.longitude
        it[startDate] = start
        it[endDate] = end
        it[Bookings.shiftStart] = shiftStart
        it[Bookings.shiftEnd] = shiftEnd
        it[notes] = body.notes.trim().take(2000)
        it[preferredEmployeeId] = null
        it[assignedEmployeeId] = null
        it[cancelReason] = ""
        it[createdAt] = now
        it[updatedAt] = now
    }
    if (body.latitude != null && body.longitude != null) {
        Clients.update({ Clients.id eq clientId }) {
            it[latitude] = body.latitude
            it[longitude] = body.longitude
            it[Clients.address] = address
            it[city] = body.city.trim().take(120)
            it[pincode] = Validate.pincode(body.pincode)
        }
    }
    if (body.babyName.isNotBlank()) {
        Babies.insert {
            it[id] = newId()
            it[Babies.clientId] = clientId
            it[name] = body.babyName.trim().take(120)
            it[dateOfBirth] = body.babyDob.trim()
            it[gender] = ""
            it[notes] = ""
        }
    }
    audit(clientId, "BOOKING_CREATE", "booking", idValue, service[Services.name])
    notifyRole("ADMIN", "New booking request", "${userName(clientId)} requested ${service[Services.name]}.")
    notify(clientId, "Request received", "We have your ${service[Services.name]} request. Profiles will be shared after review.")
    toBookingDto(idValue, "CLIENT")
}

fun shareCandidates(actorId: String, bookingId: String, body: CandidateBody): BookingDto = dbTx {
    val booking = Bookings.select { Bookings.id eq bookingId }.singleOrNull() ?: notFound()
    if (booking[Bookings.status] !in setOf("REQUESTED", "PROFILES_SHARED", "INTERVIEW")) {
        bad("Profiles can be shared before the booking is confirmed.")
    }
    if (body.employeeIds.isEmpty()) bad("Choose at least one caregiver.")
    body.employeeIds.distinct().forEach { employeeId ->
        val emp = Employees.select { Employees.id eq employeeId }.singleOrNull() ?: bad("Unknown caregiver.")
        if (emp[Employees.verificationStatus] != "VERIFIED") bad("${userName(employeeId)} is not verified yet.")
        if (userRow(employeeId)[Users.status] != "ACTIVE") bad("${userName(employeeId)} is not active.")
        if (BookingCandidates.select { (BookingCandidates.bookingId eq bookingId) and (BookingCandidates.employeeId eq employeeId) }.empty()) {
            BookingCandidates.insert {
                it[id] = newId()
                it[BookingCandidates.bookingId] = bookingId
                it[BookingCandidates.employeeId] = employeeId
                it[createdAt] = epochMs()
            }
        }
    }
    Bookings.update({ Bookings.id eq bookingId }) {
        it[status] = "PROFILES_SHARED"
        it[updatedAt] = epochMs()
    }
    audit(actorId, "BOOKING_STATUS", "booking", bookingId, "PROFILES_SHARED")
    notify(booking[Bookings.clientId], "Caregiver profiles are ready", "Open your booking to review the caregivers we shortlisted.")
    toBookingDto(bookingId, "ADMIN")
}

fun preferCaregiver(clientId: String, bookingId: String, employeeId: String): BookingDto = dbTx {
    val booking = Bookings.select { Bookings.id eq bookingId }.singleOrNull() ?: notFound()
    if (booking[Bookings.clientId] != clientId) forbidden()
    if (BookingCandidates.select { (BookingCandidates.bookingId eq bookingId) and (BookingCandidates.employeeId eq employeeId) }.empty()) {
        bad("Choose one of the caregivers shared with you.")
    }
    Bookings.update({ Bookings.id eq bookingId }) {
        it[preferredEmployeeId] = employeeId
        it[status] = "INTERVIEW"
        it[updatedAt] = epochMs()
    }
    audit(clientId, "BOOKING_PREFER", "booking", bookingId, employeeId)
    notifyRole("ADMIN", "Caregiver preference", "${userName(clientId)} prefers ${userName(employeeId)}.")
    notify(clientId, "Preference saved", "We will arrange the next step with ${userName(employeeId)}.")
    toBookingDto(bookingId, "CLIENT")
}

fun assignEmployee(actorId: String, bookingId: String, employeeId: String, note: String): BookingDto = dbTx {
    val booking = Bookings.select { Bookings.id eq bookingId }.singleOrNull() ?: notFound()
    if (booking[Bookings.status] in setOf("CANCELLED", "COMPLETED")) bad("This booking is closed.")
    val emp = Employees.select { Employees.id eq employeeId }.singleOrNull() ?: notFound("Caregiver not found.")
    if (emp[Employees.verificationStatus] != "VERIFIED" || userRow(employeeId)[Users.status] != "ACTIVE") {
        bad("Assign a verified, active caregiver.")
    }
    Assignments.update({ (Assignments.bookingId eq bookingId) and (Assignments.status eq "ACTIVE") }) { it[status] = "ENDED" }
    val start = booking[Bookings.startDate]
    val status = if (LocalDate.parse(start).isAfter(today())) "CONFIRMED" else "ACTIVE"
    Assignments.insert {
        it[id] = newId()
        it[Assignments.bookingId] = bookingId
        it[Assignments.employeeId] = employeeId
        it[clientId] = booking[Bookings.clientId]
        it[startDate] = start
        it[endDate] = booking[Bookings.endDate]
        it[shiftStart] = booking[Bookings.shiftStart]
        it[shiftEnd] = booking[Bookings.shiftEnd]
        it[Assignments.status] = "ACTIVE"
        it[createdAt] = epochMs()
    }
    Bookings.update({ Bookings.id eq bookingId }) {
        it[assignedEmployeeId] = employeeId
        it[Bookings.status] = status
        it[updatedAt] = epochMs()
    }
    ensureInvoice(bookingId)
    audit(actorId, "BOOKING_ASSIGN", "booking", bookingId, "$employeeId $note".trim())
    notify(booking[Bookings.clientId], "Caregiver confirmed", "${userName(employeeId)} is confirmed for your booking.")
    notify(employeeId, "New family assigned", "You have been assigned to ${userName(booking[Bookings.clientId])}.")
    toBookingDto(bookingId, "ADMIN")
}

fun replaceEmployee(actorId: String, bookingId: String, employeeId: String, note: String): BookingDto = dbTx {
    val booking = Bookings.select { Bookings.id eq bookingId }.singleOrNull() ?: notFound()
    val previous = booking[Bookings.assignedEmployeeId]
    if (previous == employeeId) bad("Choose a different caregiver.")
    val updated = assignInside(actorId, booking, employeeId, note, "BOOKING_REPLACE")
    if (previous != null) notify(previous, "Assignment ended", "You are no longer assigned to ${userName(booking[Bookings.clientId])}.")
    updated
}

private fun assignInside(actorId: String, booking: org.jetbrains.exposed.sql.ResultRow, employeeId: String, note: String, action: String): BookingDto {
    return assignEmployee(actorId, booking[Bookings.id], employeeId, note).also {
        audit(actorId, action, "booking", booking[Bookings.id], note)
    }
}

fun setBookingStatus(actorId: String, bookingId: String, status: String, note: String): BookingDto = dbTx {
    val booking = Bookings.select { Bookings.id eq bookingId }.singleOrNull() ?: notFound()
    val allowed = mapOf(
        "REQUESTED" to setOf("CANCELLED", "PROFILES_SHARED"),
        "PROFILES_SHARED" to setOf("CANCELLED", "INTERVIEW"),
        "INTERVIEW" to setOf("CANCELLED", "PROFILES_SHARED"),
        "CONFIRMED" to setOf("CANCELLED", "ACTIVE", "REPLACEMENT_REQUESTED"),
        "ACTIVE" to setOf("COMPLETED", "CANCELLED", "REPLACEMENT_REQUESTED"),
        "REPLACEMENT_REQUESTED" to setOf("CANCELLED", "ACTIVE"),
    )
    val current = booking[Bookings.status]
    if (status !in (allowed[current] ?: emptySet())) bad("Cannot move this booking from $current to $status.")
    if (status == "ACTIVE" && booking[Bookings.assignedEmployeeId] == null) bad("Assign a caregiver before starting care.")
    Bookings.update({ Bookings.id eq bookingId }) {
        it[Bookings.status] = status
        it[updatedAt] = epochMs()
        if (status == "CANCELLED") it[cancelReason] = note.trim().take(1000)
    }
    if (status == "CANCELLED" || status == "COMPLETED") {
        Assignments.update({ (Assignments.bookingId eq bookingId) and (Assignments.status eq "ACTIVE") }) { it[Assignments.status] = "ENDED" }
        if (status == "CANCELLED") {
            Invoices.select { Invoices.bookingId eq bookingId }.forEach { inv ->
                val paid = paidPaise(inv[Invoices.id])
                Invoices.update({ Invoices.id eq inv[Invoices.id] }) {
                    it[Invoices.status] = if (paid > 0) "REFUND_DUE" else "CANCELLED"
                }
            }
        }
    }
    audit(actorId, "BOOKING_STATUS", "booking", bookingId, "$status $note".trim())
    notify(booking[Bookings.clientId], "Booking update", "Your booking is now ${status.replace('_', ' ').lowercase()}.")
    booking[Bookings.assignedEmployeeId]?.let { notify(it, "Booking update", "A booking with ${userName(booking[Bookings.clientId])} is now ${status.replace('_', ' ').lowercase()}.") }
    toBookingDto(bookingId, "ADMIN")
}

fun cancelOwnBooking(clientId: String, bookingId: String, reason: String): BookingDto = dbTx {
    val booking = Bookings.select { Bookings.id eq bookingId }.singleOrNull() ?: notFound()
    if (booking[Bookings.clientId] != clientId) forbidden()
    if (booking[Bookings.status] !in setOf("REQUESTED", "PROFILES_SHARED", "INTERVIEW")) {
        bad("Care has moved ahead. Ask support to cancel or request a replacement.")
    }
    setBookingStatus(clientId, bookingId, "CANCELLED", reason.ifBlank { "Cancelled by parent" })
}

fun requestReplacement(clientId: String, bookingId: String, reason: String): BookingDto = dbTx {
    val booking = Bookings.select { Bookings.id eq bookingId }.singleOrNull() ?: notFound()
    if (booking[Bookings.clientId] != clientId) forbidden()
    if (booking[Bookings.status] !in setOf("CONFIRMED", "ACTIVE")) bad("A replacement can be requested after a caregiver is confirmed.")
    Bookings.update({ Bookings.id eq bookingId }) {
        it[status] = "REPLACEMENT_REQUESTED"
        it[notes] = (booking[Bookings.notes] + "\nReplacement: " + reason.trim()).take(2000)
        it[updatedAt] = epochMs()
    }
    audit(clientId, "BOOKING_REPLACE", "booking", bookingId, reason)
    notifyRole("ADMIN", "Replacement requested", "${userName(clientId)} asked for a different caregiver.")
    notify(clientId, "Replacement requested", "We will share another caregiver shortly.")
    toBookingDto(bookingId, "CLIENT")
}

fun openStatusesFor(clientId: String): List<String> = openStatuses
