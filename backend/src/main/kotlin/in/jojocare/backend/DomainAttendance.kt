package `in`.jojocare.backend

import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.update
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

fun createChallenge(employeeId: String, purpose: String): ChallengeResponse = dbTx {
    if (purpose !in setOf("CHECK_IN", "CHECK_OUT")) bad("Unknown capture purpose.")
    val nonce = Tokens.sha256(newId() + epochMs()).take(48)
    val exp = epochMs() + 120_000
    CaptureChallenges.insert {
        it[CaptureChallenges.nonce] = nonce
        it[CaptureChallenges.employeeId] = employeeId
        it[CaptureChallenges.purpose] = purpose
        it[expiresAt] = exp
        it[used] = false
    }
    ChallengeResponse(nonce, exp)
}

private class Spot(
    val assignment: ResultRow,
    val hereLat: Double,
    val hereLng: Double,
    val distance: Double,
    val accuracy: Float,
    val skew: Boolean,
)

fun checkIn(employeeId: String, fields: Map<String, String>, bytes: ByteArray): AttendanceDto =
    guarded(employeeId, fields, bytes, "CHECK_IN") { spot, track ->
        val day = today().toString()
        val clientId = spot.assignment[Assignments.clientId]
        val existing = Attendance.select {
            (Attendance.employeeId eq employeeId) and (Attendance.clientId eq clientId) and (Attendance.workDate eq day)
        }.singleOrNull()
        if (existing?.get(Attendance.checkInAt) != null) conflict("Check-in is already recorded for this client today.")
        val (photoId, path) = storeFile(employeeId, "CHECK_IN", bytes, false)
        track(path)
        val date = today()
        val grace = policyRow(employeeId)[Policies.graceMinutes]
        val now = epochMs()
        val idValue = existing?.get(Attendance.id) ?: newId()
        if (existing == null) {
            Attendance.insert {
                it[id] = idValue
                it[Attendance.employeeId] = employeeId
                it[Attendance.clientId] = clientId
                it[assignmentId] = spot.assignment[Assignments.id]
                it[workDate] = day
                it[shiftStart] = spot.assignment[Assignments.shiftStart]
                it[shiftEnd] = spot.assignment[Assignments.shiftEnd]
                it[checkInAt] = now
                it[checkOutAt] = null
                it[checkInLat] = spot.hereLat
                it[checkInLng] = spot.hereLng
                it[checkOutLat] = null
                it[checkOutLng] = null
                it[checkInAccuracy] = spot.accuracy.toDouble()
                it[checkOutAccuracy] = null
                it[checkInPhotoId] = photoId
                it[checkOutPhotoId] = null
                it[checkInDistance] = spot.distance.toInt()
                it[checkOutDistance] = null
                it[lateMinutes] = ShiftTime.lateMinutes(now, date, spot.assignment[Assignments.shiftStart], grace)
                it[earlyMinutes] = 0
                it[workedMinutes] = 0
                it[scheduledMinutes] = ShiftTime.scheduledMinutes(date, spot.assignment[Assignments.shiftStart], spot.assignment[Assignments.shiftEnd])
                it[status] = "INCOMPLETE"
                it[reviewStatus] = "PENDING"
                it[clockSkew] = spot.skew
                it[adminOverride] = false
                it[adminNote] = ""
                it[createdAt] = now
                it[updatedAt] = now
            }
        }
        audit(employeeId, "ATTENDANCE_CHECK_IN", "attendance", idValue, "within ${spot.distance.toInt()}m")
        notifyRole("ADMIN", "Check-in", "${userName(employeeId)} checked in with ${userName(clientId)}.")
        toAttendance(Attendance.select { Attendance.id eq idValue }.single())
    }

fun checkOut(employeeId: String, fields: Map<String, String>, bytes: ByteArray): AttendanceDto =
    guarded(employeeId, fields, bytes, "CHECK_OUT") { spot, track ->
        val day = today().toString()
        val clientId = spot.assignment[Assignments.clientId]
        val existing = Attendance.select {
            (Attendance.employeeId eq employeeId) and (Attendance.clientId eq clientId) and (Attendance.workDate eq day)
        }.singleOrNull() ?: bad("Check in before checking out. This shift is still incomplete.")
        if (existing[Attendance.checkInAt] == null || existing[Attendance.checkInPhotoId] == null) {
            bad("Check-in photo is missing, so this shift cannot be completed.")
        }
        if (existing[Attendance.checkOutAt] != null) conflict("Check-out is already recorded for this shift.")
        val (photoId, path) = storeFile(employeeId, "CHECK_OUT", bytes, false)
        track(path)
        val now = epochMs()
        val date = LocalDate.parse(existing[Attendance.workDate])
        val grace = policyRow(employeeId)[Policies.graceMinutes]
        val worked = ((now - existing[Attendance.checkInAt]!!) / 60_000L).toInt().coerceAtLeast(0)
        Attendance.update({ Attendance.id eq existing[Attendance.id] }) {
            it[checkOutAt] = now
            it[checkOutLat] = spot.hereLat
            it[checkOutLng] = spot.hereLng
            it[checkOutAccuracy] = spot.accuracy.toDouble()
            it[checkOutPhotoId] = photoId
            it[checkOutDistance] = spot.distance.toInt()
            it[earlyMinutes] = ShiftTime.earlyMinutes(now, date, existing[Attendance.shiftStart], existing[Attendance.shiftEnd], grace)
            it[workedMinutes] = worked
            it[status] = "COMPLETE"
            it[reviewStatus] = "PENDING"
            it[clockSkew] = existing[Attendance.clockSkew] || spot.skew
            it[updatedAt] = now
        }
        audit(employeeId, "ATTENDANCE_CHECK_OUT", "attendance", existing[Attendance.id], "within ${spot.distance.toInt()}m")
        notify(clientId, "Caregiver check-out", "${userName(employeeId)} checked out.")
        notifyRole("ADMIN", "Check-out awaiting review", "${userName(employeeId)} completed a shift that still needs approval.")
        toAttendance(Attendance.select { Attendance.id eq existing[Attendance.id] }.single())
    }

private fun guarded(
    employeeId: String,
    fields: Map<String, String>,
    bytes: ByteArray,
    purpose: String,
    block: (Spot, (Path) -> Unit) -> AttendanceDto,
): AttendanceDto {
    var written: Path? = null
    try {
        return dbTx {
            if (bytes.isEmpty()) bad("The photo was empty.")
            val clientId = fields["clientId"] ?: bad("Choose the client for this attendance.")
            val assignment = Assignments.select {
                (Assignments.employeeId eq employeeId) and (Assignments.clientId eq clientId) and (Assignments.status eq "ACTIVE")
            }.firstOrNull { onDate(it[Assignments.startDate], it[Assignments.endDate], today()) }
                ?: forbidden("You are not assigned to this client today.")
            val client = Clients.select { Clients.id eq clientId }.single()
            val clientLat = client[Clients.latitude] ?: bad("This client's home location is not set. Ask an admin to save the map pin before attendance.")
            val clientLng = client[Clients.longitude] ?: bad("This client's home location is not set. Ask an admin to save the map pin before attendance.")
            val hereLat = fields["latitude"]?.toDoubleOrNull() ?: bad("Turn on location and try again.")
            val hereLng = fields["longitude"]?.toDoubleOrNull() ?: bad("Turn on location and try again.")
            if (hereLat !in -90.0..90.0 || hereLng !in -180.0..180.0) bad("Location is invalid.")
            if (fields["isMock"] == "true") bad("Mock location was detected. Attendance was rejected.")
            if (fields["captureSource"] != "camera") bad("Photos must be taken with the live camera. Gallery uploads are not accepted.")
            val accuracy = fields["accuracy"]?.toFloatOrNull() ?: bad("GPS accuracy is required.")
            if (accuracy <= 0 || accuracy > AppConfig.maxAccuracyMeters) {
                bad("GPS accuracy is ${accuracy.toInt()}m, which is too poor. Move outdoors and try again.")
            }
            val nonce = fields["nonce"] ?: bad("Capture session expired. Start again.")
            val challenge = CaptureChallenges.select { CaptureChallenges.nonce eq nonce }.singleOrNull()
                ?: bad("Capture session expired. Start again.")
            if (challenge[CaptureChallenges.employeeId] != employeeId || challenge[CaptureChallenges.used] ||
                challenge[CaptureChallenges.expiresAt] < epochMs() || challenge[CaptureChallenges.purpose] != purpose
            ) bad("Capture session expired. Start again.")
            CaptureChallenges.update({ CaptureChallenges.nonce eq nonce }) { it[used] = true }
            val distance = Geo.meters(hereLat, hereLng, clientLat, clientLng)
            if (distance > client[Clients.radiusMeters].coerceAtLeast(50)) {
                bad("You are ${distance.toInt()}m from the client's home. The allowed radius is ${client[Clients.radiusMeters]}m.")
            }
            val device = fields["deviceTime"]?.toLongOrNull()
            val skew = device != null && kotlin.math.abs(device - epochMs()) > 10 * 60 * 1000
            block(Spot(assignment, hereLat, hereLng, distance, accuracy, skew)) { written = it }
        }
    } catch (e: Exception) {
        written?.let { Files.deleteIfExists(it) }
        val message = e.message.orEmpty()
        if (e !is ApiException && (message.contains("Unique", true) || message.contains("23505"))) {
            conflict("Attendance was already submitted for this shift.")
        }
        throw e
    }
}

fun listAttendance(date: String?, status: String?, employeeId: String?, clientId: String?): List<AttendanceDto> = dbTx {
    Attendance.select { Attendance.createdAt greater 0 }.filter { row ->
        (date.isNullOrBlank() || row[Attendance.workDate] == date) &&
            (status.isNullOrBlank() || status == "ALL" || row[Attendance.status] == status || row[Attendance.reviewStatus] == status) &&
            (employeeId.isNullOrBlank() || row[Attendance.employeeId] == employeeId) &&
            (clientId.isNullOrBlank() || row[Attendance.clientId] == clientId)
    }.sortedByDescending { it[Attendance.workDate] + it[Attendance.createdAt] }.take(300).map { toAttendance(it) }
}

fun missingAttendance(date: String): List<MissingAttendance> = dbTx {
    val day = if (date.isBlank()) today() else LocalDate.parse(Validate.date(date))
    Assignments.select { Assignments.status eq "ACTIVE" }
        .filter { onDate(it[Assignments.startDate], it[Assignments.endDate], day) }
        .filter { row ->
            Attendance.select {
                (Attendance.employeeId eq row[Assignments.employeeId]) and
                    (Attendance.clientId eq row[Assignments.clientId]) and
                    (Attendance.workDate eq day.toString())
            }.empty()
        }
        .map { row ->
            MissingAttendance(
                employeeId = row[Assignments.employeeId],
                employeeName = userName(row[Assignments.employeeId]),
                clientId = row[Assignments.clientId],
                clientName = userName(row[Assignments.clientId]),
                shiftStart = row[Assignments.shiftStart],
                shiftEnd = row[Assignments.shiftEnd],
                workDate = day.toString(),
            )
        }
}

fun reviewAttendance(actorId: String, id: String, body: ReviewBody): AttendanceDto = dbTx {
    val row = Attendance.select { Attendance.id eq id }.singleOrNull() ?: notFound()
    when (body.decision) {
        "APPROVED" -> {
            if (row[Attendance.status] != "COMPLETE") {
                bad("This shift is incomplete. Both photos are required before approval, unless you record an audited correction.")
            }
            Attendance.update({ Attendance.id eq id }) {
                it[reviewStatus] = "APPROVED"
                it[adminNote] = body.note.trim().take(1000)
                it[updatedAt] = epochMs()
            }
        }
        "REJECTED" -> {
            if (body.note.trim().length < 3) bad("Add a short reason for the rejection.")
            Attendance.update({ Attendance.id eq id }) {
                it[reviewStatus] = "REJECTED"
                it[adminNote] = body.note.trim().take(1000)
                it[updatedAt] = epochMs()
            }
        }
        else -> bad("Decision must be APPROVED or REJECTED.")
    }
    audit(actorId, "ATTENDANCE_REVIEW", "attendance", id, "${body.decision} ${body.note}".trim())
    notify(row[Attendance.employeeId], "Attendance reviewed", "Your shift on ${row[Attendance.workDate]} was ${body.decision.lowercase()}.")
    toAttendance(Attendance.select { Attendance.id eq id }.single())
}

fun correctAttendance(actorId: String, id: String, body: CorrectBody): AttendanceDto = dbTx {
    val note = body.note.trim()
    if (note.length < 10) bad("Describe the correction in at least 10 characters. The original times stay in the audit log.")
    val row = Attendance.select { Attendance.id eq id }.singleOrNull() ?: notFound()
    val checkInAt = body.checkInAt ?: row[Attendance.checkInAt]
    val checkOutAt = body.checkOutAt ?: row[Attendance.checkOutAt]
    if (checkInAt != null && checkOutAt != null && checkOutAt < checkInAt) bad("Check-out cannot be before check-in.")
    val bothPhotos = row[Attendance.checkInPhotoId] != null && row[Attendance.checkOutPhotoId] != null
    if (body.markComplete && !bothPhotos && note.length < 10) bad("A note is required to complete a shift that is missing a photo.")
    val complete = (bothPhotos && checkInAt != null && checkOutAt != null) || body.markComplete
    val date = LocalDate.parse(row[Attendance.workDate])
    val grace = policyRow(row[Attendance.employeeId])[Policies.graceMinutes]
    val late = if (checkInAt != null) ShiftTime.lateMinutes(checkInAt, date, row[Attendance.shiftStart], grace) else 0
    val early = if (checkOutAt != null) ShiftTime.earlyMinutes(checkOutAt, date, row[Attendance.shiftStart], row[Attendance.shiftEnd], grace) else 0
    val worked = if (checkInAt != null && checkOutAt != null) ((checkOutAt - checkInAt) / 60_000L).toInt().coerceAtLeast(0) else 0
    Attendance.update({ Attendance.id eq id }) {
        it[Attendance.checkInAt] = checkInAt
        it[Attendance.checkOutAt] = checkOutAt
        it[lateMinutes] = late
        it[earlyMinutes] = early
        it[workedMinutes] = if (complete) worked else 0
        it[status] = if (complete) "COMPLETE" else "INCOMPLETE"
        it[reviewStatus] = "PENDING"
        it[adminOverride] = body.markComplete && !bothPhotos
        it[adminNote] = note.take(1000)
        it[updatedAt] = epochMs()
    }
    audit(
        actorId,
        "ATTENDANCE_CORRECT",
        "attendance",
        id,
        "in ${row[Attendance.checkInAt]} -> $checkInAt, out ${row[Attendance.checkOutAt]} -> $checkOutAt. $note",
    )
    toAttendance(Attendance.select { Attendance.id eq id }.single())
}
