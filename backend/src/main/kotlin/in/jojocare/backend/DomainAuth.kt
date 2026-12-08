package `in`.jojocare.backend

import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.update

fun loginWithPassword(emailRaw: String, password: String, role: String): AuthResponse {
    val email = Validate.email(emailRaw) ?: bad("Enter your email.")
    dbTx { ensureNotLocked(email) }
    val user = dbTx { Users.select { Users.email eq email }.singleOrNull() }
    val ok = user != null && user[Users.role] == role && user[Users.status] == "ACTIVE" && Passwords.verify(password, user[Users.passwordHash])
    if (!ok) {
        dbTx {
            recordAttempt(email, false)
            audit(user?.get(Users.id) ?: "unknown", "AUTH_LOGIN_FAILED", "user", email, role)
        }
        bad("Email or password is incorrect.")
    }
    return dbTx {
        recordAttempt(email, true)
        audit(user!![Users.id], "AUTH_LOGIN", "user", user[Users.id], role)
        issueSession(user)
    }
}

fun registerClient(body: RegisterBody): AuthResponse = dbTx {
    val name = Validate.text(body.fullName, "Name", max = 120)
    val phone = Validate.phone(body.phone)
    val email = Validate.email(body.email) ?: bad("Enter your email.")
    Validate.password(body.password)
    assertUniqueContact(email, phone)
    val idValue = newId()
    val now = epochMs()
    Users.insert {
        it[id] = idValue
        it[role] = "CLIENT"
        it[fullName] = name
        it[Users.email] = email
        it[Users.phone] = phone
        it[passwordHash] = Passwords.hash(body.password)
        it[status] = "ACTIVE"
        it[createdAt] = now
    }
    Clients.insert {
        it[id] = idValue
        it[clientCode] = nextCode("client", "CL")
        it[alternatePhone] = body.alternatePhone.trim().take(20)
        it[address] = body.address.trim().take(500)
        it[city] = body.city.trim().take(120)
        it[pincode] = Validate.pincode(body.pincode)
        it[latitude] = null
        it[longitude] = null
        it[radiusMeters] = 150
        it[notes] = ""
    }
    val user = userRow(idValue)
    audit(idValue, "AUTH_REGISTER", "client", idValue, name)
    notifyRole("ADMIN", "New parent account", "$name created an account.")
    issueSession(user)
}

fun requestOtp(phoneRaw: String, purpose: String, role: String): OtpResponse = dbTx {
    val phone = Validate.phone(phoneRaw)
    val hourAgo = epochMs() - 3_600_000
    val recent = OtpCodes.select {
        (OtpCodes.phone eq phone) and (OtpCodes.purpose eq purpose) and (OtpCodes.createdAt greater hourAgo)
    }.count()
    if (recent >= 5) tooMany("Too many OTP requests. Try again in an hour.")
    val latest = OtpCodes.select { (OtpCodes.phone eq phone) and (OtpCodes.purpose eq purpose) }
        .orderBy(OtpCodes.createdAt to SortOrder.DESC).firstOrNull()
    if (latest != null && epochMs() - latest[OtpCodes.createdAt] < 30_000) {
        tooMany("Please wait 30 seconds before requesting another OTP.")
    }
    val user = Users.select { (Users.phone eq phone) and (Users.role eq role) }.singleOrNull()
    val message = "If this mobile number is registered, an OTP has been sent."
    if (user == null || user[Users.status] != "ACTIVE") {
        OtpResponse(message)
    } else {
        val code = Tokens.otpCode()
        OtpCodes.update({ (OtpCodes.phone eq phone) and (OtpCodes.purpose eq purpose) and (OtpCodes.consumed eq false) }) {
            it[consumed] = true
        }
        OtpCodes.insert {
            it[id] = newId()
            it[OtpCodes.phone] = phone
            it[OtpCodes.purpose] = purpose
            it[codeHash] = Tokens.otpHash(code)
            it[expiresAt] = epochMs() + 5 * 60 * 1000
            it[attempts] = 0
            it[consumed] = false
            it[createdAt] = epochMs()
        }
        if (AppConfig.devReturnOtp) println("DEV OTP for $phone ($purpose): $code")
        OtpResponse(message, devOtp = if (AppConfig.devReturnOtp) code else null)
    }
}

fun verifyEmployeeOtp(phoneRaw: String, code: String): AuthResponse {
    val phone = Validate.phone(phoneRaw)
    val otp = dbTx { openOtp(phone, "EMPLOYEE_LOGIN") }
    if (!Tokens.same(Tokens.otpHash(code.trim()), otp[OtpCodes.codeHash])) {
        dbTx { OtpCodes.update({ OtpCodes.id eq otp[OtpCodes.id] }) { it[attempts] = otp[OtpCodes.attempts] + 1 } }
        bad("The OTP is incorrect or has expired.")
    }
    return dbTx {
        OtpCodes.update({ OtpCodes.id eq otp[OtpCodes.id] }) { it[consumed] = true }
        val user = Users.select { (Users.phone eq phone) and (Users.role eq "EMPLOYEE") and (Users.status eq "ACTIVE") }.singleOrNull()
            ?: bad("The OTP is incorrect or has expired.")
        audit(user[Users.id], "AUTH_LOGIN", "employee", user[Users.id], "otp")
        issueSession(user)
    }
}

fun requestPasswordOtp(phoneRaw: String): OtpResponse = requestOtp(phoneRaw, "CLIENT_RESET", "CLIENT")

fun verifyPasswordOtp(phoneRaw: String, code: String): ResetTokenResponse {
    val phone = Validate.phone(phoneRaw)
    val otp = dbTx { openOtp(phone, "CLIENT_RESET") }
    if (!Tokens.same(Tokens.otpHash(code.trim()), otp[OtpCodes.codeHash])) {
        dbTx { OtpCodes.update({ OtpCodes.id eq otp[OtpCodes.id] }) { it[attempts] = otp[OtpCodes.attempts] + 1 } }
        bad("The OTP is incorrect or has expired.")
    }
    return dbTx {
        OtpCodes.update({ OtpCodes.id eq otp[OtpCodes.id] }) { it[consumed] = true }
        val user = Users.select { (Users.phone eq phone) and (Users.role eq "CLIENT") and (Users.status eq "ACTIVE") }.singleOrNull()
            ?: bad("The OTP is incorrect or has expired.")
        val token = Tokens.random()
        PasswordResets.insert {
            it[id] = newId()
            it[userId] = user[Users.id]
            it[tokenHash] = Tokens.sha256(token)
            it[expiresAt] = epochMs() + 15 * 60 * 1000
            it[consumed] = false
        }
        ResetTokenResponse(token)
    }
}

private fun openOtp(phone: String, purpose: String) = OtpCodes.select {
    (OtpCodes.phone eq phone) and (OtpCodes.purpose eq purpose) and (OtpCodes.consumed eq false)
}.orderBy(OtpCodes.createdAt to SortOrder.DESC).firstOrNull()?.takeIf {
    it[OtpCodes.expiresAt] >= epochMs() && it[OtpCodes.attempts] < 5
} ?: bad("The OTP is incorrect or has expired.")

fun resetPassword(body: ResetBody): Ack = dbTx {
    Validate.password(body.newPassword)
    val row = PasswordResets.select { (PasswordResets.tokenHash eq Tokens.sha256(body.resetToken)) and (PasswordResets.consumed eq false) }
        .singleOrNull() ?: bad("This reset has expired. Request a new OTP.")
    if (row[PasswordResets.expiresAt] < epochMs()) bad("This reset has expired. Request a new OTP.")
    Users.update({ Users.id eq row[PasswordResets.userId] }) { it[passwordHash] = Passwords.hash(body.newPassword) }
    PasswordResets.update({ PasswordResets.id eq row[PasswordResets.id] }) { it[consumed] = true }
    RefreshTokens.update({ RefreshTokens.userId eq row[PasswordResets.userId] }) { it[revoked] = true }
    audit(row[PasswordResets.userId], "PASSWORD_RESET", "user", row[PasswordResets.userId], "")
    Ack(message = "Password updated. You can sign in.")
}

fun refreshSession(refreshToken: String): AuthResponse = dbTx {
    val row = RefreshTokens.select { (RefreshTokens.tokenHash eq Tokens.sha256(refreshToken)) and (RefreshTokens.revoked eq false) }
        .singleOrNull() ?: unauthorized("Session expired. Sign in again.")
    if (row[RefreshTokens.expiresAt] < epochMs()) unauthorized("Session expired. Sign in again.")
    RefreshTokens.update({ RefreshTokens.id eq row[RefreshTokens.id] }) { it[revoked] = true }
    val user = userRow(row[RefreshTokens.userId])
    if (user[Users.status] != "ACTIVE") forbidden("This account is inactive.")
    issueSession(user)
}

fun logout(userId: String): Ack = dbTx {
    RefreshTokens.update({ RefreshTokens.userId eq userId }) { it[revoked] = true }
    audit(userId, "AUTH_LOGOUT", "user", userId, "")
    Ack(message = "Signed out")
}

fun changePassword(userId: String, body: ChangePasswordBody): Ack = dbTx {
    val user = userRow(userId)
    if (user[Users.role] == "EMPLOYEE") forbidden("Caregivers sign in with an OTP, not a password.")
    if (!Passwords.verify(body.currentPassword, user[Users.passwordHash])) bad("Current password is incorrect.")
    Validate.password(body.newPassword)
    Users.update({ Users.id eq userId }) { it[passwordHash] = Passwords.hash(body.newPassword) }
    RefreshTokens.update({ (RefreshTokens.userId eq userId) }) { it[revoked] = true }
    audit(userId, "PASSWORD_CHANGE", "user", userId, "")
    Ack(message = "Password changed. Sign in again on this device.")
}

fun me(userId: String): MeResponse = dbTx {
    val user = userRow(userId)
    MeResponse(user[Users.id], user[Users.role], user[Users.fullName], user[Users.phone], user[Users.email], user[Users.status])
}
