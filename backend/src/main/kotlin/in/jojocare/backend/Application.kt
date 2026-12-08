package `in`.jojocare.backend

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.principal
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.callloging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.utils.io.core.readBytes
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.select
import org.slf4j.event.Level

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    println("JOJO CARE API on http://0.0.0.0:$port")
    embeddedServer(Netty, port = port, host = "0.0.0.0", module = Application::module).start(wait = true)
}

fun Application.module() {
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false })
    }
    install(CORS) {
        anyHost()
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowMethod(HttpMethod.Options)
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)
        allowNonSimpleContentTypes = true
    }
    install(CallLogging) { level = Level.INFO }
    install(StatusPages) {
        exception<ApiException> { call, cause ->
            call.respond(cause.status, ErrorBody(cause.message ?: "Request failed"))
        }
        exception<Throwable> { call, cause ->
            call.application.environment.log.error("Request failed", cause)
            call.respond(HttpStatusCode.InternalServerError, ErrorBody("Something went wrong. Try again."))
        }
    }
    install(Authentication) {
        jwt("auth") {
            verifier(Tokens.verifier)
            validate { JWTPrincipal(it.payload) }
        }
    }
    initDb()
    routes()
}

fun ApplicationCall.actor(vararg roles: String): Actor {
    val jwt = principal<JWTPrincipal>() ?: unauthorized()
    val uid = jwt.payload.getClaim("uid").asString() ?: unauthorized()
    val role = jwt.payload.getClaim("role").asString() ?: unauthorized()
    if (roles.isNotEmpty() && role !in roles) forbidden()
    val status = dbTx { Users.select { Users.id eq uid }.singleOrNull()?.get(Users.status) } ?: unauthorized("This account is no longer available.")
    if (status != "ACTIVE") forbidden("This account is inactive. Ask an administrator for help.")
    return Actor(uid, role)
}

suspend fun ApplicationCall.upload(): Pair<Map<String, String>, ByteArray> {
    val fields = mutableMapOf<String, String>()
    var bytes: ByteArray? = null
    receiveMultipart().forEachPart { part ->
        when (part) {
            is PartData.FormItem -> fields[part.name ?: ""] = part.value
            is PartData.FileItem -> if (bytes == null) bytes = part.provider().readBytes()
            else -> Unit
        }
        part.dispose()
    }
    return fields to (bytes ?: bad("Attach a file."))
}

fun Application.routes() {
    routing {
        get("/api/v1/health") { call.respond(Health("ok", time = epochMs())) }
        get("/api/v1/services") { call.respond(ServiceList(listServices(true))) }
        get("/api/v1/services/{id}") { call.respond(getService(call.parameters["id"] ?: notFound(), true)) }
        get("/api/v1/caregivers") { call.respond(CaregiverList(listCaregivers())) }
        get("/api/v1/caregivers/{id}") {
            val card = listCaregivers().firstOrNull { it.id == call.parameters["id"] } ?: notFound("Caregiver not found.")
            call.respond(card)
        }
        post("/api/v1/auth/admin/login") {
            val body = call.receive<PasswordLoginBody>()
            call.respond(loginWithPassword(body.email, body.password, "ADMIN"))
        }
        post("/api/v1/auth/client/login") {
            val body = call.receive<PasswordLoginBody>()
            call.respond(loginWithPassword(body.email, body.password, "CLIENT"))
        }
        post("/api/v1/auth/client/register") { call.respond(registerClient(call.receive())) }
        post("/api/v1/auth/client/otp/request") { call.respond(requestPasswordOtp(call.receive<PhoneBody>().phone)) }
        post("/api/v1/auth/client/otp/verify") {
            val body = call.receive<OtpVerifyBody>()
            call.respond(verifyPasswordOtp(body.phone, body.code))
        }
        post("/api/v1/auth/client/password/reset") { call.respond(resetPassword(call.receive())) }
        post("/api/v1/auth/employee/otp/request") { call.respond(requestOtp(call.receive<PhoneBody>().phone, "EMPLOYEE_LOGIN", "EMPLOYEE")) }
        post("/api/v1/auth/employee/otp/verify") {
            val body = call.receive<OtpVerifyBody>()
            call.respond(verifyEmployeeOtp(body.phone, body.code))
        }
        post("/api/v1/auth/refresh") { call.respond(refreshSession(call.receive<RefreshBody>().refreshToken)) }

        authenticate("auth") {
            get("/api/v1/auth/me") {
                val actor = call.actor()
                call.respond(me(actor.userId))
            }
            post("/api/v1/auth/logout") {
                val actor = call.actor()
                call.respond(logout(actor.userId))
            }
            post("/api/v1/auth/password/change") {
                val actor = call.actor()
                call.respond(changePassword(actor.userId, call.receive()))
            }
            get("/api/v1/notifications") { call.respond(NotificationList(listNotifications(call.actor().userId))) }
            post("/api/v1/notifications/{id}/read") {
                val actor = call.actor()
                call.respond(markNotification(actor.userId, call.parameters["id"] ?: notFound()))
            }
            get("/api/v1/media/{id}") {
                val (path, type) = mediaFor(call.actor(), call.parameters["id"] ?: notFound())
                call.respondBytes(java.nio.file.Files.readAllBytes(path), ContentType.parse(type))
            }
            adminRoutes()
            clientRoutes()
            employeeRoutes()
        }
    }
}

private fun io.ktor.server.routing.Route.adminRoutes() {
    get("/api/v1/admin/dashboard") { call.respond(adminDashboard(call.actor("ADMIN").userId)) }
    get("/api/v1/admin/clients") { call.actor("ADMIN"); call.respond(ClientList(listClients(call.q("q"), call.q("status")))) }
    post("/api/v1/admin/clients") { call.respond(createClient(call.actor("ADMIN").userId, call.receive())) }
    get("/api/v1/admin/clients/{id}") { call.actor("ADMIN"); call.respond(dbTx { toClientDto(call.parameters["id"] ?: notFound()) }) }
    put("/api/v1/admin/clients/{id}") { call.respond(updateClient(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound(), call.receive())) }
    post("/api/v1/admin/clients/{id}/archive") { call.respond(archiveClient(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound())) }
    get("/api/v1/admin/clients/{id}/babies") { call.actor("ADMIN"); call.respond(BabyList(listBabies(call.parameters["id"] ?: notFound()))) }
    post("/api/v1/admin/clients/{id}/babies") { call.respond(saveBaby(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound(), null, call.receive())) }
    get("/api/v1/admin/employees") { call.actor("ADMIN"); call.respond(EmployeeList(listEmployees(call.q("q"), call.q("status")))) }
    post("/api/v1/admin/employees") { call.respond(createEmployee(call.actor("ADMIN").userId, call.receive())) }
    get("/api/v1/admin/employees/{id}") { call.actor("ADMIN"); call.respond(dbTx { toEmployeeDto(call.parameters["id"] ?: notFound(), true) }) }
    put("/api/v1/admin/employees/{id}") { call.respond(updateEmployee(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound(), call.receive())) }
    post("/api/v1/admin/employees/{id}/archive") { call.respond(archiveEmployee(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound())) }
    post("/api/v1/admin/employees/{id}/verify") { call.respond(verifyEmployee(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound(), call.receive())) }
    post("/api/v1/admin/employees/{id}/photo") {
        val actor = call.actor("ADMIN")
        val (_, bytes) = call.upload()
        call.respond(saveEmployeePhoto(actor.userId, call.parameters["id"] ?: notFound(), bytes))
    }
    get("/api/v1/admin/services") { call.actor("ADMIN"); call.respond(ServiceList(listServices(false))) }
    post("/api/v1/admin/services") { call.respond(saveService(call.actor("ADMIN").userId, null, call.receive())) }
    put("/api/v1/admin/services/{id}") { call.respond(saveService(call.actor("ADMIN").userId, call.parameters["id"], call.receive())) }
    post("/api/v1/admin/plans") { call.respond(savePlan(call.actor("ADMIN").userId, null, call.receive())) }
    put("/api/v1/admin/plans/{id}") { call.respond(savePlan(call.actor("ADMIN").userId, call.parameters["id"], call.receive())) }
    get("/api/v1/admin/bookings") { call.actor("ADMIN"); call.respond(BookingList(listBookings(call.q("clientId").ifBlank { null }, call.q("status").ifBlank { null }, "ADMIN"))) }
    get("/api/v1/admin/bookings/{id}") { call.respond(getBooking(call.parameters["id"] ?: notFound(), call.actor("ADMIN"))) }
    post("/api/v1/admin/bookings/{id}/candidates") { call.respond(shareCandidates(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound(), call.receive())) }
    post("/api/v1/admin/bookings/{id}/assign") {
        val body = call.receive<AssignBody>()
        call.respond(assignEmployee(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound(), body.employeeId, body.note))
    }
    post("/api/v1/admin/bookings/{id}/replace") {
        val body = call.receive<AssignBody>()
        call.respond(replaceEmployee(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound(), body.employeeId, body.note))
    }
    post("/api/v1/admin/bookings/{id}/status") {
        val body = call.receive<StatusBody>()
        call.respond(setBookingStatus(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound(), body.status, body.note))
    }
    get("/api/v1/admin/attendance") {
        call.actor("ADMIN")
        call.respond(AttendanceList(listAttendance(call.q("date").ifBlank { null }, call.q("status").ifBlank { null }, call.q("employeeId").ifBlank { null }, call.q("clientId").ifBlank { null })))
    }
    get("/api/v1/admin/attendance/missing") { call.actor("ADMIN"); call.respond(MissingList(missingAttendance(call.q("date")))) }
    get("/api/v1/admin/attendance/{id}") {
        call.actor("ADMIN")
        val id = call.parameters["id"] ?: notFound()
        call.respond(dbTx { toAttendance(Attendance.select { Attendance.id eq id }.singleOrNull() ?: notFound()) })
    }
    post("/api/v1/admin/attendance/{id}/review") { call.respond(reviewAttendance(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound(), call.receive())) }
    post("/api/v1/admin/attendance/{id}/correct") { call.respond(correctAttendance(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound(), call.receive())) }
    get("/api/v1/admin/policies") { call.actor("ADMIN"); call.respond(PolicyList(listPolicies())) }
    post("/api/v1/admin/policies") { call.respond(savePolicy(call.actor("ADMIN").userId, null, call.receive())) }
    put("/api/v1/admin/policies/{id}") { call.respond(savePolicy(call.actor("ADMIN").userId, call.parameters["id"], call.receive())) }
    get("/api/v1/admin/adjustments") { call.actor("ADMIN"); call.respond(AdjustmentList(listAdjustments(call.q("year").toIntOrNull() ?: today().year, call.q("month").toIntOrNull() ?: today().monthValue))) }
    post("/api/v1/admin/adjustments") { call.respond(addAdjustment(call.actor("ADMIN").userId, call.receive())) }
    get("/api/v1/admin/payroll") { call.actor("ADMIN"); call.respond(PayrollList(listPayroll())) }
    post("/api/v1/admin/payroll/calculate") {
        val body = call.receive<CalculateBody>()
        call.respond(calculatePayroll(call.actor("ADMIN").userId, body.year, body.month))
    }
    get("/api/v1/admin/payroll/{id}") { call.actor("ADMIN"); call.respond(SlipList(slipsForRun(call.parameters["id"] ?: notFound()))) }
    post("/api/v1/admin/payroll/{id}/approve") { call.respond(approvePayroll(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound())) }
    get("/api/v1/admin/payroll/{id}/export.csv") {
        call.actor("ADMIN")
        val id = call.parameters["id"] ?: notFound()
        call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"jojo-payroll-$id.csv\"")
        call.respondText(payrollCsv(id), ContentType.Text.CSV)
    }
    get("/api/v1/admin/slips/{id}/pdf") {
        val bytes = salarySlipPdf(slipForPdf(call.parameters["id"] ?: notFound(), call.actor("ADMIN")))
        call.respondBytes(bytes, ContentType.Application.Pdf)
    }
    get("/api/v1/admin/leaves") { call.actor("ADMIN"); call.respond(LeaveList(listLeaves(null))) }
    post("/api/v1/admin/leaves/{id}/review") { call.respond(reviewLeave(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound(), call.receive())) }
    get("/api/v1/admin/invoices") { call.actor("ADMIN"); call.respond(InvoiceList(listInvoices(call.q("clientId").ifBlank { null }))) }
    get("/api/v1/admin/payments") { call.actor("ADMIN"); call.respond(PaymentList(listPayments(call.q("clientId").ifBlank { null }))) }
    post("/api/v1/admin/payments") { call.respond(recordPayment(call.actor("ADMIN").userId, call.receive())) }
    get("/api/v1/admin/tickets") { call.respond(TicketList(listTickets(call.actor("ADMIN")))) }
    get("/api/v1/admin/tickets/{id}") { call.respond(getTicket(call.actor("ADMIN"), call.parameters["id"] ?: notFound())) }
    post("/api/v1/admin/tickets/{id}/reply") { call.respond(replyTicket(call.actor("ADMIN"), call.parameters["id"] ?: notFound(), call.receive<ReplyBody>().message)) }
    post("/api/v1/admin/tickets/{id}/close") { call.respond(closeTicket(call.actor("ADMIN").userId, call.parameters["id"] ?: notFound())) }
    get("/api/v1/admin/reports/overview") { call.actor("ADMIN"); call.respond(overview(call.q("from"), call.q("to"))) }
    get("/api/v1/admin/audit") { call.actor("ADMIN"); call.respond(AuditList(listAudit())) }
    get("/api/v1/admin/monitoring") { call.actor("ADMIN"); call.respond(monitoringRows()) }
    post("/api/v1/admin/monitoring/enterprise") {
        val actor = call.actor("ADMIN")
        val body = call.receive<EnterpriseUsageBody>()
        call.respond(saveWorkSession(body.employeeId, SessionBody(body.startedAt, body.endedAt, body.jojoForegroundSeconds, body.deviceActiveSeconds, body.shiftDate), "enterprise", body.note.ifBlank { "Submitted by ${actor.userId} for a managed device" }))
    }
    post("/api/v1/admin/notifications/broadcast") { call.respond(broadcast(call.actor("ADMIN").userId, call.receive())) }
    get("/api/v1/admin/documents") { call.respond(DocumentList(listDocuments(call.actor("ADMIN"), call.q("subjectType"), call.q("subjectId")))) }
    post("/api/v1/admin/documents") {
        val actor = call.actor("ADMIN")
        val (fields, bytes) = call.upload()
        call.respond(addDocument(actor, fields["subjectType"] ?: bad("Choose who this document belongs to."), fields["subjectId"] ?: bad("Choose the person."), fields["title"] ?: "Document", bytes))
    }
}

private fun io.ktor.server.routing.Route.clientRoutes() {
    get("/api/v1/client/dashboard") { call.respond(clientDashboard(call.actor("CLIENT").userId)) }
    get("/api/v1/client/profile") { call.respond(dbTx { toClientDto(call.actor("CLIENT").userId) }) }
    put("/api/v1/client/profile") { call.respond(updateOwnClient(call.actor("CLIENT").userId, call.receive())) }
    get("/api/v1/client/babies") { call.respond(BabyList(listBabies(call.actor("CLIENT").userId))) }
    post("/api/v1/client/babies") { call.respond(saveBaby(call.actor("CLIENT").userId, call.actor("CLIENT").userId, null, call.receive())) }
    post("/api/v1/client/bookings") { call.respond(createBooking(call.actor("CLIENT").userId, call.receive())) }
    get("/api/v1/client/bookings") { call.respond(BookingList(listBookings(call.actor("CLIENT").userId, call.request.queryParameters["status"], "CLIENT"))) }
    get("/api/v1/client/bookings/{id}") { call.respond(getBooking(call.parameters["id"] ?: notFound(), call.actor("CLIENT"))) }
    post("/api/v1/client/bookings/{id}/cancel") { call.respond(cancelOwnBooking(call.actor("CLIENT").userId, call.parameters["id"] ?: notFound(), call.receive<CancelBody>().reason)) }
    post("/api/v1/client/bookings/{id}/replacement") { call.respond(requestReplacement(call.actor("CLIENT").userId, call.parameters["id"] ?: notFound(), call.receive<CancelBody>().reason)) }
    post("/api/v1/client/bookings/{id}/prefer") { call.respond(preferCaregiver(call.actor("CLIENT").userId, call.parameters["id"] ?: notFound(), call.receive<PreferBody>().employeeId)) }
    get("/api/v1/client/attendance") { call.respond(AttendanceList(listAttendance(null, null, null, call.actor("CLIENT").userId))) }
    get("/api/v1/client/invoices") { call.respond(InvoiceList(listInvoices(call.actor("CLIENT").userId))) }
    get("/api/v1/client/payments") { call.respond(PaymentList(listPayments(call.actor("CLIENT").userId))) }
    get("/api/v1/client/tickets") { call.respond(TicketList(listTickets(call.actor("CLIENT")))) }
    post("/api/v1/client/tickets") { call.respond(createTicket(call.actor("CLIENT"), call.receive())) }
    get("/api/v1/client/tickets/{id}") { call.respond(getTicket(call.actor("CLIENT"), call.parameters["id"] ?: notFound())) }
    post("/api/v1/client/tickets/{id}/reply") { call.respond(replyTicket(call.actor("CLIENT"), call.parameters["id"] ?: notFound(), call.receive<ReplyBody>().message)) }
    get("/api/v1/client/documents") { call.respond(DocumentList(listDocuments(call.actor("CLIENT"), "CLIENT", call.actor("CLIENT").userId))) }
    post("/api/v1/client/documents") {
        val actor = call.actor("CLIENT")
        val (fields, bytes) = call.upload()
        call.respond(addDocument(actor, "CLIENT", actor.userId, fields["title"] ?: "Document", bytes))
    }
}

private fun io.ktor.server.routing.Route.employeeRoutes() {
    get("/api/v1/employee/dashboard") { call.respond(employeeDashboard(call.actor("EMPLOYEE").userId)) }
    get("/api/v1/employee/profile") { call.respond(dbTx { toEmployeeDto(call.actor("EMPLOYEE").userId, true) }) }
    put("/api/v1/employee/profile") { call.respond(updateOwnEmployee(call.actor("EMPLOYEE").userId, call.receive())) }
    get("/api/v1/employee/schedule") { call.respond(ScheduleList(employeeSchedule(call.actor("EMPLOYEE").userId, call.q("from"), call.q("to")))) }
    post("/api/v1/employee/attendance/challenge") { call.respond(createChallenge(call.actor("EMPLOYEE").userId, call.q("purpose").ifBlank { "CHECK_IN" })) }
    post("/api/v1/employee/attendance/check-in") {
        val actor = call.actor("EMPLOYEE")
        val (fields, bytes) = call.upload()
        call.respond(checkIn(actor.userId, fields, bytes))
    }
    post("/api/v1/employee/attendance/check-out") {
        val actor = call.actor("EMPLOYEE")
        val (fields, bytes) = call.upload()
        call.respond(checkOut(actor.userId, fields, bytes))
    }
    get("/api/v1/employee/attendance") { call.respond(AttendanceList(listAttendance(null, null, call.actor("EMPLOYEE").userId, null))) }
    get("/api/v1/employee/leaves") { call.respond(LeaveList(listLeaves(call.actor("EMPLOYEE").userId))) }
    post("/api/v1/employee/leaves") { call.respond(requestLeave(call.actor("EMPLOYEE").userId, call.receive())) }
    get("/api/v1/employee/salary") { call.respond(salarySummary(call.actor("EMPLOYEE").userId)) }
    get("/api/v1/employee/slips/{id}/pdf") {
        val bytes = salarySlipPdf(slipForPdf(call.parameters["id"] ?: notFound(), call.actor("EMPLOYEE")))
        call.respondBytes(bytes, ContentType.Application.Pdf)
    }
    get("/api/v1/employee/monitoring/policy") { call.actor("EMPLOYEE"); call.respond(monitoringPolicy()) }
    post("/api/v1/employee/monitoring/consent") { call.respond(saveConsent(call.actor("EMPLOYEE").userId, call.receive())) }
    post("/api/v1/employee/monitoring/session") { call.respond(saveWorkSession(call.actor("EMPLOYEE").userId, call.receive(), "app", "Submitted by the employee from JOJO CARE")) }
    get("/api/v1/employee/tickets") { call.respond(TicketList(listTickets(call.actor("EMPLOYEE")))) }
    post("/api/v1/employee/tickets") { call.respond(createTicket(call.actor("EMPLOYEE"), call.receive())) }
    get("/api/v1/employee/tickets/{id}") { call.respond(getTicket(call.actor("EMPLOYEE"), call.parameters["id"] ?: notFound())) }
    post("/api/v1/employee/tickets/{id}/reply") { call.respond(replyTicket(call.actor("EMPLOYEE"), call.parameters["id"] ?: notFound(), call.receive<ReplyBody>().message)) }
    get("/api/v1/employee/documents") { call.respond(DocumentList(listDocuments(call.actor("EMPLOYEE"), "EMPLOYEE", call.actor("EMPLOYEE").userId))) }
}

private fun ApplicationCall.q(name: String): String = request.queryParameters[name].orEmpty()
