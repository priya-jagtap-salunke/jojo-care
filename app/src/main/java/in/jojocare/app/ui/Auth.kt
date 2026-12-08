package `in`.jojocare.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import `in`.jojocare.app.data.RegisterBody
import kotlinx.coroutines.launch

@Composable
fun AuthApp() {
    val app = LocalApp.current
    var screen by remember { mutableStateOf("landing") }
    when (screen) {
        "admin" -> PasswordLogin("Admin sign in", "Work email", onBack = { screen = "landing" }) { email, password ->
            app.repo.adminLogin(email, password)
        }
        "client" -> PasswordLogin("Parent sign in", "Email", onBack = { screen = "landing" }, extra = {
            TextButton(onClick = { screen = "register" }) { Text("Create a parent account") }
            TextButton(onClick = { screen = "reset" }) { Text("Forgot password") }
        }) { email, password -> app.repo.clientLogin(email, password) }
        "register" -> RegisterScreen(onBack = { screen = "client" })
        "reset" -> ResetScreen(onBack = { screen = "client" })
        "employee" -> EmployeeOtp(onBack = { screen = "landing" })
        "server" -> ServerScreen(onBack = { screen = "landing" })
        else -> Landing(onAdmin = { screen = "admin" }, onClient = { screen = "client" }, onEmployee = { screen = "employee" }, onServer = { screen = "server" })
    }
}

@Composable
private fun Landing(onAdmin: () -> Unit, onClient: () -> Unit, onEmployee: () -> Unit, onServer: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        JojoLogo()
        Text("Hire care with confidence", style = MaterialTheme.typography.headlineMedium)
        Text("Choose a service, review caregiver profiles, talk before you decide, then care starts at home. JOJO tracks attendance and pays the caregiver, so the family does not have to.")
        Text("Verified caregivers  ·  Trained for the role  ·  Backup if someone cannot come")
        Spacer(Modifier.height(4.dp))
        listOf(
            "1" to "Choose a service" to "Day, live-in, instant visit, japa, or governess.",
            "2" to "Review profiles" to "We share caregivers who match your home and hours.",
            "3" to "Talk first" to "Speak with the person before anyone starts.",
            "4" to "Care starts" to "After you confirm, check-in, photos, and pay stay in the app.",
        ).forEach { (step, detail) ->
            SoftCard {
                Text("${step.first}   ${step.second}", style = MaterialTheme.typography.titleMedium)
                Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Button(onClick = onClient, modifier = Modifier.fillMaxWidth()) { Text("I'm a parent") }
        OutlinedButton(onClick = onEmployee, modifier = Modifier.fillMaxWidth()) { Text("I'm a caregiver") }
        TextButton(onClick = onAdmin) { Text("Admin") }
        TextButton(onClick = onServer) { Text("Server address") }
    }
}

@Composable
private fun PasswordLogin(
    title: String,
    emailLabel: String,
    onBack: () -> Unit,
    extra: @Composable () -> Unit = {},
    login: suspend (String, String) -> `in`.jojocare.app.data.AuthResponse,
) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Field(emailLabel, email, { email = it })
        Field("Password", password, { password = it })
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Button(onClick = {
            busy = true
            error = ""
            scope.launch {
                try {
                    app.session.signIn(login(email.trim(), password))
                } catch (e: Exception) {
                    error = e.message ?: "Sign in failed"
                } finally {
                    busy = false
                }
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Signing in" else "Sign in") }
        extra()
        TextButton(onClick = onBack) { Text("Back") }
    }
}

@Composable
private fun RegisterScreen(onBack: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("Chhatrapati Sambhajinagar") }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Create a parent account", style = MaterialTheme.typography.headlineMedium)
        Field("Full name", name, { name = it })
        Field("Mobile", phone, { phone = it })
        Field("Email", email, { email = it })
        Field("Password", password, { password = it })
        Field("Address", address, { address = it })
        Field("City", city, { city = it })
        Field("PIN code", pin, { pin = it })
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Button(onClick = {
            scope.launch {
                try {
                    app.session.signIn(app.repo.register(RegisterBody(name, phone, email, password, address, city, pin)))
                } catch (e: Exception) {
                    error = e.message ?: "Could not create the account"
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Create account") }
        TextButton(onClick = onBack) { Text("Back") }
    }
}

@Composable
private fun ResetScreen(onBack: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Reset password", style = MaterialTheme.typography.headlineMedium)
        Text("We send a one-time code to the mobile number on the parent account. It expires in 5 minutes.")
        Field("Mobile", phone, { phone = it })
        Button(onClick = {
            scope.launch {
                try {
                    val sent = app.repo.requestReset(phone)
                    message = sent.devOtp?.let { "Development OTP: $it. $sent.message" } ?: sent.message
                } catch (e: Exception) {
                    message = e.message ?: "Could not send the OTP"
                }
            }
        }) { Text("Send OTP") }
        Field("OTP", code, { code = it })
        Button(onClick = {
            scope.launch {
                try {
                    token = app.repo.verifyReset(phone, code).resetToken
                    message = "OTP verified. Choose a new password."
                } catch (e: Exception) {
                    message = e.message ?: "OTP failed"
                }
            }
        }) { Text("Verify OTP") }
        Field("New password", password, { password = it })
        Button(onClick = {
            scope.launch {
                try {
                    message = app.repo.resetPassword(token, password).message
                } catch (e: Exception) {
                    message = e.message ?: "Could not reset the password"
                }
            }
        }, enabled = token.isNotBlank()) { Text("Save password") }
        if (message.isNotBlank()) Text(message)
        TextButton(onClick = onBack) { Text("Back") }
    }
}

@Composable
private fun EmployeeOtp(onBack: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Caregiver sign in", style = MaterialTheme.typography.headlineMedium)
        Text("Use the mobile number an admin saved for you. The code expires in 5 minutes and cannot be reused.")
        Field("Mobile", phone, { phone = it })
        Button(onClick = {
            scope.launch {
                try {
                    val sent = app.repo.requestEmployeeOtp(phone)
                    message = sent.devOtp?.let { "Development OTP: $it" } ?: sent.message
                } catch (e: Exception) {
                    message = e.message ?: "Could not send the OTP"
                }
            }
        }) { Text("Send OTP") }
        Field("6-digit OTP", code, { code = it })
        Button(onClick = {
            scope.launch {
                try {
                    app.session.signIn(app.repo.verifyEmployeeOtp(phone, code))
                } catch (e: Exception) {
                    message = e.message ?: "OTP failed"
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Sign in") }
        if (message.isNotBlank()) Text(message)
        TextButton(onClick = onBack) { Text("Back") }
    }
}

@Composable
private fun ServerScreen(onBack: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(app.session.baseUrl.value) }
    var message by remember { mutableStateOf("Emulator default is http://10.0.2.2:8080. On a phone, use your computer's LAN address, for example http://192.168.1.20:8080.") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Server", style = MaterialTheme.typography.headlineMedium)
        Field("API address", url, { url = it })
        Button(onClick = {
            scope.launch {
                app.session.setBaseUrl(url)
                message = try {
                    app.repo.health()
                    "Connected to JOJO CARE."
                } catch (e: Exception) {
                    e.message ?: "The server did not respond."
                }
            }
        }) { Text("Save and test") }
        Text(message)
        TextButton(onClick = onBack) { Text("Back") }
    }
}
