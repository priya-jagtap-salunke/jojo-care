package `in`.jojocare.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import `in`.jojocare.app.util.awaitTask
import `in`.jojocare.app.data.BabyWrite
import `in`.jojocare.app.data.BookingWrite
import `in`.jojocare.app.data.ClientSelfUpdate
import `in`.jojocare.app.data.PlanDto
import `in`.jojocare.app.data.ServiceDto
import `in`.jojocare.app.util.clock
import `in`.jojocare.app.util.money
import `in`.jojocare.app.util.stamp
import `in`.jojocare.app.util.unitLabel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientApp() {
    val app = LocalApp.current
    var tab by remember { mutableStateOf("home") }
    var service by remember { mutableStateOf<ServiceDto?>(null) }
    var plan by remember { mutableStateOf<PlanDto?>(null) }
    var bookingId by remember { mutableStateOf<String?>(null) }
    Scaffold(bottomBar = {
        if (service == null && bookingId == null && plan == null) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                listOf(
                    Triple("home", Icons.Outlined.Home, "Home"),
                    Triple("care", Icons.Outlined.Spa, "Care"),
                    Triple("bookings", Icons.Outlined.CalendarMonth, "Bookings"),
                    Triple("support", Icons.Outlined.SupportAgent, "Help"),
                    Triple("account", Icons.Outlined.AccountCircle, "Account"),
                ).forEach { (id, icon, label) ->
                    NavigationBarItem(selected = tab == id, onClick = { tab = id }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            }
        }
    }) { padding ->
        when {
            bookingId != null -> BookingDetail(bookingId!!, padding) { bookingId = null }
            plan != null && service != null -> BookForm(service!!, plan!!, padding) { plan = null }
            service != null -> ServiceDetail(service!!, padding, onBack = { service = null }, onPlan = { plan = it })
            tab == "care" -> CareList(padding) { service = it }
            tab == "bookings" -> BookingList(padding) { bookingId = it }
            tab == "support" -> SupportPane(padding, parent = true)
            tab == "account" -> ClientAccount(padding)
            else -> ClientHome(padding) { tab = "care" }
        }
    }
}

@Composable
private fun ClientHome(padding: androidx.compose.foundation.layout.PaddingValues, onCare: () -> Unit) {
    val app = LocalApp.current
    Load(key = "client-home", loader = { app.repo.clientDashboard() }) { data, refresh ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            JojoLogo(compact = true)
            Text("Hello, ${data.profile.fullName.substringBefore(' ')}", style = MaterialTheme.typography.headlineMedium)
            Text("Your care, attendance, and payments stay in one place.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            val booking = data.booking
            SoftCard {
                Text(booking?.serviceName ?: "No care booked yet", style = MaterialTheme.typography.titleLarge)
                if (booking == null) {
                    Text("Choose day, live-in, an instant visit, japa, or a governess. Profiles come next, and care starts only after you confirm.")
                    Button(onClick = onCare, modifier = Modifier.fillMaxWidth()) { Text("Choose a service") }
                } else {
                    Text("${booking.planName} · ${booking.shiftStart}–${booking.shiftEnd}")
                    booking.assignedEmployeeName?.let { Text("Caregiver: $it") }
                    StatusChip(booking.status)
                    HireSteps(booking.status)
                }
            }
            data.todayAttendance?.let { att ->
                SoftCard {
                    Text("Today's attendance", style = MaterialTheme.typography.titleMedium)
                    Text("In ${att.checkInAt?.clock() ?: "—"}  ·  Out ${att.checkOutAt?.clock() ?: "—"}")
                    StatusChip(att.status)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RemoteImage(att.checkInPhotoUrl, Modifier.weight(1f))
                        RemoteImage(att.checkOutPhotoUrl, Modifier.weight(1f))
                    }
                }
            }
            if (data.invoices.isNotEmpty()) {
                SoftCard {
                    Text("Payments", style = MaterialTheme.typography.titleMedium)
                    data.invoices.take(3).forEach { Text("${it.description} · ${money(it.amountPaise)} · ${friendlyStatus(it.status)}") }
                }
            }
            TextButton(onClick = refresh) { Text("Refresh") }
        }
    }
}

@Composable
private fun CareList(padding: androidx.compose.foundation.layout.PaddingValues, onOpen: (ServiceDto) -> Unit) {
    val app = LocalApp.current
    Load(key = "services", loader = { app.repo.services() }) { items, _ ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose your care", style = MaterialTheme.typography.headlineMedium)
            Text("Same path for every service: pick a plan, review profiles, talk, then confirm.")
            items.forEach { service ->
                SoftCard {
                    Text(service.name, style = MaterialTheme.typography.titleLarge)
                    Text(service.durationLabel, color = MaterialTheme.colorScheme.primary)
                    Text(service.description, maxLines = 3)
                    val price = service.plans.firstOrNull()
                    if (price != null) Text("${money(price.pricePaise)} / ${unitLabel(price.billingUnit)}", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = { onOpen(service) }, modifier = Modifier.fillMaxWidth()) { Text("View plans") }
                }
            }
        }
    }
}

@Composable
private fun ServiceDetail(service: ServiceDto, padding: androidx.compose.foundation.layout.PaddingValues, onBack: () -> Unit, onPlan: (PlanDto) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(service.name, style = MaterialTheme.typography.headlineMedium)
        Text(service.shiftsLabel)
        Text(service.description)
        Text("Included", style = MaterialTheme.typography.titleMedium)
        Text(service.inclusions)
        Text("Not included", style = MaterialTheme.typography.titleMedium)
        Text(service.exclusions)
        service.plans.filter { it.active }.forEach { plan ->
            SoftCard {
                Text(plan.name, style = MaterialTheme.typography.titleMedium)
                Text("${money(plan.pricePaise)} / ${unitLabel(plan.billingUnit)}")
                Button(onClick = { onPlan(plan) }) { Text("Request this plan") }
            }
        }
        Text("You pay JOJO, and JOJO pays the caregiver. The amount is shown again before the booking is confirmed. Prices can change before you send the request.")
        TextButton(onClick = onBack) { Text("Back") }
    }
}

@Composable
private fun BookForm(service: ServiceDto, plan: PlanDto, padding: androidx.compose.foundation.layout.PaddingValues, onDone: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var address by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("Chhatrapati Sambhajinagar") }
    var pin by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("") }
    var end by remember { mutableStateOf("") }
    var shiftStart by remember { mutableStateOf("09:00") }
    var shiftEnd by remember { mutableStateOf("18:00") }
    var notes by remember { mutableStateOf("") }
    var baby by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf("") }
    var lat by remember { mutableStateOf<Double?>(null) }
    var lng by remember { mutableStateOf<Double?>(null) }
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Request ${service.name}", style = MaterialTheme.typography.headlineMedium)
        Text("${plan.name} · ${money(plan.pricePaise)} / ${unitLabel(plan.billingUnit)}")
        Text("Tell us the home, the hours, and the baby. We then share caregiver profiles. Nothing starts until you have talked and confirmed.")
        Field("Home address", address, { address = it })
        Field("City", city, { city = it })
        Field("PIN code", pin, { pin = it })
        Field("Start date YYYY-MM-DD", start, { start = it })
        Field("End date YYYY-MM-DD", end, { end = it })
        Field("Shift start HH:mm", shiftStart, { shiftStart = it })
        Field("Shift end HH:mm", shiftEnd, { shiftEnd = it })
        Text("Use the same start and end time for a 24-hour shift.")
        Field("Baby's name", baby, { baby = it })
        Field("Baby date of birth", dob, { dob = it })
        Field("Notes", notes, { notes = it })
        OutlinedButton(onClick = {
            scope.launch {
                try {
                    val location = LocationServices.getFusedLocationProviderClient(context)
                        .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token).awaitTask()
                    lat = location?.latitude
                    lng = location?.longitude
                    message = if (location == null) "Location is unavailable." else "Home pin saved from this phone."
                } catch (e: Exception) {
                    message = "Allow location, then try again."
                }
            }
        }) { Text(if (lat == null) "Use my location" else "Location saved") }
        if (message.isNotBlank()) Text(message)
        Button(onClick = {
            scope.launch {
                try {
                    app.repo.createBooking(BookingWrite(service.id, plan.id, address, city, pin, lat, lng, start, end, shiftStart, shiftEnd, notes, baby, dob))
                    message = "Request sent. We will share caregiver profiles after review."
                } catch (e: Exception) {
                    message = e.message ?: "Could not send the request"
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Send request") }
        TextButton(onClick = onDone) { Text("Back") }
    }
}

@Composable
private fun BookingList(padding: androidx.compose.foundation.layout.PaddingValues, onOpen: (String) -> Unit) {
    val app = LocalApp.current
    Load(key = "bookings", loader = { app.repo.myBookings() }) { items, _ ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp)) {
            Text("Bookings", style = MaterialTheme.typography.headlineMedium)
            if (items.isEmpty()) Text("When you request care, it will show up here.")
            items.forEach { booking ->
                Line("${booking.serviceName} · ${booking.startDate}", booking.status) { onOpen(booking.id) }
            }
        }
    }
}

@Composable
private fun BookingDetail(id: String, padding: androidx.compose.foundation.layout.PaddingValues, onBack: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("") }
    Load(key = id, loader = { app.repo.myBooking(id) }) { booking, refresh ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(booking.serviceName, style = MaterialTheme.typography.headlineMedium)
            StatusChip(booking.status)
            HireSteps(booking.status)
            Text(
                when (booking.status) {
                    "REQUESTED" -> "We have your request. Caregiver profiles are the next step."
                    "PROFILES_SHARED" -> "Read each profile, then shortlist the person you want to talk to."
                    "INTERVIEW" -> "Your shortlist is saved. JOJO will arrange the conversation before care starts."
                    "CONFIRMED" -> "This caregiver is confirmed. Care begins on the start date."
                    "ACTIVE" -> "Care is underway. Today’s photo and time appear on Home."
                    "REPLACEMENT_REQUESTED" -> "We are finding another caregiver. The current one stays until we confirm a change."
                    else -> "JOJO keeps attendance and pays the caregiver for this booking."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Info("Plan", "${booking.planName} · ${money(booking.pricePaise)}")
            Info("When", "${booking.startDate} to ${booking.endDate}, ${booking.shiftStart}–${booking.shiftEnd}")
            Info("Address", booking.address)
            Info("Caregiver", booking.assignedEmployeeName)
            Info("Caregiver phone", booking.assignedEmployeePhone)
            Info("Payment", booking.paymentStatus)
            if (booking.candidates.isNotEmpty()) {
                Text("Caregiver profiles", style = MaterialTheme.typography.titleMedium)
                Text("Shortlist one person to talk to. You can still ask for someone else before care is confirmed.")
                booking.candidates.forEach { card ->
                    SoftCard {
                        Text(card.fullName, style = MaterialTheme.typography.titleMedium)
                        Text("${card.designation} · ${card.experienceYears} years · ${card.languages}")
                        Text(card.bio)
                        StatusChip(card.verificationStatus)
                        Button(onClick = { scope.launch { runCatching { app.repo.prefer(id, card.id) }; refresh() } }, modifier = Modifier.fillMaxWidth()) {
                            Text("Talk to ${card.fullName.substringBefore(' ')}")
                        }
                    }
                }
            }
            Field("Note", reason, { reason = it })
            if (booking.status in setOf("REQUESTED", "PROFILES_SHARED", "INTERVIEW")) {
                OutlinedButton(onClick = { scope.launch { runCatching { app.repo.cancelBooking(id, reason) }; refresh() } }) { Text("Cancel request") }
            }
            if (booking.status in setOf("CONFIRMED", "ACTIVE")) {
                OutlinedButton(onClick = { scope.launch { runCatching { app.repo.replacement(id, reason) }; refresh() } }) { Text("Request a replacement") }
            }
            TextButton(onClick = onBack) { Text("Back") }
        }
    }
}

@Composable
fun SupportPane(padding: androidx.compose.foundation.layout.PaddingValues, parent: Boolean) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Support", style = MaterialTheme.typography.headlineMedium)
        Text("Call +91 7972962917 or write to support@jojocare.in.")
        OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/917972962917"))) }) { Text("WhatsApp") }
        Field("Subject", subject, { subject = it })
        Field("Message", message, { message = it })
        Button(onClick = {
            scope.launch {
                try {
                    if (parent) app.repo.openTicket(subject, message) else app.repo.employeeTicket(subject, message)
                    note = "Message sent."
                    subject = ""
                    message = ""
                } catch (e: Exception) {
                    note = e.message ?: "Could not send"
                }
            }
        }) { Text("Send") }
        if (note.isNotBlank()) Text(note)
        Load(key = "tickets-$parent", loader = { if (parent) app.repo.myTickets() else app.repo.employeeTickets() }) { items, _ ->
            items.forEach { Text("${it.subject} · ${it.status}") }
        }
    }
}

@Composable
private fun ClientAccount(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val session by app.session.current.collectAsStateWithLifecycle()
    Load(key = "account", loader = { app.repo.clientDashboard() }) { data, _ ->
        var name by remember(data.profile.id) { mutableStateOf(data.profile.fullName) }
        var address by remember(data.profile.id) { mutableStateOf(data.profile.address) }
        var city by remember(data.profile.id) { mutableStateOf(data.profile.city) }
        var pin by remember(data.profile.id) { mutableStateOf(data.profile.pincode) }
        var alt by remember(data.profile.id) { mutableStateOf(data.profile.alternatePhone) }
        var baby by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(session?.name ?: "Account", style = MaterialTheme.typography.headlineMedium)
            Info("Mobile", data.profile.phone)
            Info("Email", data.profile.email)
            Info("Baby", data.profile.babySummary)
            Field("Name", name, { name = it })
            Field("Alternate phone", alt, { alt = it })
            Field("Address", address, { address = it })
            Field("City", city, { city = it })
            Field("PIN", pin, { pin = it })
            Button(onClick = {
                scope.launch {
                    try {
                        app.repo.updateProfile(ClientSelfUpdate(name, alt, address, city, pin, data.profile.latitude, data.profile.longitude, data.profile.notes))
                        message = "Profile saved."
                    } catch (e: Exception) {
                        message = e.message ?: "Could not save"
                    }
                }
            }) { Text("Save profile") }
            Field("Add a baby", baby, { baby = it })
            OutlinedButton(onClick = { scope.launch { runCatching { app.repo.addBaby(BabyWrite(baby)) }; message = "Baby added." } }) { Text("Add baby") }
            Text("Invoices", style = MaterialTheme.typography.titleMedium)
            data.invoices.forEach { Text("${it.description}\n${money(it.paidPaise)} paid of ${money(it.amountPaise)} · ${it.status}") }
            Text("Notifications", style = MaterialTheme.typography.titleMedium)
            data.recentAttendance.take(5).forEach { Text("${it.workDate} · ${it.status} · in ${it.checkInAt?.stamp() ?: "—"}") }
            if (message.isNotBlank()) Text(message)
            PasswordChange()
            TextButton(onClick = { scope.launch { runCatching { app.repo.logout() }; app.session.clear() } }) { Text("Sign out") }
        }
    }
}

@Composable
fun PasswordChange() {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    Field("Current password", current, { current = it })
    Field("New password", next, { next = it })
    OutlinedButton(onClick = {
        scope.launch {
            try {
                message = app.repo.changePassword(current, next).message
                app.session.clear()
            } catch (e: Exception) {
                message = e.message ?: "Could not change password"
            }
        }
    }) { Text("Change password") }
    if (message.isNotBlank()) Text(message)
}
