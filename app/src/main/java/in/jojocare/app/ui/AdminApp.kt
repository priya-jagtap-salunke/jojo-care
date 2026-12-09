package `in`.jojocare.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.jojocare.app.data.AdjustmentWrite
import `in`.jojocare.app.data.ClientWrite
import `in`.jojocare.app.data.CorrectBody
import `in`.jojocare.app.data.EmployeeWrite
import `in`.jojocare.app.data.PaymentWrite
import `in`.jojocare.app.data.PlanWrite
import `in`.jojocare.app.data.ServiceWrite
import `in`.jojocare.app.data.VerifyBody
import `in`.jojocare.app.util.clock
import `in`.jojocare.app.util.money
import `in`.jojocare.app.util.minutes
import `in`.jojocare.app.util.rupeesToPaise
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminApp() {
    val app = LocalApp.current
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf("home") }
    var selected by remember { mutableStateOf<String?>(null) }
    BackHandler(selected != null || screen != "home") {
        if (selected != null) selected = null else screen = "home"
    }
    val items = listOf(
        "home" to "Dashboard", "clients" to "Clients", "employees" to "Caregivers", "attendance" to "Attendance",
        "bookings" to "Bookings", "services" to "Services", "payroll" to "Payroll", "leaves" to "Leave",
        "support" to "Support", "reports" to "Reports", "monitoring" to "Monitoring", "audit" to "Audit",
    )
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                JojoLogo(modifier = Modifier.padding(16.dp), compact = true)
                items.forEach { (key, label) ->
                    NavigationDrawerItem(label = { Text(label) }, selected = screen == key, onClick = {
                        screen = key
                        selected = null
                        scope.launch { drawer.close() }
                    })
                }
                TextButton(onClick = { scope.launch { runCatching { app.repo.logout() }; app.session.clear() } }, modifier = Modifier.padding(16.dp)) { Text("Sign out") }
            }
        },
    ) {
        Scaffold(topBar = {
            TopAppBar(
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                title = { Text(items.firstOrNull { it.first == screen }?.second ?: "Admin") },
                navigationIcon = {
                    IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Outlined.Menu, "Menu") }
                },
            )
        }) { padding ->
            when (screen) {
                "clients" -> if (selected == null) PeopleList(padding, true, { selected = it }, { selected = "new" }) else ClientForm(padding, selected.takeIf { it != "new" }) { selected = null }
                "employees" -> if (selected == null) PeopleList(padding, false, { selected = it }, { selected = "new" }) else EmployeeForm(padding, selected.takeIf { it != "new" }) { selected = null }
                "attendance" -> if (selected == null) AttendanceList(padding) { selected = it } else AttendanceDetail(padding, selected!!) { selected = null }
                "bookings" -> if (selected == null) BookingAdminList(padding) { selected = it } else BookingAdminDetail(padding, selected!!) { selected = null }
                "services" -> ServicesAdmin(padding)
                "payroll" -> PayrollAdmin(padding)
                "leaves" -> LeaveAdmin(padding)
                "support" -> TicketAdmin(padding)
                "reports" -> ReportAdmin(padding)
                "monitoring" -> MonitorAdmin(padding)
                "audit" -> AuditAdmin(padding)
                else -> Dash(padding)
            }
        }
    }
}

@Composable
private fun Dash(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    Load(key = "dash", loader = { app.repo.adminDashboard() }) { data, refresh ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftCard(Modifier.weight(1f)) { Text("Clients"); Text("${data.activeClients}/${data.totalClients}", style = MaterialTheme.typography.headlineMedium) }
                SoftCard(Modifier.weight(1f)) { Text("On duty"); Text("${data.employeesOnDuty}", style = MaterialTheme.typography.headlineMedium) }
            }
            SoftCard {
                Text("Today's services: ${data.todayServices}")
                Text("Pending approvals: ${data.pendingApprovals}")
                Text("Incomplete attendance: ${data.incompleteAttendance}")
                Text("Missing today: ${data.missingToday}")
                Text("Approved payroll this month: ${money(data.monthNetPayrollPaise)}")
                Text("Open support: ${data.openTickets}")
            }
            Text("Today", style = MaterialTheme.typography.titleMedium)
            data.todayAttendance.forEach { Text("${it.employeeName} · ${it.clientName} · ${it.status}") }
            TextButton(onClick = refresh) { Text("Refresh") }
        }
    }
}

@Composable
private fun PeopleList(padding: androidx.compose.foundation.layout.PaddingValues, clients: Boolean, onOpen: (String) -> Unit, onNew: () -> Unit) {
    val app = LocalApp.current
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("ALL") }
    Load(key = "$clients-$query-$status", loader = { if (clients) app.repo.clients(query, status) else app.repo.employees(query, status) }) { _, _ ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp)) {
            Field("Search", query, { query = it })
            Field("Status ALL, ACTIVE, INACTIVE, ARCHIVED", status, { status = it.uppercase() })
            Button(onClick = onNew) { Text(if (clients) "Add client" else "Add caregiver") }
            Load(key = "list-$clients-$query-$status", loader = {
                if (clients) app.repo.clients(query, status).map { it.id to "${it.fullName} · ${it.status}" }
                else app.repo.employees(query, status).map { it.id to "${it.fullName} · ${it.verificationStatus}" }
            }) { rows, _ ->
                if (rows.isEmpty()) Text("Nothing here yet.")
                rows.forEach { (id, label) -> Line(label, "Open") { onOpen(id) } }
            }
        }
    }
}

@Composable
private fun ClientForm(padding: androidx.compose.foundation.layout.PaddingValues, id: String?, onBack: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var lat by remember { mutableStateOf("") }
    var lng by remember { mutableStateOf("") }
    var radius by remember { mutableStateOf("150") }
    var notes by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf(id == null) }
    LaunchedEffect(id) {
        if (id == null) return@LaunchedEffect
        try {
            val client = app.repo.client(id)
            name = client.fullName
            phone = client.phone.orEmpty().removePrefix("91")
            email = client.email.orEmpty()
            address = client.address
            city = client.city
            pin = client.pincode
            lat = client.latitude?.toString().orEmpty()
            lng = client.longitude?.toString().orEmpty()
            radius = client.radiusMeters.toString()
            notes = client.notes
            ready = true
        } catch (e: Exception) {
            message = e.message ?: "Could not load the client"
            ready = true
        }
    }
    if (id != null && !ready) {
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) { Text("Loading client...") }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (id == null) "New client" else "Edit client", style = MaterialTheme.typography.headlineMedium)
        Field("Name", name, { name = it })
        Field("Mobile", phone, { phone = it })
        Field("Email", email, { email = it })
        Field("Password, blank keeps the current one", password, { password = it })
        Field("Address", address, { address = it })
        Field("City", city, { city = it })
        Field("PIN", pin, { pin = it })
        Field("Latitude", lat, { lat = it })
        Field("Longitude", lng, { lng = it })
        Field("Radius metres", radius, { radius = it })
        Field("Notes", notes, { notes = it })
        Button(onClick = {
            scope.launch {
                try {
                    val saved = app.repo.saveClient(id, ClientWrite(name, phone, email, password, "", address, city, pin, lat.toDoubleOrNull(), lng.toDoubleOrNull(), radius.toIntOrNull() ?: 150, notes))
                    message = saved.temporaryPassword?.let { "Saved. Temporary password: $it" } ?: "Saved."
                } catch (e: Exception) {
                    message = e.message ?: "Could not save"
                }
            }
        }) { Text("Save") }
        if (id != null) OutlinedButton(onClick = { scope.launch { message = runCatching { app.repo.archiveClient(id).message }.getOrElse { it.message ?: "Could not archive" } } }) { Text("Archive") }
        if (message.isNotBlank()) Text(message)
        TextButton(onClick = onBack) { Text("Back") }
    }
}

@Composable
private fun EmployeeForm(padding: androidx.compose.foundation.layout.PaddingValues, id: String?, onBack: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var emergency by remember { mutableStateOf("") }
    var designation by remember { mutableStateOf("Caregiver") }
    var joining by remember { mutableStateOf(LocalDate.now().toString()) }
    var languages by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var salary by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var codeLine by remember { mutableStateOf("") }
    var photoUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(id) {
        if (id == null) return@LaunchedEffect
        try {
            val emp = app.repo.employee(id)
            name = emp.fullName
            phone = emp.phone.orEmpty().removePrefix("91")
            email = emp.email.orEmpty()
            address = emp.address
            emergency = emp.emergencyContact
            designation = emp.designation
            joining = emp.joiningDate
            languages = emp.languages
            bio = emp.bio
            salary = if (emp.baseAmountPaise == 0L) "" else (emp.baseAmountPaise / 100).toString()
            codeLine = "${emp.employeeCode} · ${emp.verificationStatus}"
            photoUrl = emp.photoUrl
        } catch (e: Exception) {
            message = e.message ?: "Could not load the caregiver"
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (id == null) "New caregiver" else "Caregiver", style = MaterialTheme.typography.headlineMedium)
        if (codeLine.isNotBlank()) Text(codeLine)
        if (photoUrl != null) RemoteImage(photoUrl, Modifier.fillMaxWidth())
        Field("Name", name, { name = it })
        Field("Mobile", phone, { phone = it })
        Field("Email", email, { email = it })
        Field("Address", address, { address = it })
        Field("Emergency contact", emergency, { emergency = it })
        Field("Designation", designation, { designation = it })
        Field("Joining date", joining, { joining = it })
        Field("Languages", languages, { languages = it })
        Field("About", bio, { bio = it })
        Field("Salary override in rupees, optional", salary, { salary = it })
        Button(onClick = {
            scope.launch {
                try {
                    app.repo.saveEmployee(id, EmployeeWrite(name, phone, email, address, emergency, designation, joining, "ACTIVE", 0, languages, bio, false, "", rupeesToPaise(salary)))
                    message = "Saved. The caregiver signs in with an OTP on this mobile number."
                } catch (e: Exception) {
                    message = e.message ?: "Could not save"
                }
            }
        }) { Text("Save") }
        if (id != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { scope.launch { runCatching { app.repo.verifyEmployee(id, VerifyBody("VERIFIED", true, "Verified by admin")) }; message = "Verified" } }) { Text("Verify") }
                OutlinedButton(onClick = { scope.launch { message = runCatching { app.repo.archiveEmployee(id).message }.getOrElse { it.message ?: "Could not archive" } } }) { Text("Archive") }
            }
        }
        if (message.isNotBlank()) Text(message)
        TextButton(onClick = onBack) { Text("Back") }
    }
}

@Composable
private fun AttendanceList(padding: androidx.compose.foundation.layout.PaddingValues, onOpen: (String) -> Unit) {
    val app = LocalApp.current
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var status by remember { mutableStateOf("ALL") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp)) {
        Field("Date YYYY-MM-DD", date, { date = it })
        Field("Status ALL, INCOMPLETE, COMPLETE, PENDING, APPROVED", status, { status = it.uppercase() })
        Load(key = "$date-$status", loader = { app.repo.attendance(date, status) to app.repo.missing(date) }) { pair, _ ->
            Text("Missing", style = MaterialTheme.typography.titleMedium)
            if (pair.second.isEmpty()) Text("No missing attendance for this date.")
            pair.second.forEach { Text("${it.employeeName} · ${it.clientName} · ${it.shiftStart}") }
            Text("Records", style = MaterialTheme.typography.titleMedium)
            pair.first.forEach { row -> Line("${row.employeeName} · ${row.clientName}", row.status) { onOpen(row.id) } }
        }
    }
}

@Composable
private fun AttendanceDetail(padding: androidx.compose.foundation.layout.PaddingValues, id: String, onBack: () -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("") }
    Load(key = id, loader = { app.repo.attendanceItem(id) }) { row, refresh ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${row.employeeName} at ${row.clientName}", style = MaterialTheme.typography.headlineMedium)
            StatusChip(row.status)
            StatusChip(row.reviewStatus)
            Text("Shift ${row.shiftStart}–${row.shiftEnd}")
            Text("In ${row.checkInAt?.clock() ?: "missing"} · Out ${row.checkOutAt?.clock() ?: "missing"}")
            Text("Late ${row.lateMinutes}m · Early ${row.earlyMinutes}m · Worked ${minutes(row.workedMinutes)}")
            Text("Check-in ${row.checkInDistanceMeters ?: "—"}m · Check-out ${row.checkOutDistanceMeters ?: "—"}m")
            if (row.clockSkew) Text("The phone clock differed from the server by more than 10 minutes. The saved time is the server time.")
            if (row.adminOverride) Text("An admin marked this complete without both photos.")
            RemoteImage(row.checkInPhotoUrl, Modifier.fillMaxWidth().padding(vertical = 4.dp))
            RemoteImage(row.checkOutPhotoUrl, Modifier.fillMaxWidth())
            if (row.checkInLat != null && row.checkInLng != null) {
                OutlinedButton(onClick = { openMaps(context, row.checkInLat, row.checkInLng, "Check-in") }) { Text("Check-in map") }
            }
            if (row.checkOutLat != null && row.checkOutLng != null) {
                OutlinedButton(onClick = { openMaps(context, row.checkOutLat, row.checkOutLng, "Check-out") }) { Text("Check-out map") }
            }
            Field("Review note", note, { note = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { scope.launch { messageRun({ app.repo.reviewAttendance(id, "APPROVED", note) }, refresh) } }) { Text("Approve") }
                OutlinedButton(onClick = { scope.launch { messageRun({ app.repo.reviewAttendance(id, "REJECTED", note) }, refresh) } }) { Text("Reject") }
            }
            OutlinedButton(onClick = {
                scope.launch {
                    runCatching { app.repo.correctAttendance(id, CorrectBody(note = note, markComplete = true)) }
                    refresh()
                }
            }) { Text("Correct and mark complete") }
            Text("Correction requires a note of at least 10 characters. The original timestamps stay in the audit log. Incomplete attendance is not paid unless you correct it.")
            TextButton(onClick = onBack) { Text("Back") }
        }
    }
}

private suspend fun messageRun(block: suspend () -> Unit, refresh: () -> Unit) {
    runCatching { block() }
    refresh()
}

@Composable
private fun BookingAdminList(padding: androidx.compose.foundation.layout.PaddingValues, onOpen: (String) -> Unit) {
    val app = LocalApp.current
    var status by remember { mutableStateOf("ALL") }
    Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        Field("Status or ALL", status, { status = it.uppercase() })
        Load(key = status, loader = { app.repo.adminBookings(status) }) { items, _ ->
            Column(Modifier.verticalScroll(rememberScrollState())) {
                items.forEach { Line("${it.clientName} · ${it.serviceName}", it.status) { onOpen(it.id) } }
            }
        }
    }
}

@Composable
private fun BookingAdminDetail(padding: androidx.compose.foundation.layout.PaddingValues, id: String, onBack: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("") }
    Load(key = id, loader = { app.repo.adminBooking(id) to app.repo.employees("", "ACTIVE") }) { pair, refresh ->
        val booking = pair.first
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(booking.clientName, style = MaterialTheme.typography.headlineMedium)
            Text("${booking.serviceName} · ${money(booking.pricePaise)}")
            StatusChip(booking.status)
            Info("When", "${booking.startDate} to ${booking.endDate} ${booking.shiftStart}–${booking.shiftEnd}")
            Info("Address", "${booking.address}, ${booking.city}")
            Info("Assigned", booking.assignedEmployeeName)
            Text("Share profiles", style = MaterialTheme.typography.titleMedium)
            pair.second.filter { it.verificationStatus == "VERIFIED" }.forEach { emp ->
                OutlinedButton(onClick = { scope.launch { runCatching { app.repo.shareCandidates(id, listOf(emp.id)) }; refresh() } }) { Text("Share ${emp.fullName}") }
                OutlinedButton(onClick = { scope.launch { runCatching { app.repo.assign(id, emp.id, note) }; refresh() } }) { Text("Assign ${emp.fullName}") }
                OutlinedButton(onClick = { scope.launch { runCatching { app.repo.replace(id, emp.id, note) }; refresh() } }) { Text("Replace with ${emp.fullName}") }
            }
            Field("Note", note, { note = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("CANCELLED", "COMPLETED", "ACTIVE").forEach { status ->
                    TextButton(onClick = { scope.launch { runCatching { app.repo.bookingStatus(id, status, note) }; refresh() } }) { Text(status) }
                }
            }
            TextButton(onClick = onBack) { Text("Back") }
        }
    }
}

@Composable
private fun ServicesAdmin(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var serviceId by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Services and prices are editable. The seeded prices are starting values, not a permanent rate card.", style = MaterialTheme.typography.bodyMedium)
        Load(key = "services-admin", loader = { app.repo.services(true) }) { items, refresh ->
            items.forEach { service ->
                SoftCard {
                    Text(service.name, style = MaterialTheme.typography.titleMedium)
                    service.plans.forEach { Text("${it.name}: ${money(it.pricePaise)} / ${it.billingUnit} · ${if (it.active) "active" else "hidden"}") }
                    OutlinedButton(onClick = { scope.launch { app.repo.saveService(service.id, ServiceWrite(service.name, service.description, service.durationLabel, service.shiftsLabel, service.inclusions, service.exclusions, !service.active, service.sortOrder)); refresh() } }) {
                        Text(if (service.active) "Deactivate" else "Activate")
                    }
                    TextButton(onClick = { serviceId = service.id }) { Text("Add a price to this service") }
                }
            }
        }
        Field("New service name", name, { name = it })
        Button(onClick = {
            scope.launch {
                try {
                    app.repo.saveService(null, ServiceWrite(name, "Describe this care.", "Duration", "Shifts", "", ""))
                    message = "Service added. Add a price next."
                } catch (e: Exception) {
                    message = e.message ?: "Could not add"
                }
            }
        }) { Text("Add service") }
        Field("Price in rupees", price, { price = it })
        Button(onClick = {
            scope.launch {
                try {
                    app.repo.savePlan(null, PlanWrite(serviceId, "Standard", rupeesToPaise(price), "MONTH", true))
                    message = "Price saved."
                } catch (e: Exception) {
                    message = e.message ?: "Could not save the price"
                }
            }
        }, enabled = serviceId.isNotBlank()) { Text("Save price") }
        if (message.isNotBlank()) Text(message)
    }
}

@Composable
private fun PayrollAdmin(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val now = LocalDate.now()
    var year by remember { mutableStateOf(now.year.toString()) }
    var month by remember { mutableStateOf(now.monthValue.toString()) }
    var employeeId by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("BONUS") }
    var message by remember { mutableStateOf("Calculate creates a draft. Approval locks it. Incomplete attendance is excluded unless a policy says otherwise.") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field("Year", year, { year = it })
        Field("Month", month, { month = it })
        Button(onClick = { scope.launch { message = runCatching { val run = app.repo.calculatePayroll(year.toInt(), month.toInt()); "Draft ${run.id} · ${run.slipCount} slips" }.getOrElse { it.message ?: "Could not calculate" } } }) { Text("Calculate") }
        Field("Employee id for bonus, deduction, or advance", employeeId, { employeeId = it })
        Field("Kind BONUS, DEDUCTION, or ADVANCE", kind, { kind = it.uppercase() })
        Field("Amount in rupees", amount, { amount = it })
        OutlinedButton(onClick = {
            scope.launch {
                message = runCatching { app.repo.addAdjustment(AdjustmentWrite(employeeId, year.toInt(), month.toInt(), kind, rupeesToPaise(amount), "Entered by admin")).kind + " saved" }.getOrElse { it.message ?: "Could not save" }
            }
        }) { Text("Add adjustment") }
        Load(key = "payroll", loader = { app.repo.payroll() }) { runs, refresh ->
            runs.forEach { run ->
                SoftCard {
                    Text("${run.month}/${run.year} · ${run.status} · ${money(run.totalNetPaise)}")
                    if (run.status != "APPROVED") Button(onClick = { scope.launch { runCatching { app.repo.approvePayroll(run.id) }; refresh() } }) { Text("Approve") }
                    OutlinedButton(onClick = { scope.launch { runCatching { shareBytes(context, "payroll.csv", app.repo.payrollCsv(run.id), "text/csv") } } }) { Text("Export CSV") }
                }
            }
        }
        Text(message)
    }
}

@Composable
private fun LeaveAdmin(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    Load(key = "leave-admin", loader = { app.repo.leaves() }) { items, refresh ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp)) {
            items.forEach { leave ->
                SoftCard {
                    Text("${leave.employeeName}: ${leave.startDate} to ${leave.endDate} · ${leave.type}")
                    StatusChip(leave.status)
                    Text(leave.reason)
                    if (leave.status == "PENDING") {
                        Row {
                            TextButton(onClick = { scope.launch { app.repo.reviewLeave(leave.id, "APPROVED", "Approved"); refresh() } }) { Text("Approve") }
                            TextButton(onClick = { scope.launch { app.repo.reviewLeave(leave.id, "REJECTED", "Rejected"); refresh() } }) { Text("Reject") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TicketAdmin(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var reply by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    BackHandler(open != null) { open = null }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp)) {
        Load(key = "tickets", loader = { app.repo.adminTickets() }) { items, _ ->
            items.forEach { Line(it.subject, it.status) { open = it.id } }
        }
        open?.let { id ->
            Load(key = id, loader = { app.repo.adminTicket(id) }) { detail, refresh ->
                Text(detail.ticket.subject, style = MaterialTheme.typography.titleMedium)
                detail.messages.forEach { Text("${it.senderName}: ${it.body}") }
                Field("Reply", reply, { reply = it })
                Button(onClick = { scope.launch { app.repo.adminReply(id, reply); reply = ""; refresh() } }) { Text("Reply") }
                OutlinedButton(onClick = { scope.launch { app.repo.closeTicket(id); refresh() } }) { Text("Close") }
            }
        }
    }
}

@Composable
private fun ReportAdmin(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    val today = LocalDate.now()
    Load(key = "report", loader = { app.repo.report(today.withDayOfMonth(1).toString(), today.toString()) }) { report, _ ->
        Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("This month", style = MaterialTheme.typography.headlineMedium)
            Text("New parents: ${report.newClients}")
            Text("New bookings: ${report.newBookings}")
            Text("Confirmed or active: ${report.confirmedBookings}")
            Text("Cancelled: ${report.cancelledBookings}")
            Text("Complete attendance: ${report.attendanceComplete}")
            Text("Incomplete attendance: ${report.attendanceIncomplete}")
            Text("Approved attendance: ${report.attendanceApproved}")
            Text("Collected: ${money(report.revenuePaise)}")
            Text("Outstanding: ${money(report.outstandingPaise)}")
            Text("Open tickets: ${report.openTickets}")
        }
    }
}

@Composable
private fun MonitorAdmin(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    Load(key = "monitor", loader = { app.repo.monitoring() }) { data, _ ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${data.consentedEmployees} of ${data.activeEmployees} active caregivers accepted the current policy.")
            Text("Ordinary Android phones cannot be monitored secretly, and this app does not try. It stores JOJO CARE screen time and, only with permission, one total for screen-on time. Personal app names, messages, and passwords are not collected. A company-owned device can submit the same totals with source “enterprise”.")
            if (data.items.isEmpty()) Text("No work sessions yet.")
            data.items.forEach {
                Text("${it.shiftDate} · ${it.employeeName} · JOJO ${it.jojoForegroundSeconds / 60}m · screen ${it.deviceActiveSeconds / 60}m · ${it.source}")
            }
        }
    }
}

@Composable
private fun AuditAdmin(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("CLIENT") }
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp)) {
        Text("Send a notification", style = MaterialTheme.typography.titleMedium)
        Field("Role CLIENT, EMPLOYEE, ADMIN, or ALL", role, { role = it.uppercase() })
        Field("Title", title, { title = it })
        Field("Message", body, { body = it })
        Button(onClick = { scope.launch { message = runCatching { app.repo.broadcast(role, title, body).message }.getOrElse { it.message ?: "Could not send" } } }) { Text("Send") }
        if (message.isNotBlank()) Text(message)
        Text("Audit log", style = MaterialTheme.typography.titleMedium)
        Load(key = "audit", loader = { app.repo.audit() }) { items, _ ->
            items.forEach { Text("${it.action} · ${it.actorName} · ${it.detail}") }
        }
    }
}
