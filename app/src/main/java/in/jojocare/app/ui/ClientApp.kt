package `in`.jojocare.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import `in`.jojocare.app.R
import `in`.jojocare.app.util.awaitTask
import `in`.jojocare.app.data.BabyWrite
import `in`.jojocare.app.data.BookingWrite
import `in`.jojocare.app.data.ClientSelfUpdate
import `in`.jojocare.app.data.NotificationDto
import `in`.jojocare.app.data.PlanDto
import `in`.jojocare.app.data.ServiceDto
import `in`.jojocare.app.util.clock
import `in`.jojocare.app.util.carePrice
import `in`.jojocare.app.util.money
import `in`.jojocare.app.util.stamp
import `in`.jojocare.app.util.unitLabel
import kotlinx.coroutines.launch

@Composable
fun ClientApp() {
    var tab by remember { mutableStateOf("home") }
    var service by remember { mutableStateOf<ServiceDto?>(null) }
    var plan by remember { mutableStateOf<PlanDto?>(null) }
    var bookingId by remember { mutableStateOf<String?>(null) }
    var pane by remember { mutableStateOf<String?>(null) }
    BackHandler(pane != null || bookingId != null || plan != null || service != null || tab != "home") {
        when {
            pane != null -> pane = null
            bookingId != null -> bookingId = null
            plan != null -> plan = null
            service != null -> service = null
            else -> tab = "home"
        }
    }
    Scaffold(bottomBar = {
        if (service == null && bookingId == null && plan == null && pane == null) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                listOf(
                    Triple("home", Icons.Outlined.Home, "Home"),
                    Triple("bookings", Icons.Outlined.CalendarMonth, "Bookings"),
                    Triple("help", Icons.Outlined.SupportAgent, "Help"),
                    Triple("account", Icons.Outlined.AccountCircle, "Account"),
                ).forEach { (id, icon, label) ->
                    NavigationBarItem(selected = tab == id, onClick = { tab = id }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            }
        }
    }) { padding ->
        when {
            pane == "attendance" -> ParentAttendance(padding) { pane = null }
            pane == "payments" -> ParentPayments(padding) { pane = null }
            bookingId != null -> BookingDetail(bookingId!!, padding, onBack = { bookingId = null }, onAttendance = { pane = "attendance" })
            plan != null && service != null -> BookForm(service!!, plan!!, padding, onDone = { plan = null }, onSent = {
                plan = null
                service = null
                tab = "bookings"
            })
            service != null -> ServiceDetail(service!!, padding, onBack = { service = null }, onPlan = { plan = it })
            tab == "bookings" -> BookingList(padding) { bookingId = it }
            tab == "help" -> SupportPane(padding, parent = true)
            tab == "account" -> ClientAccount(padding, onPayments = { pane = "payments" }, onAttendance = { pane = "attendance" })
            else -> ClientHome(padding, onOpen = { service = it }, onAttendance = { pane = "attendance" }, onPayments = { pane = "payments" })
        }
    }
}

@Composable
private fun ClientHome(padding: PaddingValues, onOpen: (ServiceDto) -> Unit, onAttendance: () -> Unit, onPayments: () -> Unit) {
    val app = LocalApp.current
    Load(key = "client-home", loader = { app.repo.clientDashboard() to app.repo.services() }) { pair, refresh ->
        val (data, services) = pair
        val ordered = services.sortedBy { it.sortOrder }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            JojoLogo(compact = true)
            Text("Hello, ${data.profile.fullName.substringBefore(' ')}", style = MaterialTheme.typography.headlineMedium)
            JojoCityHero()
            val booking = data.booking
            if (booking != null) {
                SoftCard(lifted = true) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CareGlyph(booking.serviceName, Modifier.size(64.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(booking.serviceName, style = MaterialTheme.typography.titleLarge)
                            Text("${booking.planName} · ${booking.shiftStart}–${booking.shiftEnd}")
                            booking.assignedEmployeeName?.let { Text("Caregiver: $it") }
                            StatusChip(booking.status)
                        }
                    }
                    HireSteps(booking.status)
                }
            }
            data.todayAttendance?.let { att ->
                SoftCard {
                    Text("Today's attendance", style = MaterialTheme.typography.titleMedium)
                    Text("Daily updates shared with parents.")
                    Text("In ${att.checkInAt?.clock() ?: "—"}  ·  Out ${att.checkOutAt?.clock() ?: "—"}")
                    StatusChip(att.status)
                    PhotoPair(att.checkInPhotoUrl, att.checkOutPhotoUrl)
                }
            }
            HomeCareBoard(ordered, onOpen)
            HireWithConfidence()
            ParentHirePath()
            ParentFaqs()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onAttendance, modifier = Modifier.weight(1f)) { Text("Attendance") }
                OutlinedButton(onClick = onPayments, modifier = Modifier.weight(1f)) { Text("Payments") }
            }
            if (data.invoices.isNotEmpty()) {
                SoftCard {
                    Text("Payments", style = MaterialTheme.typography.titleMedium)
                    Text("You pay JOJO. JOJO pays the caregiver.")
                    data.invoices.take(3).forEach { Text("${it.description} · ${money(it.amountPaise)} · ${friendlyStatus(it.status)}") }
                }
            }
            TextButton(onClick = refresh) { Text("Refresh") }
        }
    }
}

@Composable
private fun ServiceDetail(service: ServiceDto, padding: PaddingValues, onBack: () -> Unit, onPlan: (PlanDto) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = onBack) { Text("Back") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (service.id == "svc-governess") PremiumChip()
                Text(service.name, style = MaterialTheme.typography.headlineMedium)
            }
            CareGlyph(service.name, Modifier.size(if (service.id == "svc-governess") 132.dp else 84.dp))
        }
        careTagline(service)?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
        Text(careSubtitle(service), color = MaterialTheme.colorScheme.primary)
        Text(service.shiftsLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        priceLine(service)?.let { Text(it, color = PriceGreen, style = MaterialTheme.typography.titleMedium) }
        Text("What is a ${service.name} ?", style = MaterialTheme.typography.titleMedium)
        Text(service.description)
        if (service.inclusions.isNotBlank()) {
            Text("What she will help with?", style = MaterialTheme.typography.titleMedium)
            NoteLines(service.inclusions)
        }
        if (service.exclusions.isNotBlank()) {
            Text("What's excluded?", style = MaterialTheme.typography.titleMedium)
            NoteLines(service.exclusions)
        }
        if (livesIn(service)) LivingWithYou()
        Text("Choose a plan", style = MaterialTheme.typography.titleMedium)
        service.plans.filter { it.active }.forEach { plan ->
            SoftCard(lifted = true) {
                Text(plan.name, style = MaterialTheme.typography.titleMedium)
                Text(carePrice(plan.pricePaise, plan.billingUnit), color = PriceGreen, style = MaterialTheme.typography.titleMedium)
                Button(onClick = { onPlan(plan) }, modifier = Modifier.fillMaxWidth()) { Text("Request this plan") }
            }
        }
        Text("You pay JOJO, and JOJO pays the caregiver. You do not need to pay the caregiver separately. The amount is shown again before the booking is confirmed. Prices can change before you send the request.")
        ParentHirePath()
    }
}

@Composable
private fun BookForm(service: ServiceDto, plan: PlanDto, padding: androidx.compose.foundation.layout.PaddingValues, onDone: () -> Unit, onSent: () -> Unit) {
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
    var sent by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Confirm Details", style = MaterialTheme.typography.headlineMedium)
        Text(service.name, style = MaterialTheme.typography.titleLarge)
        Text("${plan.name} · ${money(plan.pricePaise)} / ${unitLabel(plan.billingUnit)}")
        Text("Tell us the home, the hours, and the baby. We then share caregiver profiles. Nothing starts until you have talked and confirmed.")
        Text("Your details", style = MaterialTheme.typography.titleMedium)
        Field("Enter detailed address", address, { address = it })
        Field("City", city, { city = it })
        Field("PIN code", pin, { pin = it })
        Field("Start date YYYY-MM-DD", start, { start = it })
        Field("End date YYYY-MM-DD", end, { end = it })
        Field("Shift start HH:mm", shiftStart, { shiftStart = it })
        Field("Shift end HH:mm", shiftEnd, { shiftEnd = it })
        Text("Use the same start and end time for a 24-hour shift.")
        Text("Child details", style = MaterialTheme.typography.titleMedium)
        Field("Baby's name", baby, { baby = it })
        Field("Baby date of birth", dob, { dob = it })
        Field("Any special preferences?", notes, { notes = it })
        Text("Confirm location", style = MaterialTheme.typography.titleMedium)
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
        }) { Text(if (lat == null) "Confirm location" else "Location saved") }
        if (message.isNotBlank()) Text(message)
        if (livesIn(service)) LivingWithYou()
        ContractBrief()
        if (sent) {
            Button(onClick = onSent, modifier = Modifier.fillMaxWidth()) { Text("View all requests") }
        } else {
            Button(onClick = {
                scope.launch {
                    try {
                        app.repo.createBooking(BookingWrite(service.id, plan.id, address, city, pin, lat, lng, start, end, shiftStart, shiftEnd, notes, baby, dob))
                        sent = true
                        message = "Request sent. We will share caregiver profiles after review. Care starts only after you confirm."
                    } catch (e: Exception) {
                        message = e.message ?: "Could not send the request"
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Send request") }
        }
        TextButton(onClick = onDone) { Text("Back") }
    }
}

@Composable
private fun BookingList(padding: androidx.compose.foundation.layout.PaddingValues, onOpen: (String) -> Unit) {
    val app = LocalApp.current
    Load(key = "bookings", loader = { app.repo.myBookings() }) { items, _ ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Your requests", style = MaterialTheme.typography.headlineMedium)
            Text("Once you confirm, your nanny starts on the scheduled date.")
            if (items.isEmpty()) Text("When you request care, it will show up here.")
            items.forEach { booking ->
                SoftCard(lifted = true, onClick = { onOpen(booking.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CareGlyph(booking.serviceName, Modifier.size(56.dp))
                        Column(Modifier.weight(1f)) {
                            Text(booking.serviceName, style = MaterialTheme.typography.titleMedium)
                            Text(booking.startDate, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    StatusChip(booking.status)
                }
            }
        }
    }
}

@Composable
private fun BookingDetail(id: String, padding: androidx.compose.foundation.layout.PaddingValues, onBack: () -> Unit, onAttendance: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("") }
    var actionNote by remember { mutableStateOf("") }
    val canChoose = setOf("PROFILES_SHARED", "INTERVIEW")
    Load(key = id, loader = { app.repo.myBooking(id) }) { booking, refresh ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CareGlyph(booking.serviceName, Modifier.size(64.dp))
                Text(booking.serviceName, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            }
            StatusChip(booking.status)
            HireSteps(booking.status)
            Text(
                when (booking.status) {
                    "REQUESTED" -> "We have your request. Select Profiles comes next."
                    "PROFILES_SHARED" -> "Browse handpicked caregiver profiles matched to your preferences. Shortlist the person you want to talk to."
                    "INTERVIEW" -> "Meet your shortlisted caregiver over a video call before making your choice. JOJO will arrange the conversation."
                    "CONFIRMED" -> "Once you confirm, your nanny starts on the scheduled date."
                    "ACTIVE" -> "Care is underway. Daily updates and check-in photos are under Attendance."
                    "REPLACEMENT_REQUESTED" -> "Where replacement support applies, JOJO will help you find another suitable caregiver. The current one stays until we confirm a change."
                    else -> "JOJO keeps attendance and pays the caregiver for this booking."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Info("Plan", "${booking.planName} · ${money(booking.pricePaise)}")
            Info("When", "${booking.startDate} to ${booking.endDate}, ${booking.shiftStart}–${booking.shiftEnd}")
            Info("Address", booking.address)
            Info("Caregiver", booking.assignedEmployeeName)
            Info("Caregiver phone", booking.assignedEmployeePhone)
            Info("Payment", friendlyStatus(booking.paymentStatus))
            if (booking.status in setOf("CONFIRMED", "ACTIVE", "REPLACEMENT_REQUESTED", "COMPLETED")) {
                OutlinedButton(onClick = onAttendance, modifier = Modifier.fillMaxWidth()) { Text("Attendance photos") }
            }
            if (booking.candidates.isNotEmpty()) {
                Text("Review Profiles", style = MaterialTheme.typography.titleLarge)
                Text("Choose your Nanny", style = MaterialTheme.typography.titleMedium)
                Text("Browse handpicked caregiver profiles matched to your preferences. Shortlist one person. You can change that choice before care is confirmed. Care does not start until you have talked and confirmed.")
                booking.candidates.forEach { card ->
                    val shortlisted = booking.preferredEmployeeId == card.id
                    SoftCard {
                        RemoteImage(card.photoUrl, Modifier.fillMaxWidth().height(180.dp))
                        Text(card.fullName, style = MaterialTheme.typography.titleMedium)
                        if (shortlisted) StatusChip("SHORTLISTED")
                        Text("${card.experienceYears} yrs Experience")
                        Text(
                            "अ आ  ${card.languages}",
                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Default),
                        )
                        Text(card.designation)
                        Text(card.bio)
                        StatusChip(card.verificationStatus)
                        if (booking.status in canChoose) {
                            Button(onClick = {
                                scope.launch {
                                    actionNote = runCatching { app.repo.prefer(id, card.id) }.fold(
                                        { "Shortlisted. JOJO will arrange the conversation." },
                                        { it.message ?: "Could not shortlist" },
                                    )
                                    refresh()
                                }
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (shortlisted) "Shortlisted" else "Shortlist ${card.fullName.substringBefore(' ')}")
                            }
                        }
                    }
                }
            }
            Field("Note", reason, { reason = it })
            if (booking.status in setOf("REQUESTED", "PROFILES_SHARED", "INTERVIEW")) {
                OutlinedButton(onClick = {
                    scope.launch {
                        actionNote = runCatching { app.repo.cancelBooking(id, reason) }.fold(
                            { "Request cancelled. Care had not started." },
                            { it.message ?: "Could not cancel" },
                        )
                        refresh()
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Cancel before care starts") }
            }
            if (booking.status in setOf("CONFIRMED", "ACTIVE")) {
                OutlinedButton(onClick = {
                    scope.launch {
                        actionNote = runCatching { app.repo.replacement(id, reason) }.fold(
                            { "Replacement requested. The current caregiver stays until JOJO confirms a change." },
                            { it.message ?: "Could not request a replacement" },
                        )
                        refresh()
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Request a replacement") }
            }
            if (actionNote.isNotBlank()) Text(actionNote)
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
    var openId by remember { mutableStateOf<String?>(null) }
    BackHandler(openId != null) { openId = null }
    if (openId != null) {
        TicketThread(openId!!, parent, padding) { openId = null }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (parent) "Help" else "Support", style = MaterialTheme.typography.headlineMedium)
        if (parent) Text("Dedicated support. Call, WhatsApp, or write if something needs to change.")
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
        Text("Your messages", style = MaterialTheme.typography.titleMedium)
        Load(key = "tickets-$parent", loader = { if (parent) app.repo.myTickets() else app.repo.employeeTickets() }) { items, _ ->
            if (items.isEmpty()) Text("No messages yet.")
            items.forEach { ticket ->
                Line(ticket.subject, friendlyStatus(ticket.status)) { openId = ticket.id }
            }
        }
        if (!parent) CaregiverNotes()
    }
}

@Composable
private fun TicketThread(id: String, parent: Boolean, padding: androidx.compose.foundation.layout.PaddingValues, onBack: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var reply by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    Load(key = "thread-$id", loader = { if (parent) app.repo.myTicket(id) else app.repo.employeeTicketDetail(id) }) { detail, refresh ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(detail.ticket.subject, style = MaterialTheme.typography.headlineMedium)
            StatusChip(detail.ticket.status)
            detail.messages.forEach { msg ->
                SoftCard {
                    Text(msg.senderName, style = MaterialTheme.typography.titleSmall)
                    Text(msg.body)
                    Text(msg.createdAt.stamp(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Field("Reply", reply, { reply = it })
            Button(onClick = {
                scope.launch {
                    try {
                        if (parent) app.repo.replyTicket(id, reply) else app.repo.employeeReply(id, reply)
                        reply = ""
                        note = "Reply sent."
                        refresh()
                    } catch (e: Exception) {
                        note = e.message ?: "Could not reply"
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Send reply") }
            if (note.isNotBlank()) Text(note)
            TextButton(onClick = onBack) { Text("Back") }
        }
    }
}

@Composable
private fun CaregiverNotes() {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<NotificationDto>>(emptyList()) }
    LaunchedEffect(Unit) {
        items = runCatching { app.repo.notifications() }.getOrDefault(emptyList())
    }
    Text("Notifications", style = MaterialTheme.typography.titleMedium)
    if (items.isEmpty()) Text("You're up to date.")
    items.forEach { note ->
        SoftCard {
            Text(note.title, style = MaterialTheme.typography.titleMedium)
            Text(note.body)
            if (!note.read) {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { app.repo.markRead(note.id) }
                        items = items.map { if (it.id == note.id) it.copy(read = true) else it }
                    }
                }) { Text("Mark read") }
            }
        }
    }
}

@Composable
private fun PhotoPair(arrived: String?, left: String?) {
    if (arrived.isNullOrBlank() && left.isNullOrBlank()) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!arrived.isNullOrBlank()) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Arrived", style = MaterialTheme.typography.labelLarge)
                RemoteImage(arrived, Modifier.fillMaxWidth().height(140.dp))
            }
        }
        if (!left.isNullOrBlank()) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Left", style = MaterialTheme.typography.labelLarge)
                RemoteImage(left, Modifier.fillMaxWidth().height(140.dp))
            }
        }
    }
}

@Composable
private fun ParentAttendance(padding: androidx.compose.foundation.layout.PaddingValues, onBack: () -> Unit) {
    val app = LocalApp.current
    Load(key = "parent-attendance", loader = { app.repo.myAttendance() }) { items, _ ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Attendance", style = MaterialTheme.typography.headlineMedium)
            Text("Daily updates shared with parents. Check-in and check-out use a live photo and the phone's location.")
            if (items.isEmpty()) Text("Photos appear here after care has started.")
            items.forEach { att ->
                SoftCard {
                    Text(att.workDate, style = MaterialTheme.typography.titleMedium)
                    Text(att.employeeName)
                    Text("In ${att.checkInAt?.clock() ?: "—"} · Out ${att.checkOutAt?.clock() ?: "—"}")
                    StatusChip(att.status)
                    PhotoPair(att.checkInPhotoUrl, att.checkOutPhotoUrl)
                }
            }
            TextButton(onClick = onBack) { Text("Back") }
        }
    }
}

@Composable
private fun ParentPayments(padding: androidx.compose.foundation.layout.PaddingValues, onBack: () -> Unit) {
    val app = LocalApp.current
    Load(key = "parent-payments", loader = { app.repo.myInvoices() to app.repo.myPayments() }) { pair, _ ->
        val (invoices, payments) = pair
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Payments", style = MaterialTheme.typography.headlineMedium)
            Text("You pay JOJO. JOJO pays the caregiver. You do not need to pay the caregiver separately.")
            Text("Invoices", style = MaterialTheme.typography.titleMedium)
            if (invoices.isEmpty()) Text("No invoice yet.")
            invoices.forEach { invoice ->
                SoftCard {
                    Text(invoice.description.ifBlank { "Care invoice" }, style = MaterialTheme.typography.titleMedium)
                    Text("${money(invoice.paidPaise)} paid of ${money(invoice.amountPaise)}")
                    if (invoice.dueDate.isNotBlank()) Text("Due ${invoice.dueDate}")
                    StatusChip(invoice.status)
                }
            }
            Text("Payment History", style = MaterialTheme.typography.titleMedium)
            if (payments.isEmpty()) Text("No payment recorded yet.")
            payments.forEach { payment ->
                SoftCard {
                    Text(money(payment.amountPaise), style = MaterialTheme.typography.titleMedium)
                    Text("${friendlyMethod(payment.method)} · ${payment.receivedAt.stamp()}")
                    if (payment.note.isNotBlank()) Text(payment.note)
                }
            }
            TextButton(onClick = onBack) { Text("Back") }
        }
    }
}

@Composable
private fun ClientAccount(padding: androidx.compose.foundation.layout.PaddingValues, onPayments: () -> Unit, onAttendance: () -> Unit) {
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
            Text("Profile", style = MaterialTheme.typography.headlineMedium)
            Text(session?.name ?: "Your details", style = MaterialTheme.typography.titleLarge)
            Text("Your details", style = MaterialTheme.typography.titleMedium)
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onAttendance, modifier = Modifier.weight(1f)) { Text("Attendance") }
                OutlinedButton(onClick = onPayments, modifier = Modifier.weight(1f)) { Text("Payments") }
            }
            Text("Invoices", style = MaterialTheme.typography.titleMedium)
            if (data.invoices.isEmpty()) Text("No invoice yet. You pay JOJO, and JOJO pays the caregiver.")
            data.invoices.forEach { Text("${it.description}\n${money(it.paidPaise)} paid of ${money(it.amountPaise)} · ${friendlyStatus(it.status)}") }
            Text("Recent visits", style = MaterialTheme.typography.titleMedium)
            data.recentAttendance.take(5).forEach { Text("${it.workDate} · ${friendlyStatus(it.status)} · in ${it.checkInAt?.stamp() ?: "—"}") }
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

private data class PublicCare(val title: String, val subtitle: String)

private val PublicCareCards = listOf(
    PublicCare("Daily Japa Care", "रोजची बाळंतपण सेवा · 1–1.5 hrs daily home visit"),
    PublicCare("Full Day Japa Care", "दिवसभराची बाळंतपण सेवा · 8–10 hrs/day"),
    PublicCare("Japa Nanny", "बाळंतपण सेविका · 24-hour care"),
    PublicCare("24hrs Nanny", "Live-in - 24x7 care"),
    PublicCare("Day Nanny", "6-12hrs/day"),
    PublicCare("Instant Nanny", "On Demand support"),
    PublicCare("Governess", "Engagement expert | English Speaking"),
)

private val ParentFaq = listOf(
    "How does Jojo work?" to "Tell us the kind of care you need. We share caregiver profiles, you speak with the person you like on a video call, and care starts at home only after you confirm.",
    "How do I choose the right caregiver for my family?" to "Start with the service that matches your days and nights. On the video call, ask how they handle feeding, sleep, and hygiene. Choose the person you would be comfortable leaving your baby with. If none feel right, we share other profiles.",
    "Are Jojo caregivers verified?" to "We check identity and background before a caregiver is introduced to a family, and we train them for newborn care and for looking after a new mother. We are a new local service. We will tell you what has been checked.",
    "Can I speak to a caregiver before selecting her?" to "Yes. A video call is part of hiring, before you decide.",
    "Can I reject a caregiver if I don't feel comfortable?" to "Yes. You do not have to hire someone after the call. Tell us what did not feel right and we will share other profiles.",
    "What happens after I select a caregiver?" to "We confirm the start date, the hours, and what the caregiver will help with. You will know who is coming and when. Care begins only after that confirmation.",
    "What happens if my caregiver doesn't work out?" to "Tell us. We will follow up ourselves and, when the caregiver cannot continue, help arrange a replacement. We are a small new team, and that follow-up stays with us.",
    "How does pricing work?" to "Each service has its own rate. What you pay depends on the hours and the kind of care. We confirm the amount before you hire, and we do not add a fee afterwards that we did not tell you about. You pay JOJO. JOJO pays the caregiver.",
)

@Composable
fun ParentMarketing(onHire: () -> Unit) {
    Text("Choose your Care", style = MaterialTheme.typography.headlineMedium)
    Text("The price is shown before you confirm.")
    PublicCareCards.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { card ->
                PublicCareTile(card, Modifier.weight(1f).fillMaxHeight(), onHire)
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    GovernessPitch(null, onHire)
    HireWithConfidence()
    ParentHirePath()
    ParentFaqs()
}

private val HomeInk = Color(0xFF1A0A66)
private val HomeLilac = Color(0xFF886FCE)
private val HomePrice = Color(0xFF2E9E3F)
private val HomeCream = Color(0xFFFCEEE1)
private val HomeCardShadow = Color(0x2608005F)

private fun homeTitle(service: ServiceDto) = when (service.id) {
    "svc-japa-daily" -> "Daily Japa Care"
    "svc-japa-full" -> "Full Day Japa Care"
    "svc-japa" -> "Japa Nanny"
    "svc-live-in" -> "Full day Nanny"
    "svc-day" -> "Day time Nanny"
    "svc-instant" -> "Instant Nanny"
    "svc-governess" -> "Governess"
    else -> service.name
}

private fun homeCaption(service: ServiceDto) = when (service.id) {
    "svc-day" -> "8-12 hrs/day"
    "svc-live-in" -> "24/7 live-in at home"
    "svc-instant" -> "on demand • fast"
    "svc-japa" -> "Post birth care"
    "svc-governess" -> "Engagement expert • English Speaking"
    else -> careSubtitle(service)
}

private fun homeGlyphName(service: ServiceDto) = when (service.id) {
    "svc-live-in" -> "24hrs Nanny"
    "svc-day" -> "Day Nanny"
    "svc-instant" -> "Instant Nanny"
    "svc-japa", "svc-japa-daily", "svc-japa-full" -> "Japa Nanny"
    else -> service.name
}

private fun homeArt(service: ServiceDto): Int? = when (service.id) {
    "svc-japa", "svc-japa-daily", "svc-japa-full" -> R.drawable.jojo_japa
    "svc-live-in" -> R.drawable.jojo_24hrs
    "svc-day" -> R.drawable.jojo_day
    "svc-instant" -> R.drawable.jojo_instant
    "svc-governess" -> R.drawable.jojo_governess
    else -> null
}

@Composable
fun JojoCityHero() {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Hire a trusted nanny in Chhatrapati Sambhajinagar", style = MaterialTheme.typography.headlineMedium)
        Text("Where Motherhood Meets Tender Care", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
        TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+917972962917"))) }) {
            Text("📞  Call us now  +91 7972962917")
        }
        Image(
            painterResource(R.drawable.jojo_hero),
            contentDescription = "A Jojo caregiver sitting with a baby",
            modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(24.dp)),
            contentScale = ContentScale.Crop,
        )
    }
}

private fun Modifier.bleedHorizontal(amount: Dp): Modifier = layout { measurable, constraints ->
    val extra = amount.roundToPx()
    val widened = if (constraints.hasBoundedWidth) constraints.maxWidth + extra * 2 else constraints.maxWidth
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = widened))
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
    layout(width, placeable.height) {
        placeable.placeRelative(-extra, 0)
    }
}

@Composable
private fun HomeCareBoard(services: List<ServiceDto>, onOpen: (ServiceDto) -> Unit) {
    val featuredIds = listOf("svc-day", "svc-live-in", "svc-instant", "svc-japa")
    val byId = services.associateBy { it.id }
    val featured = featuredIds.mapNotNull { byId[it] }
    val governess = byId["svc-governess"]
    val extras = services.filter { it.id !in featuredIds && it.id != "svc-governess" }
    Column(Modifier.fillMaxWidth().bleedHorizontal(16.dp)) {
        Column(Modifier.fillMaxWidth().background(HomeCream).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose your Nanny", color = HomeInk, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
            HomeCareRows(featured + extras + listOfNotNull(governess), onOpen)
        }
        governess?.let { service -> HomeGovernessBand(priceLine(service)) { onOpen(service) } }
    }
}

@Composable
private fun HomeCareRows(services: List<ServiceDto>, onOpen: (ServiceDto) -> Unit) {
    services.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { service ->
                HomeRectCard(service, Modifier.weight(1f).fillMaxHeight()) { onOpen(service) }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun HomeRectCard(service: ServiceDto, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .shadow(4.dp, shape)
            .clip(shape)
            .border(1.dp, Color(0xFFF0E6EA), shape)
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (service.id == "svc-governess") {
            Text(
                "👑  Premium",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF5B2BE0)).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        CareGlyph(homeGlyphName(service), Modifier.size(64.dp))
        Spacer(Modifier.height(6.dp))
        Text(homeTitle(service), color = HomeInk, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(homeCaption(service), color = Color(0xFF8A7A82), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        priceLine(service)?.let { Text(it, color = HomeInk, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1) }
    }
}

@Composable
private fun HomeGovernessCard(service: ServiceDto, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 132.dp)
            .clip(shape)
            .border(1.dp, Color(0xFFF0E6EA), shape)
            .background(Color.White)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(start = 16.dp, top = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "👑  Premium",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF5B2BE0)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Text("Governess", color = HomeInk, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            Text(homeCaption(service), color = Color(0xFF8A7A82), fontSize = 13.sp)
            priceLine(service)?.let { Text(it, color = HomeInk, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
        }
        Image(
            painterResource(R.drawable.jojo_hero),
            contentDescription = "Governess with a baby",
            modifier = Modifier.width(132.dp).height(132.dp),
            contentScale = ContentScale.Crop,
            alignment = Alignment.Center,
        )
    }
}

@Composable
private fun HomeServicePhoto(service: ServiceDto, modifier: Modifier) {
    val art = homeArt(service)
    if (art == null) {
        CareGlyph(homeTitle(service), modifier)
    } else {
        Image(painterResource(art), contentDescription = null, modifier = modifier, contentScale = ContentScale.Fit)
    }
}

@Composable
private fun HomeGovernessBand(price: String?, onHire: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .background(Color(0xFF2E0F9E))
            .padding(top = 28.dp, start = 12.dp, end = 12.dp, bottom = 16.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF280781)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("GOVERNESS", color = Color(0xFFFADD55), fontWeight = FontWeight.ExtraBold, fontSize = 28.sp)
            Text("Premium Educated Nanny", color = Color.White, fontWeight = FontWeight.Medium)
            if (!price.isNullOrBlank()) Text(price, color = HomePrice, fontWeight = FontWeight.ExtraBold)
            Text(
                "What they do?",
                color = HomeInk,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFFFADD55))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
            Image(painterResource(R.drawable.jojo_governess), contentDescription = null, modifier = Modifier.size(96.dp), contentScale = ContentScale.Fit)
            Text("🗣️  English Speaking Professional", color = Color.White, fontWeight = FontWeight.Bold)
            Text("🎨  Screen-free Engagement Expert", color = Color.White)
            Text("✈️  Travels with the Family", color = Color.White)
            Button(onClick = onHire, modifier = Modifier.fillMaxWidth()) { Text("Hire a nanny") }
        }
    }
}

@Composable
private fun PublicCareTile(card: PublicCare, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val art = when {
        card.title.contains("Japa", ignoreCase = true) -> R.drawable.jojo_japa
        card.title.contains("24", ignoreCase = true) -> R.drawable.jojo_24hrs
        card.title.contains("Instant", ignoreCase = true) -> R.drawable.jojo_instant
        card.title.contains("Day", ignoreCase = true) -> R.drawable.jojo_day
        card.title.contains("Governess", ignoreCase = true) -> R.drawable.jojo_governess
        else -> null
    }
    Column(
        modifier
            .shadow(4.dp, shape)
            .clip(shape)
            .border(1.dp, Color(0xFFF0E6EA), shape)
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (card.title == "Governess") {
            Text(
                "👑  Premium",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF5B2BE0)).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        if (art == null) CareGlyph(card.title, Modifier.size(64.dp))
        else Image(painterResource(art), contentDescription = null, modifier = Modifier.size(64.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.height(6.dp))
        Text(card.title, color = HomeInk, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(card.subtitle, color = Color(0xFF8A7A82), fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CareChoiceCard(title: String, subtitle: String, price: String?, premium: Boolean, onClick: () -> Unit) {
    SoftCard(lifted = true, onClick = onClick) {
        if (premium) PremiumChip()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(subtitle, color = MaterialTheme.colorScheme.primary)
                if (!price.isNullOrBlank()) Text(price, color = PriceGreen, style = MaterialTheme.typography.titleMedium)
            }
            val art = when {
                title.contains("Japa", ignoreCase = true) -> R.drawable.jojo_japa
                title.contains("24", ignoreCase = true) -> R.drawable.jojo_24hrs
                title.contains("Instant", ignoreCase = true) -> R.drawable.jojo_instant
                title.contains("Day", ignoreCase = true) -> R.drawable.jojo_day
                title.contains("Governess", ignoreCase = true) -> R.drawable.jojo_governess
                else -> null
            }
            if (art == null) CareGlyph(title, Modifier.size(72.dp))
            else Image(painterResource(art), contentDescription = null, modifier = Modifier.size(72.dp), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
private fun GovernessPitch(price: String?, onHire: () -> Unit) {
    SoftCard(lifted = true) {
        PremiumChip()
        Text("Governess", style = MaterialTheme.typography.headlineSmall)
        Text("Premium Educated Nanny", style = MaterialTheme.typography.titleLarge)
        Text("Engagement expert | English Speaking", color = MaterialTheme.colorScheme.primary)
        if (!price.isNullOrBlank()) Text(price, color = PriceGreen, style = MaterialTheme.typography.titleMedium)
        Text("What they do?", style = MaterialTheme.typography.titleMedium)
        GovernessMarks()
        Text("🗣️  English Speaking Professional")
        Text("🎨  Screen-free Engagement Expert")
        Text("✈️  Travels with the Family")
        Button(onClick = onHire, modifier = Modifier.fillMaxWidth()) { Text("Hire a nanny") }
    }
}

@Composable
private fun HireWithConfidence() {
    Text("Everything you need", style = MaterialTheme.typography.headlineSmall)
    Text("to hire with Confidence", style = MaterialTheme.typography.headlineSmall)
    Text("Every Jojo caregiver is background verified, professionally trained, and backed by dedicated support, so you can hire with confidence.")
    listOf("Background Verified", "Dedicated Support", "Replacement Support", "Professionally Trained").forEach { item ->
        SoftCard { Text(item, style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
fun ParentHirePath() {
    HowItWorks()
}

@Composable
private fun ParentFaqs() {
    var open by remember { mutableStateOf(0) }
    Text("Frequently Asked Questions", style = MaterialTheme.typography.headlineSmall)
    ParentFaq.forEachIndexed { index, (question, answer) ->
        SoftCard(onClick = { open = if (open == index) -1 else index }) {
            Text(question, style = MaterialTheme.typography.titleMedium)
            if (open == index) Text(answer)
        }
    }
}

@Composable
private fun LivingWithYou() {
    Text("She stays in your home", style = MaterialTheme.typography.titleMedium)
    Text("Live-in care covers the day and the night. Rest, meals, and a weekly break are agreed before she starts.")
}

@Composable
private fun ContractBrief() {
    Text("Before you send the request", style = MaterialTheme.typography.titleMedium)
    Text("You pay JOJO. JOJO pays the caregiver. Profiles come next, and care starts only after you have talked and confirmed.")
}

private fun careSubtitle(service: ServiceDto) = when (service.id) {
    "svc-japa-daily" -> "रोजची बाळंतपण सेवा · 1–1.5 hrs"
    "svc-japa-full" -> "दिवसभराची बाळंतपण सेवा · 8–10 hrs/day"
    "svc-japa" -> "बाळंतपण सेविका · 24-hour care"
    "svc-live-in" -> "Live-in - 24x7 care"
    "svc-day" -> "6-12hrs/day"
    "svc-instant" -> "On Demand support"
    "svc-governess" -> "Engagement expert | English Speaking"
    else -> service.durationLabel
}

private fun careTagline(service: ServiceDto): String? = when (service.id) {
    "svc-live-in" -> "Day and night with your child"
    "svc-day" -> "Make the day safe and fun"
    "svc-instant" -> "Premium childcare at your doorstep"
    "svc-japa" -> "Expert hands to raise your baby"
    "svc-governess" -> "Leave your kid in best hands"
    else -> null
}

private fun livesIn(service: ServiceDto) = service.id == "svc-live-in" || service.id == "svc-japa"

private fun priceLine(service: ServiceDto): String? {
    val plan = service.plans.filter { it.active }.minByOrNull { it.pricePaise } ?: return null
    val amount = carePrice(plan.pricePaise, plan.billingUnit)
    return if (service.id == "svc-governess") "Starts $amount" else amount
}
