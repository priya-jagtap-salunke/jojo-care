package `in`.jojocare.backend

import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.update
import java.nio.file.Files

fun listClients(query: String, status: String): List<ClientDto> = dbTx {
    val q = query.trim().lowercase().replace("%", "").replace("_", "")
    Users.select { Users.role eq "CLIENT" }.filter { user ->
        (status.isBlank() || status == "ALL" || user[Users.status] == status) &&
            (q.isBlank() || listOf(user[Users.fullName], user[Users.phone], user[Users.email]).joinToString(" ").lowercase().contains(q) ||
                Clients.select { Clients.id eq user[Users.id] }.singleOrNull()?.let {
                    listOf(it[Clients.city], it[Clients.clientCode], it[Clients.address]).joinToString(" ").lowercase().contains(q)
                } == true)
    }.map { toClientDto(it[Users.id]) }
}

fun createClient(actorId: String, body: ClientWrite): CreatedClient = dbTx {
    val name = Validate.text(body.fullName, "Name", max = 120)
    val phone = Validate.phone(body.phone)
    val email = Validate.email(body.email)
    val password = body.password.ifBlank { "Jo" + Tokens.random().filter { it.isLetterOrDigit() }.take(8) + "9" }
    Validate.password(password)
    if (body.status !in setOf("ACTIVE", "INACTIVE")) bad("Status must be active or inactive.")
    assertUniqueContact(email, phone)
    val idValue = newId()
    Users.insert {
        it[id] = idValue
        it[role] = "CLIENT"
        it[fullName] = name
        it[Users.email] = email
        it[Users.phone] = phone
        it[passwordHash] = Passwords.hash(password)
        it[status] = body.status
        it[createdAt] = epochMs()
    }
    insertClient(idValue, body)
    audit(actorId, "CLIENT_CREATE", "client", idValue, name)
    notify(idValue, "Welcome to JOJO CARE", "Your account is ready. Sign in with your email and the password shared by the team.")
    CreatedClient(toClientDto(idValue), if (body.password.isBlank()) password else null)
}

fun updateClient(actorId: String, id: String, body: ClientWrite): ClientDto = dbTx {
    val user = userRow(id)
    if (user[Users.role] != "CLIENT") bad("That account is not a parent.")
    val name = Validate.text(body.fullName, "Name", max = 120)
    val phone = Validate.phone(body.phone)
    val email = Validate.email(body.email)
    if (body.status !in setOf("ACTIVE", "INACTIVE", "ARCHIVED")) bad("Unknown status.")
    assertUniqueContact(email, phone, id)
    Users.update({ Users.id eq id }) {
        it[fullName] = name
        it[Users.email] = email
        it[Users.phone] = phone
        it[status] = body.status
        if (body.password.isNotBlank()) {
            Validate.password(body.password)
            it[passwordHash] = Passwords.hash(body.password)
        }
    }
    Clients.update({ Clients.id eq id }) {
        it[alternatePhone] = body.alternatePhone.trim().take(20)
        it[address] = body.address.trim().take(500)
        it[city] = body.city.trim().take(120)
        it[pincode] = Validate.pincode(body.pincode)
        it[latitude] = body.latitude
        it[longitude] = body.longitude
        it[radiusMeters] = Validate.radius(body.radiusMeters)
        it[notes] = body.notes.trim().take(2000)
    }
    audit(actorId, "CLIENT_UPDATE", "client", id, name)
    toClientDto(id)
}

fun updateOwnClient(userId: String, body: ClientSelfUpdate): ClientDto = dbTx {
    Validate.text(body.fullName, "Name", max = 120)
    Users.update({ Users.id eq userId }) { it[fullName] = body.fullName.trim() }
    Clients.update({ Clients.id eq userId }) {
        it[alternatePhone] = body.alternatePhone.trim().take(20)
        it[address] = body.address.trim().take(500)
        it[city] = body.city.trim().take(120)
        it[pincode] = Validate.pincode(body.pincode)
        it[latitude] = body.latitude
        it[longitude] = body.longitude
        it[notes] = body.notes.trim().take(2000)
    }
    audit(userId, "CLIENT_UPDATE", "client", userId, "self")
    toClientDto(userId)
}

private fun insertClient(idValue: String, body: ClientWrite) {
    Clients.insert {
        it[id] = idValue
        it[clientCode] = nextCode("client", "CL")
        it[alternatePhone] = body.alternatePhone.trim().take(20)
        it[address] = body.address.trim().take(500)
        it[city] = body.city.trim().take(120)
        it[pincode] = Validate.pincode(body.pincode)
        it[latitude] = body.latitude
        it[longitude] = body.longitude
        it[radiusMeters] = Validate.radius(body.radiusMeters)
        it[notes] = body.notes.trim().take(2000)
    }
}

fun archiveClient(actorId: String, id: String): Ack = dbTx {
    val user = userRow(id)
    if (user[Users.role] != "CLIENT") bad("That account is not a parent.")
    Users.update({ Users.id eq id }) { it[status] = "ARCHIVED" }
    Assignments.update({ (Assignments.clientId eq id) and (Assignments.status eq "ACTIVE") }) { it[status] = "ENDED" }
    RefreshTokens.update({ RefreshTokens.userId eq id }) { it[revoked] = true }
    audit(actorId, "CLIENT_ARCHIVE", "client", id, user[Users.fullName])
    notify(id, "Account archived", "Your JOJO CARE account has been archived. Contact support if this is unexpected.")
    Ack(message = "Client archived. Attendance and payments are kept.")
}

fun listBabies(clientId: String): List<BabyDto> = dbTx {
    Babies.select { Babies.clientId eq clientId }.map {
        BabyDto(it[Babies.id], clientId, it[Babies.name], it[Babies.dateOfBirth], it[Babies.gender], it[Babies.notes])
    }
}

fun saveBaby(actorId: String, clientId: String, babyId: String?, body: BabyWrite): BabyDto = dbTx {
    if (Users.select { (Users.id eq clientId) and (Users.role eq "CLIENT") }.empty()) notFound("Client not found.")
    val name = Validate.text(body.name, "Baby name", max = 120)
    if (body.dateOfBirth.isNotBlank()) Validate.date(body.dateOfBirth)
    val idValue = babyId ?: newId()
    if (babyId == null) {
        Babies.insert {
            it[id] = idValue
            it[Babies.clientId] = clientId
            it[Babies.name] = name
            it[dateOfBirth] = body.dateOfBirth.trim()
            it[gender] = body.gender.trim().take(20)
            it[notes] = body.notes.trim().take(1000)
        }
    } else {
        if (Babies.select { (Babies.id eq babyId) and (Babies.clientId eq clientId) }.empty()) notFound()
        Babies.update({ Babies.id eq babyId }) {
            it[Babies.name] = name
            it[dateOfBirth] = body.dateOfBirth.trim()
            it[gender] = body.gender.trim().take(20)
            it[notes] = body.notes.trim().take(1000)
        }
    }
    audit(actorId, "BABY_SAVE", "baby", idValue, name)
    BabyDto(idValue, clientId, name, body.dateOfBirth.trim(), body.gender.trim(), body.notes.trim())
}

fun listEmployees(query: String, status: String): List<EmployeeDto> = dbTx {
    val q = query.trim().lowercase()
    Users.select { Users.role eq "EMPLOYEE" }.filter { user ->
        (status.isBlank() || status == "ALL" || user[Users.status] == status ||
            Employees.select { Employees.id eq user[Users.id] }.singleOrNull()?.get(Employees.verificationStatus) == status) &&
            (q.isBlank() || listOf(user[Users.fullName], user[Users.phone], user[Users.email]).joinToString(" ").lowercase().contains(q))
    }.map { toEmployeeDto(it[Users.id], true) }
}

fun createEmployee(actorId: String, body: EmployeeWrite): EmployeeDto = dbTx {
    val saved = writeEmployee(null, body)
    audit(actorId, "EMPLOYEE_CREATE", "employee", saved, body.fullName)
    notify(saved, "Welcome to JOJO CARE", "Your caregiver account is ready. Sign in with your mobile number and the OTP we send.")
    toEmployeeDto(saved, true)
}

fun updateEmployee(actorId: String, id: String, body: EmployeeWrite): EmployeeDto = dbTx {
    writeEmployee(id, body)
    audit(actorId, "EMPLOYEE_UPDATE", "employee", id, body.fullName)
    toEmployeeDto(id, true)
}

private fun writeEmployee(existingId: String?, body: EmployeeWrite): String {
    val name = Validate.text(body.fullName, "Name", max = 120)
    val phone = Validate.phone(body.phone)
    val email = Validate.email(body.email)
    if (body.joiningDate.isNotBlank()) Validate.date(body.joiningDate)
    if (body.status !in setOf("ACTIVE", "INACTIVE")) bad("Status must be active or inactive.")
    if (body.policyId.isNotBlank() && Policies.select { Policies.id eq body.policyId }.empty()) bad("Choose a valid salary policy.")
    assertUniqueContact(email, phone, existingId)
    val idValue = existingId ?: newId()
    if (existingId == null) {
        Users.insert {
            it[id] = idValue
            it[role] = "EMPLOYEE"
            it[fullName] = name
            it[Users.email] = email
            it[Users.phone] = phone
            it[passwordHash] = null
            it[status] = body.status
            it[createdAt] = epochMs()
        }
        Employees.insert {
            it[id] = idValue
            it[employeeCode] = nextCode("employee", "EMP")
            it[address] = body.address.trim().take(500)
            it[emergencyContact] = body.emergencyContact.trim().take(40)
            it[designation] = body.designation.ifBlank { "Caregiver" }.take(120)
            it[joiningDate] = body.joiningDate.ifBlank { today().toString() }
            it[verificationStatus] = "PENDING"
            it[baseAmountOverride] = body.baseAmountPaise.takeIf { it > 0 }
            it[policyId] = body.policyId.ifBlank { null }
            it[visibleToClients] = false
            it[experienceYears] = body.experienceYears.coerceIn(0, 60)
            it[languages] = body.languages.trim().take(200)
            it[bio] = body.bio.trim().take(2000)
            it[photoMediaId] = null
        }
    } else {
        if (userRow(existingId)[Users.role] != "EMPLOYEE") bad("That account is not a caregiver.")
        Users.update({ Users.id eq existingId }) {
            it[fullName] = name
            it[Users.email] = email
            it[Users.phone] = phone
            it[status] = body.status
        }
        Employees.update({ Employees.id eq existingId }) {
            it[address] = body.address.trim().take(500)
            it[emergencyContact] = body.emergencyContact.trim().take(40)
            it[designation] = body.designation.ifBlank { "Caregiver" }.take(120)
            it[joiningDate] = body.joiningDate.ifBlank { today().toString() }
            it[baseAmountOverride] = body.baseAmountPaise.takeIf { it > 0 }
            it[policyId] = body.policyId.ifBlank { null }
            it[visibleToClients] = body.visibleToClients
            it[experienceYears] = body.experienceYears.coerceIn(0, 60)
            it[languages] = body.languages.trim().take(200)
            it[bio] = body.bio.trim().take(2000)
        }
    }
    return idValue
}

fun updateOwnEmployee(userId: String, body: EmployeeSelfUpdate): EmployeeDto = dbTx {
    Employees.update({ Employees.id eq userId }) {
        it[address] = body.address.trim().take(500)
        it[emergencyContact] = body.emergencyContact.trim().take(40)
    }
    toEmployeeDto(userId, true)
}

fun archiveEmployee(actorId: String, id: String): Ack = dbTx {
    val user = userRow(id)
    if (user[Users.role] != "EMPLOYEE") bad("That account is not a caregiver.")
    val open = Assignments.select { (Assignments.employeeId eq id) and (Assignments.status eq "ACTIVE") }.count()
    if (open > 0) bad("Reassign or end this caregiver's active families before archiving.")
    Users.update({ Users.id eq id }) { it[status] = "ARCHIVED" }
    Employees.update({ Employees.id eq id }) { it[visibleToClients] = false }
    RefreshTokens.update({ RefreshTokens.userId eq id }) { it[revoked] = true }
    audit(actorId, "EMPLOYEE_ARCHIVE", "employee", id, user[Users.fullName])
    Ack(message = "Caregiver archived. Attendance and salary history are kept.")
}

fun verifyEmployee(actorId: String, id: String, body: VerifyBody): EmployeeDto = dbTx {
    if (body.status !in setOf("PENDING", "VERIFIED", "REJECTED")) bad("Unknown verification status.")
    if (Employees.select { Employees.id eq id }.empty()) notFound("Employee not found.")
    Employees.update({ Employees.id eq id }) {
        it[verificationStatus] = body.status
        it[visibleToClients] = body.status == "VERIFIED" && body.visibleToClients
    }
    audit(actorId, "EMPLOYEE_VERIFY", "employee", id, "${body.status} ${body.note}".trim())
    notify(id, "Verification update", "Your verification status is now ${body.status.lowercase()}.")
    toEmployeeDto(id, true)
}

fun saveEmployeePhoto(actorId: String, employeeId: String, bytes: ByteArray): EmployeeDto {
    var written: java.nio.file.Path? = null
    try {
        return dbTx {
            if (Employees.select { Employees.id eq employeeId }.empty()) notFound("Employee not found.")
            val (mediaId, path) = storeFile(actorId, "EMPLOYEE_PHOTO", bytes, false)
            written = path
            Employees.update({ Employees.id eq employeeId }) { it[photoMediaId] = mediaId }
            audit(actorId, "EMPLOYEE_PHOTO", "employee", employeeId, mediaId)
            toEmployeeDto(employeeId, true)
        }
    } catch (e: Exception) {
        written?.let { Files.deleteIfExists(it) }
        throw e
    }
}

fun listCaregivers(includePhoneForAdmin: Boolean = false): List<CaregiverCard> = dbTx {
    Employees.select { (Employees.visibleToClients eq true) and (Employees.verificationStatus eq "VERIFIED") }
        .map { it[Employees.id] }
        .filter { userRow(it)[Users.status] == "ACTIVE" }
        .map { toCard(it, includePhoneForAdmin) }
}

fun listServices(activeOnly: Boolean): List<ServiceDto> = dbTx {
    Services.select { if (activeOnly) Services.active eq true else Services.sortOrder greaterEq 0 }
        .orderBy(Services.sortOrder to SortOrder.ASC)
        .map { toService(it, activeOnly) }
}

fun getService(id: String, activeOnly: Boolean): ServiceDto = dbTx {
    val row = Services.select { Services.id eq id }.singleOrNull() ?: notFound("Service not found.")
    if (activeOnly && !row[Services.active]) notFound("Service not found.")
    toService(row, activeOnly)
}

fun saveService(actorId: String, id: String?, body: ServiceWrite): ServiceDto = dbTx {
    val name = Validate.text(body.name, "Service name", max = 160)
    val idValue = id ?: newId()
    if (id == null) {
        Services.insert {
            it[Services.id] = idValue
            it[Services.name] = name
            it[description] = body.description.trim().take(4000)
            it[durationLabel] = body.durationLabel.trim().take(160)
            it[shiftsLabel] = body.shiftsLabel.trim().take(160)
            it[inclusions] = body.inclusions.trim().take(4000)
            it[exclusions] = body.exclusions.trim().take(4000)
            it[active] = body.active
            it[sortOrder] = body.sortOrder
        }
    } else {
        if (Services.select { Services.id eq id }.empty()) notFound()
        Services.update({ Services.id eq id }) {
            it[Services.name] = name
            it[description] = body.description.trim().take(4000)
            it[durationLabel] = body.durationLabel.trim().take(160)
            it[shiftsLabel] = body.shiftsLabel.trim().take(160)
            it[inclusions] = body.inclusions.trim().take(4000)
            it[exclusions] = body.exclusions.trim().take(4000)
            it[active] = body.active
            it[sortOrder] = body.sortOrder
        }
    }
    audit(actorId, "SERVICE_UPDATE", "service", idValue, name)
    toService(Services.select { Services.id eq idValue }.single(), false)
}

fun savePlan(actorId: String, id: String?, body: PlanWrite): PlanDto = dbTx {
    if (Services.select { Services.id eq body.serviceId }.empty()) bad("Choose a service.")
    if (body.billingUnit !in setOf("MONTH", "VISIT", "DAY")) bad("Billing unit must be MONTH, VISIT, or DAY.")
    if (body.pricePaise < 0) bad("Price cannot be negative.")
    val name = Validate.text(body.name, "Plan name", max = 160)
    val idValue = id ?: newId()
    if (id == null) {
        Plans.insert {
            it[Plans.id] = idValue
            it[serviceId] = body.serviceId
            it[Plans.name] = name
            it[pricePaise] = body.pricePaise
            it[billingUnit] = body.billingUnit
            it[active] = body.active
        }
    } else {
        Plans.update({ Plans.id eq id }) {
            it[Plans.name] = name
            it[pricePaise] = body.pricePaise
            it[billingUnit] = body.billingUnit
            it[active] = body.active
        }
    }
    audit(actorId, "PLAN_UPDATE", "plan", idValue, "$name ${inr(body.pricePaise)}")
    toPlan(Plans.select { Plans.id eq idValue }.single())
}
