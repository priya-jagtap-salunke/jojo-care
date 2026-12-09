package `in`.jojocare.backend

import at.favre.lib.crypto.bcrypt.BCrypt
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.HttpStatusCode
import java.nio.file.Path
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object AppConfig {
    val env: String = System.getenv("APP_ENV") ?: "development"
    val jwtSecret: String = System.getenv("JWT_SECRET") ?: "dev-only-change-me-jojo-care-secret-key-32"
    val otpPepper: String = System.getenv("OTP_PEPPER") ?: "dev-otp-pepper-change-me"
    val devReturnOtp: Boolean = env != "production" && !System.getenv("DEV_RETURN_OTP").equals("false", true)
    val uploadDir: Path = Path.of(System.getenv("UPLOAD_DIR") ?: "data/uploads").toAbsolutePath()
    val dataDir: Path = Path.of(System.getenv("DATA_DIR") ?: "data").toAbsolutePath()
    private val parsedDatabase = System.getenv("DATABASE_URL")?.let { jdbcFromDatabaseUrl(it) }
    val jdbcUrl: String = System.getenv("JDBC_URL")?.takeIf { it.isNotBlank() }
        ?: parsedDatabase?.first
        ?: "jdbc:h2:file:${dataDir.resolve("jojo").toString().replace('\\', '/')};DB_CLOSE_ON_EXIT=FALSE"
    val jdbcUser: String = System.getenv("JDBC_USER")?.takeIf { it.isNotBlank() }
        ?: parsedDatabase?.second
        ?: if (jdbcUrl.startsWith("jdbc:postgresql")) "jojo" else "sa"
    val jdbcPassword: String = System.getenv("JDBC_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: parsedDatabase?.third
        ?: if (jdbcUrl.startsWith("jdbc:postgresql")) "jojo" else ""
    val maxAccuracyMeters: Float = System.getenv("ATTENDANCE_MAX_ACCURACY_METERS")?.toFloatOrNull() ?: 80f
    val adminEmail: String = (System.getenv("ADMIN_EMAIL") ?: "admin@jojocare.in").trim().lowercase()
    val adminInitialPassword: String = System.getenv("ADMIN_INITIAL_PASSWORD") ?: if (env == "production") "" else "JojoAdmin@2026"
    const val POLICY_VERSION = "1.0"

    fun assertSafe() {
        if (env != "production") return
        if (jwtSecret.contains("dev-only")) error("Set JWT_SECRET before running in production.")
        if (otpPepper.contains("dev-otp")) error("Set OTP_PEPPER before running in production.")
        if (jdbcUrl.startsWith("jdbc:h2")) error("Production requires PostgreSQL. Set JDBC_URL.")
    }
}

private fun jdbcFromDatabaseUrl(raw: String): Triple<String, String, String>? {
    val trimmed = raw.trim()
    val body = when {
        trimmed.startsWith("postgresql://") -> trimmed.removePrefix("postgresql://")
        trimmed.startsWith("postgres://") -> trimmed.removePrefix("postgres://")
        else -> return null
    }
    val at = body.lastIndexOf('@')
    if (at <= 0 || at == body.lastIndex) return null
    val userInfo = body.substring(0, at)
    val colon = userInfo.indexOf(':')
    if (colon <= 0) return null
    val user = java.net.URLDecoder.decode(userInfo.substring(0, colon), Charsets.UTF_8)
    val password = java.net.URLDecoder.decode(userInfo.substring(colon + 1), Charsets.UTF_8)
    val hostAndPath = body.substring(at + 1)
    val slash = hostAndPath.indexOf('/')
    if (slash <= 0) return null
    val hostPort = hostAndPath.substring(0, slash)
    val name = hostAndPath.substring(slash + 1).substringBefore('/').substringBefore('?')
    if (hostPort.isBlank() || name.isBlank()) return null
    val query = hostAndPath.substringAfter('?', "")
    val jdbcQuery = if (query.isBlank()) "" else "?$query"
    val host = hostPort.substringBefore(':')
    val port = hostPort.substringAfter(':', "5432").substringBefore('/')
    if (host.isBlank() || port.toIntOrNull() == null) return null
    return Triple(jdbcUrlForHost(host, port, name, jdbcQuery), user, password)
}

private fun jdbcUrlForHost(host: String, port: String, name: String, jdbcQuery: String): String {
    val params = linkedMapOf<String, String>()
    jdbcQuery.removePrefix("?").split('&').filter { it.isNotBlank() }.forEach { part ->
        val key = part.substringBefore('=')
        if (key.isNotBlank()) params[key] = part.substringAfter('=', "")
    }
    if (host.endsWith(".supabase.com") || host.endsWith(".supabase.co")) {
        params.putIfAbsent("sslmode", "require")
        if (host.contains("pooler.supabase.com")) params.putIfAbsent("prepareThreshold", "0")
    }
    val query = if (params.isEmpty()) "" else params.entries.joinToString("&", prefix = "?") { (key, value) ->
        if (value.isEmpty()) key else "$key=$value"
    }
    return "jdbc:postgresql://$host:$port/$name$query"
}

class ApiException(val status: HttpStatusCode, message: String) : Exception(message)

fun bad(message: String): Nothing = throw ApiException(HttpStatusCode.BadRequest, message)
fun forbidden(message: String = "You do not have access to this area."): Nothing = throw ApiException(HttpStatusCode.Forbidden, message)
fun unauthorized(message: String = "Sign in required."): Nothing = throw ApiException(HttpStatusCode.Unauthorized, message)
fun notFound(message: String = "Not found."): Nothing = throw ApiException(HttpStatusCode.NotFound, message)
fun conflict(message: String): Nothing = throw ApiException(HttpStatusCode.Conflict, message)
fun tooMany(message: String): Nothing = throw ApiException(HttpStatusCode.TooManyRequests, message)

fun newId(): String = UUID.randomUUID().toString()
fun epochMs(): Long = System.currentTimeMillis()
fun today(): LocalDate = LocalDate.now(ShiftTime.zone)

fun inr(paise: Long): String {
    val sign = if (paise < 0) "-" else ""
    val abs = kotlin.math.abs(paise)
    return "$sign₹${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
}

object Validate {
    fun phone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        val ten = when {
            digits.length == 10 -> digits
            digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
            digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
            else -> bad("Enter a valid 10-digit Indian mobile number.")
        }
        if (ten.first() !in '6'..'9') bad("Enter a valid Indian mobile number.")
        return "91$ten"
    }

    fun email(raw: String): String? {
        val value = raw.trim().lowercase()
        if (value.isEmpty()) return null
        if (!value.matches(Regex("^[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}$"))) bad("Enter a valid email address.")
        return value
    }

    fun password(value: String) {
        if (value.length < 8 || value.none { it.isLetter() } || value.none { it.isDigit() }) {
            bad("Password must be at least 8 characters and include a letter and a digit.")
        }
    }

    fun text(value: String, field: String, min: Int = 1, max: Int = 500): String {
        val trimmed = value.trim()
        if (trimmed.length < min || trimmed.length > max) bad("$field looks incomplete.")
        return trimmed
    }

    fun date(value: String): String {
        try {
            LocalDate.parse(value.trim())
        } catch (_: Exception) {
            bad("Use a date in YYYY-MM-DD format.")
        }
        return value.trim()
    }

    fun time(value: String): String {
        val trimmed = value.trim()
        if (!trimmed.matches(Regex("^([01]\\d|2[0-3]):[0-5]\\d$"))) bad("Use a time in HH:mm format.")
        return trimmed
    }

    fun pincode(value: String): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return ""
        if (!trimmed.matches(Regex("^\\d{6}$"))) bad("PIN code must be 6 digits.")
        return trimmed
    }

    fun radius(value: Int): Int {
        if (value !in 50..2000) bad("Location radius must be between 50 and 2000 metres.")
        return value
    }
}

object Passwords {
    private val hasher = BCrypt.withDefaults()
    private val verifier = BCrypt.verifyer()
    fun hash(password: String): String = hasher.hashToString(12, password.toCharArray())
    fun verify(password: String, hash: String?): Boolean {
        if (hash.isNullOrBlank()) return false
        return verifier.verify(password.toCharArray(), hash).verified
    }
}

object Tokens {
    private val algorithm = Algorithm.HMAC256(AppConfig.jwtSecret)
    val verifier = JWT.require(algorithm).withIssuer("jojocare").build()

    fun access(userId: String, role: String): String = JWT.create()
        .withIssuer("jojocare")
        .withSubject(userId)
        .withClaim("uid", userId)
        .withClaim("role", role)
        .withExpiresAt(java.util.Date(epochMs() + 2 * 60 * 60 * 1000))
        .sign(algorithm)

    fun random(): String = UUID.randomUUID().toString() + UUID.randomUUID().toString()

    fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun otpHash(code: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(AppConfig.otpPepper.toByteArray(), "HmacSHA256"))
        return mac.doFinal(code.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun same(a: String, b: String): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    fun otpCode(): String = (100_000 + SecureRandom().nextInt(900_000)).toString()
}

data class Actor(val userId: String, val role: String)
