package `in`.jojocare.app.ui

import android.content.Intent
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
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Today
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.jojocare.app.data.EmployeeSelfUpdate
import `in`.jojocare.app.data.LeaveWrite
import `in`.jojocare.app.data.ScheduleItem
import `in`.jojocare.app.util.clock
import `in`.jojocare.app.util.money
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeeApp() {
    var tab by remember { mutableStateOf("today") }
    var capture by remember { mutableStateOf<Triple<ScheduleItem, String, Boolean>?>(null) }
    BackHandler(capture != null || tab != "today") {
        if (capture != null) capture = null else tab = "today"
    }
    if (capture != null) {
        CaptureScreen(capture!!.first, capture!!.second, capture!!.third) { capture = null }
        return
    }
    Scaffold(bottomBar = {
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            listOf(
                Triple("today", Icons.Outlined.Today, "Today"),
                Triple("schedule", Icons.Outlined.CalendarMonth, "Schedule"),
                Triple("salary", Icons.Outlined.Payments, "Pay"),
                Triple("help", Icons.Outlined.SupportAgent, "Help"),
                Triple("account", Icons.Outlined.AccountCircle, "Account"),
            ).forEach { (id, icon, label) ->
                NavigationBarItem(selected = tab == id, onClick = { tab = id }, icon = { Icon(icon, null) }, label = { Text(label) })
            }
        }
    }) { padding ->
        when (tab) {
            "schedule" -> SchedulePane(padding)
            "salary" -> SalaryPane(padding)
            "help" -> SupportPane(padding, parent = false)
            "account" -> EmployeeAccount(padding)
            else -> TodayPane(padding) { item, mode, consented -> capture = Triple(item, mode, consented) }
        }
    }
}

@Composable
private fun TodayPane(padding: androidx.compose.foundation.layout.PaddingValues, onCapture: (ScheduleItem, String, Boolean) -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    Load(key = "today", loader = { app.repo.employeeDashboard() }) { data, _ ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            JojoLogo(compact = true)
            Text("Today", style = MaterialTheme.typography.headlineMedium)
            Text(data.profile.fullName)
            Text("Check in and out with a live photo and this phone's location. The family pays JOJO, and JOJO pays you from these visits.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!data.monitoringConsented) Text("Screen-time monitoring is off. You can still check in. Turn it on from Account if you agree to the policy.")
            if (data.today.isEmpty()) Text("No family is assigned for today.")
            data.today.forEach { item ->
                SoftCard {
                    Text(item.clientName, style = MaterialTheme.typography.titleLarge)
                    Text(item.serviceName)
                    Text("${item.shiftStart}–${item.shiftEnd}")
                    Text(listOf(item.address, item.city).filter { it.isNotBlank() }.joinToString(", "))
                    item.phone?.let { Text(it) }
                    val att = item.attendance
                    if (att != null) {
                        Text("In ${att.checkInAt?.clock() ?: "—"} · Out ${att.checkOutAt?.clock() ?: "—"}")
                        StatusChip(att.status)
                    }
                    if (item.latitude != null && item.longitude != null) {
                        OutlinedButton(onClick = { openMaps(context, item.latitude, item.longitude, item.clientName) }) { Text("Navigate") }
                    }
                    if (att?.checkInAt == null) {
                        Button(onClick = { onCapture(item, "CHECK_IN", data.monitoringConsented) }, modifier = Modifier.fillMaxWidth()) { Text("Check in") }
                    } else if (att.checkOutAt == null) {
                        Button(onClick = { onCapture(item, "CHECK_OUT", data.monitoringConsented) }, modifier = Modifier.fillMaxWidth()) { Text("Check out") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SchedulePane(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    val today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"))
    Load(key = "schedule", loader = { app.repo.schedule(today.toString(), today.plusDays(6).toString()) }) { items, _ ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Schedule", style = MaterialTheme.typography.headlineMedium)
            Text("The next 7 days.")
            if (items.isEmpty()) Text("No assignments in this week.")
            items.forEach { item ->
                SoftCard {
                    Text(item.workDate.ifBlank { item.startDate }, style = MaterialTheme.typography.titleMedium)
                    Text("${item.clientName} · ${item.serviceName}")
                    Text("${item.shiftStart}–${item.shiftEnd}")
                    item.attendance?.let { StatusChip(it.status) }
                }
            }
        }
    }
}

@Composable
private fun SalaryPane(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Load(key = "salary", loader = { app.repo.salary() }) { data, _ ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Pay", style = MaterialTheme.typography.headlineMedium)
            Text("Families pay JOJO. JOJO pays you. You do not collect salary at the home. An admin records any advance, and it is taken off what JOJO pays you.")
            Text("${data.policy.name} · ${friendlyPay(data.policy.salaryType)}")
            data.currentEstimate?.let {
                SoftCard {
                    Text("This month, before approval", style = MaterialTheme.typography.titleMedium)
                    Text(money(it.netPaise), style = MaterialTheme.typography.headlineMedium)
                    Text("${it.approvedFullDays} full days, ${it.approvedHalfDays} partial days")
                    if (it.advancePaise > 0) Text("Advance counted: ${money(it.advancePaise)}")
                    Text("Incomplete shifts are not included.")
                }
            }
            Text("Advances recorded by admin", style = MaterialTheme.typography.titleMedium)
            val advances = data.adjustments.filter { it.kind == "ADVANCE" }
            if (advances.isEmpty()) Text("No advance recorded.")
            advances.forEach { item ->
                Text("${item.month}/${item.year} · ${money(item.amountPaise)}${if (item.note.isNotBlank()) " · ${item.note}" else ""}")
            }
            val other = data.adjustments.filter { it.kind != "ADVANCE" }
            if (other.isNotEmpty()) {
                Text("Other adjustments", style = MaterialTheme.typography.titleMedium)
                other.forEach { item -> Text("${friendlyPay(item.kind)} · ${money(item.amountPaise)}") }
            }
            Text("Approved slips", style = MaterialTheme.typography.titleMedium)
            if (data.slips.isEmpty()) Text("No approved slip yet.")
            data.slips.forEach { slip ->
                SoftCard {
                    Text("${slip.month}/${slip.year} · ${money(slip.netPaise)}")
                    if (slip.advancePaise > 0) Text("Advance ${money(slip.advancePaise)}")
                    Button(onClick = { scope.launch { runCatching { shareBytes(context, "jojo-slip.pdf", app.repo.slipPdf(slip.id, false), "application/pdf") } } }) { Text("Salary slip") }
                }
            }
        }
    }
}

@Composable
private fun EmployeeAccount(padding: androidx.compose.foundation.layout.PaddingValues) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Load(key = "me", loader = { app.repo.employeeDashboard() }) { data, refresh ->
        var address by remember(data.profile.id) { mutableStateOf(data.profile.address) }
        var emergency by remember(data.profile.id) { mutableStateOf(data.profile.emergencyContact) }
        var message by remember { mutableStateOf("") }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(data.profile.fullName, style = MaterialTheme.typography.headlineMedium)
            Text(data.profile.employeeCode)
            Info("Mobile", data.profile.phone)
            Info("Designation", data.profile.designation)
            StatusChip(data.profile.verificationStatus)
            Field("Address", address, { address = it })
            Field("Emergency contact", emergency, { emergency = it })
            Button(onClick = {
                scope.launch {
                    try {
                        app.repo.updateEmployeeSelf(EmployeeSelfUpdate(address, emergency))
                        message = "Saved."
                    } catch (e: Exception) {
                        message = e.message ?: "Could not save"
                    }
                }
            }) { Text("Save") }
            LeaveForm()
            MonitoringPane(data.monitoringConsented) { refresh() }
            TextButton(onClick = {
                context.stopService(Intent(context, `in`.jojocare.app.ShiftSessionService::class.java))
                scope.launch { runCatching { app.repo.logout() }; app.session.clear() }
            }) { Text("Sign out") }
            if (message.isNotBlank()) Text(message)
        }
    }
}

@Composable
private fun LeaveForm() {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var start by remember { mutableStateOf("") }
    var end by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("PAID") }
    var reason by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    Text("Leave", style = MaterialTheme.typography.titleMedium)
    Text("Ask before the dates. An admin approves the request.")
    Field("Start YYYY-MM-DD", start, { start = it })
    Field("End YYYY-MM-DD", end, { end = it })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("PAID" to "Paid", "UNPAID" to "Unpaid", "SICK" to "Sick").forEach { (code, label) ->
            TextButton(onClick = { type = code }) {
                Text(label, color = if (type == code) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Field("Reason", reason, { reason = it })
    OutlinedButton(onClick = {
        scope.launch {
            try {
                app.repo.requestLeave(LeaveWrite(start, end, type.trim().uppercase(), reason))
                message = "Leave request sent."
            } catch (e: Exception) {
                message = e.message ?: "Could not send leave"
            }
        }
    }) { Text("Request leave") }
    if (message.isNotBlank()) Text(message)
    Load(key = "leaves", loader = { app.repo.myLeaves() }) { items, _ ->
        items.forEach { Text("${it.startDate} to ${it.endDate} · ${friendlyLeave(it.type)} · ${friendlyStatus(it.status)}") }
    }
}

@Composable
private fun MonitoringPane(consented: Boolean, onChanged: () -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var policy by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("1.0") }
    var message by remember { mutableStateOf(if (consented) "You have accepted the current policy." else "Monitoring is off.") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Work session monitoring", style = MaterialTheme.typography.titleMedium)
        Text("This is optional, visible, and limited to your shift. JOJO CARE does not read messages or list your personal apps.")
        OutlinedButton(onClick = {
            scope.launch {
                try {
                    val text = app.repo.monitoringPolicy()
                    policy = text.body
                    version = text.version
                } catch (e: Exception) {
                    message = e.message ?: "Could not load the policy"
                }
            }
        }) { Text("Read the policy") }
        if (policy.isNotBlank()) Text(policy)
        Button(onClick = { scope.launch { message = app.repo.consent(true, version).message; onChanged() } }) { Text("I agree") }
        OutlinedButton(onClick = { scope.launch { message = app.repo.consent(false, version).message; onChanged() } }) { Text("I do not agree") }
        OutlinedButton(onClick = { context.startActivity(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text("Usage access settings") }
        Text("Usage access is optional. If you allow it, the phone totals screen-on time during the shift and sends only that number. App names are not saved.")
        if (message.isNotBlank()) Text(message)
    }
}
