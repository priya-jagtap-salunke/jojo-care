package `in`.jojocare.app.data

class Repository(private val api: ApiClient) {
    suspend fun health() = api.get<Health>("/api/v1/health")
    suspend fun services(admin: Boolean = false) = api.get<ServiceList>(if (admin) "/api/v1/admin/services" else "/api/v1/services").items
    suspend fun service(id: String) = api.get<ServiceDto>("/api/v1/services/$id")
    suspend fun caregivers() = api.get<CaregiverList>("/api/v1/caregivers").items

    suspend fun adminLogin(email: String, password: String) = api.post<PasswordLoginBody, AuthResponse>("/api/v1/auth/admin/login", PasswordLoginBody(email, password))
    suspend fun clientLogin(email: String, password: String) = api.post<PasswordLoginBody, AuthResponse>("/api/v1/auth/client/login", PasswordLoginBody(email, password))
    suspend fun register(body: RegisterBody) = api.post<RegisterBody, AuthResponse>("/api/v1/auth/client/register", body)
    suspend fun requestReset(phone: String) = api.post<PhoneBody, OtpResponse>("/api/v1/auth/client/otp/request", PhoneBody(phone))
    suspend fun verifyReset(phone: String, code: String) = api.post<OtpVerifyBody, ResetTokenResponse>("/api/v1/auth/client/otp/verify", OtpVerifyBody(phone, code))
    suspend fun resetPassword(token: String, password: String) = api.post<ResetBody, Ack>("/api/v1/auth/client/password/reset", ResetBody(token, password))
    suspend fun requestEmployeeOtp(phone: String) = api.post<PhoneBody, OtpResponse>("/api/v1/auth/employee/otp/request", PhoneBody(phone))
    suspend fun verifyEmployeeOtp(phone: String, code: String) = api.post<OtpVerifyBody, AuthResponse>("/api/v1/auth/employee/otp/verify", OtpVerifyBody(phone, code))
    suspend fun logout() = api.post<Map<String, String>, Ack>("/api/v1/auth/logout", emptyMap())
    suspend fun changePassword(current: String, next: String) = api.post<ChangePasswordBody, Ack>("/api/v1/auth/password/change", ChangePasswordBody(current, next))

    suspend fun notifications() = api.get<NotificationList>("/api/v1/notifications").items
    suspend fun markRead(id: String) = api.post<Map<String, String>, Ack>("/api/v1/notifications/$id/read", emptyMap())

    suspend fun adminDashboard() = api.get<AdminDashboard>("/api/v1/admin/dashboard")
    suspend fun clients(q: String, status: String) = api.get<ClientList>("/api/v1/admin/clients?q=${enc(q)}&status=${enc(status)}").items
    suspend fun client(id: String) = api.get<ClientDto>("/api/v1/admin/clients/$id")
    suspend fun saveClient(id: String?, body: ClientWrite) = if (id == null) api.post<ClientWrite, CreatedClient>("/api/v1/admin/clients", body) else api.put<ClientWrite, ClientDto>("/api/v1/admin/clients/$id", body).let { CreatedClient(it, null) }
    suspend fun archiveClient(id: String) = api.post<Map<String, String>, Ack>("/api/v1/admin/clients/$id/archive", emptyMap())
    suspend fun babies(clientId: String) = api.get<BabyList>("/api/v1/admin/clients/$clientId/babies").items
    suspend fun saveBaby(clientId: String, body: BabyWrite) = api.post<BabyWrite, BabyDto>("/api/v1/admin/clients/$clientId/babies", body)

    suspend fun employees(q: String, status: String) = api.get<EmployeeList>("/api/v1/admin/employees?q=${enc(q)}&status=${enc(status)}").items
    suspend fun employee(id: String) = api.get<EmployeeDto>("/api/v1/admin/employees/$id")
    suspend fun saveEmployee(id: String?, body: EmployeeWrite) = if (id == null) api.post<EmployeeWrite, EmployeeDto>("/api/v1/admin/employees", body) else api.put<EmployeeWrite, EmployeeDto>("/api/v1/admin/employees/$id", body)
    suspend fun archiveEmployee(id: String) = api.post<Map<String, String>, Ack>("/api/v1/admin/employees/$id/archive", emptyMap())
    suspend fun verifyEmployee(id: String, body: VerifyBody) = api.post<VerifyBody, EmployeeDto>("/api/v1/admin/employees/$id/verify", body)
    suspend fun employeePhoto(id: String, bytes: ByteArray) = api.upload<EmployeeDto>("/api/v1/admin/employees/$id/photo", emptyMap(), bytes, "photo.jpg")

    suspend fun saveService(id: String?, body: ServiceWrite) = if (id == null) api.post<ServiceWrite, ServiceDto>("/api/v1/admin/services", body) else api.put<ServiceWrite, ServiceDto>("/api/v1/admin/services/$id", body)
    suspend fun savePlan(id: String?, body: PlanWrite) = if (id == null) api.post<PlanWrite, PlanDto>("/api/v1/admin/plans", body) else api.put<PlanWrite, PlanDto>("/api/v1/admin/plans/$id", body)

    suspend fun adminBookings(status: String) = api.get<BookingList>("/api/v1/admin/bookings?status=${enc(status)}").items
    suspend fun adminBooking(id: String) = api.get<BookingDto>("/api/v1/admin/bookings/$id")
    suspend fun shareCandidates(id: String, ids: List<String>) = api.post<CandidateBody, BookingDto>("/api/v1/admin/bookings/$id/candidates", CandidateBody(ids))
    suspend fun assign(id: String, employeeId: String, note: String) = api.post<AssignBody, BookingDto>("/api/v1/admin/bookings/$id/assign", AssignBody(employeeId, note))
    suspend fun replace(id: String, employeeId: String, note: String) = api.post<AssignBody, BookingDto>("/api/v1/admin/bookings/$id/replace", AssignBody(employeeId, note))
    suspend fun bookingStatus(id: String, status: String, note: String) = api.post<StatusBody, BookingDto>("/api/v1/admin/bookings/$id/status", StatusBody(status, note))

    suspend fun attendance(date: String, status: String) = api.get<AttendanceList>("/api/v1/admin/attendance?date=${enc(date)}&status=${enc(status)}").items
    suspend fun missing(date: String) = api.get<MissingList>("/api/v1/admin/attendance/missing?date=${enc(date)}").items
    suspend fun attendanceItem(id: String) = api.get<AttendanceDto>("/api/v1/admin/attendance/$id")
    suspend fun reviewAttendance(id: String, decision: String, note: String) = api.post<ReviewBody, AttendanceDto>("/api/v1/admin/attendance/$id/review", ReviewBody(decision, note))
    suspend fun correctAttendance(id: String, body: CorrectBody) = api.post<CorrectBody, AttendanceDto>("/api/v1/admin/attendance/$id/correct", body)

    suspend fun policies() = api.get<PolicyList>("/api/v1/admin/policies").items
    suspend fun savePolicy(id: String?, body: PolicyWrite) = if (id == null) api.post<PolicyWrite, PolicyDto>("/api/v1/admin/policies", body) else api.put<PolicyWrite, PolicyDto>("/api/v1/admin/policies/$id", body)
    suspend fun adjustments(year: Int, month: Int) = api.get<AdjustmentList>("/api/v1/admin/adjustments?year=$year&month=$month").items
    suspend fun addAdjustment(body: AdjustmentWrite) = api.post<AdjustmentWrite, AdjustmentDto>("/api/v1/admin/adjustments", body)
    suspend fun payroll() = api.get<PayrollList>("/api/v1/admin/payroll").items
    suspend fun calculatePayroll(year: Int, month: Int) = api.post<CalculateBody, PayrollRunDto>("/api/v1/admin/payroll/calculate", CalculateBody(year, month))
    suspend fun slips(runId: String) = api.get<SlipList>("/api/v1/admin/payroll/$runId").items
    suspend fun approvePayroll(runId: String) = api.post<Map<String, String>, PayrollRunDto>("/api/v1/admin/payroll/$runId/approve", emptyMap())
    suspend fun payrollCsv(runId: String) = api.bytes("/api/v1/admin/payroll/$runId/export.csv")
    suspend fun slipPdf(id: String, admin: Boolean) = api.bytes(if (admin) "/api/v1/admin/slips/$id/pdf" else "/api/v1/employee/slips/$id/pdf")

    suspend fun leaves() = api.get<LeaveList>("/api/v1/admin/leaves").items
    suspend fun reviewLeave(id: String, decision: String, note: String) = api.post<LeaveReviewBody, LeaveDto>("/api/v1/admin/leaves/$id/review", LeaveReviewBody(decision, note))
    suspend fun invoices(clientId: String? = null) = api.get<InvoiceList>(if (clientId == null) "/api/v1/admin/invoices" else "/api/v1/admin/invoices?clientId=$clientId").items
    suspend fun payments() = api.get<PaymentList>("/api/v1/admin/payments").items
    suspend fun recordPayment(body: PaymentWrite) = api.post<PaymentWrite, PaymentDto>("/api/v1/admin/payments", body)
    suspend fun adminTickets() = api.get<TicketList>("/api/v1/admin/tickets").items
    suspend fun adminTicket(id: String) = api.get<TicketDetail>("/api/v1/admin/tickets/$id")
    suspend fun adminReply(id: String, message: String) = api.post<ReplyBody, TicketDetail>("/api/v1/admin/tickets/$id/reply", ReplyBody(message))
    suspend fun closeTicket(id: String) = api.post<Map<String, String>, TicketDetail>("/api/v1/admin/tickets/$id/close", emptyMap())
    suspend fun report(from: String, to: String) = api.get<OverviewReport>("/api/v1/admin/reports/overview?from=$from&to=$to")
    suspend fun audit() = api.get<AuditList>("/api/v1/admin/audit").items
    suspend fun monitoring() = api.get<MonitoringList>("/api/v1/admin/monitoring")
    suspend fun broadcast(role: String, title: String, body: String) = api.post<BroadcastBody, Ack>("/api/v1/admin/notifications/broadcast", BroadcastBody(role, title, body))
    suspend fun uploadDocument(subjectType: String, subjectId: String, title: String, bytes: ByteArray, name: String) =
        api.upload<DocumentDto>("/api/v1/admin/documents", mapOf("subjectType" to subjectType, "subjectId" to subjectId, "title" to title), bytes, name, if (name.endsWith(".pdf")) "application/pdf" else "image/jpeg")

    suspend fun clientDashboard() = api.get<ClientDashboard>("/api/v1/client/dashboard")
    suspend fun updateProfile(body: ClientSelfUpdate) = api.put<ClientSelfUpdate, ClientDto>("/api/v1/client/profile", body)
    suspend fun myBabies() = api.get<BabyList>("/api/v1/client/babies").items
    suspend fun addBaby(body: BabyWrite) = api.post<BabyWrite, BabyDto>("/api/v1/client/babies", body)
    suspend fun createBooking(body: BookingWrite) = api.post<BookingWrite, BookingDto>("/api/v1/client/bookings", body)
    suspend fun myBookings() = api.get<BookingList>("/api/v1/client/bookings").items
    suspend fun myBooking(id: String) = api.get<BookingDto>("/api/v1/client/bookings/$id")
    suspend fun cancelBooking(id: String, reason: String) = api.post<CancelBody, BookingDto>("/api/v1/client/bookings/$id/cancel", CancelBody(reason))
    suspend fun replacement(id: String, reason: String) = api.post<CancelBody, BookingDto>("/api/v1/client/bookings/$id/replacement", CancelBody(reason))
    suspend fun prefer(id: String, employeeId: String) = api.post<PreferBody, BookingDto>("/api/v1/client/bookings/$id/prefer", PreferBody(employeeId))
    suspend fun myAttendance() = api.get<AttendanceList>("/api/v1/client/attendance").items
    suspend fun myInvoices() = api.get<InvoiceList>("/api/v1/client/invoices").items
    suspend fun myPayments() = api.get<PaymentList>("/api/v1/client/payments").items
    suspend fun myTickets() = api.get<TicketList>("/api/v1/client/tickets").items
    suspend fun openTicket(subject: String, message: String) = api.post<TicketWrite, TicketDetail>("/api/v1/client/tickets", TicketWrite(subject, message))
    suspend fun myTicket(id: String) = api.get<TicketDetail>("/api/v1/client/tickets/$id")
    suspend fun replyTicket(id: String, message: String) = api.post<ReplyBody, TicketDetail>("/api/v1/client/tickets/$id/reply", ReplyBody(message))

    suspend fun employeeDashboard() = api.get<EmployeeDashboard>("/api/v1/employee/dashboard")
    suspend fun updateEmployeeSelf(body: EmployeeSelfUpdate) = api.put<EmployeeSelfUpdate, EmployeeDto>("/api/v1/employee/profile", body)
    suspend fun schedule(from: String, to: String) = api.get<ScheduleList>("/api/v1/employee/schedule?from=$from&to=$to").items
    suspend fun challenge(purpose: String) = api.post<Map<String, String>, ChallengeResponse>("/api/v1/employee/attendance/challenge?purpose=$purpose", emptyMap())
    suspend fun check(path: String, fields: Map<String, String>, photo: ByteArray) = api.upload<AttendanceDto>(path, fields, photo, "attendance.jpg")
    suspend fun myShifts() = api.get<AttendanceList>("/api/v1/employee/attendance").items
    suspend fun myLeaves() = api.get<LeaveList>("/api/v1/employee/leaves").items
    suspend fun requestLeave(body: LeaveWrite) = api.post<LeaveWrite, LeaveDto>("/api/v1/employee/leaves", body)
    suspend fun salary() = api.get<SalarySummary>("/api/v1/employee/salary")
    suspend fun monitoringPolicy() = api.get<MonitoringPolicy>("/api/v1/employee/monitoring/policy")
    suspend fun consent(accepted: Boolean, version: String) = api.post<ConsentBody, Ack>("/api/v1/employee/monitoring/consent", ConsentBody(accepted, version))
    suspend fun workSession(body: SessionBody) = api.post<SessionBody, Ack>("/api/v1/employee/monitoring/session", body)
    suspend fun employeeTickets() = api.get<TicketList>("/api/v1/employee/tickets").items
    suspend fun employeeTicket(subject: String, message: String) = api.post<TicketWrite, TicketDetail>("/api/v1/employee/tickets", TicketWrite(subject, message))
    suspend fun employeeTicketDetail(id: String) = api.get<TicketDetail>("/api/v1/employee/tickets/$id")
    suspend fun employeeReply(id: String, message: String) = api.post<ReplyBody, TicketDetail>("/api/v1/employee/tickets/$id/reply", ReplyBody(message))

    private fun enc(value: String) = java.net.URLEncoder.encode(value, "UTF-8")
}
