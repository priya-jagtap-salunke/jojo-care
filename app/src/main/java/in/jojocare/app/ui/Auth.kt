package `in`.jojocare.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import `in`.jojocare.app.data.RegisterBody
import kotlinx.coroutines.launch

@Composable
fun AuthApp() {
    val app = LocalApp.current
    var screen by remember { mutableStateOf("landing") }
    BackHandler(screen != "landing") {
        screen = if (screen == "register" || screen == "reset") "client" else "landing"
    }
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
        else -> Landing(onAdmin = { screen = "admin" }, onClient = { screen = "client" }, onEmployee = { screen = "employee" })
    }
}

@Composable
private fun Landing(onAdmin: () -> Unit, onClient: () -> Unit, onEmployee: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        JojoLogo()
        JojoCityHero()
        Button(onClick = onClient, modifier = Modifier.fillMaxWidth()) { Text("Hire a nanny") }
        ParentMarketing(onHire = onClient)
        OutlinedButton(onClick = onEmployee, modifier = Modifier.fillMaxWidth()) { Text("I'm a caregiver") }
        TextButton(onClick = onAdmin) { Text("Admin") }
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
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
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
            focus.clearFocus()
            keyboard?.hide()
            busy = true
            error = ""
            val typedEmail = email.trim()
            val typedPassword = password
            app.scope.launch {
                try {
                    app.session.signIn(login(typedEmail, typedPassword))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.message?.takeIf { it.isNotBlank() } ?: "Sign in failed (${e.javaClass.simpleName})"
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
            error = ""
            val typedName = name.trim()
            val typedPhone = phone.trim()
            val typedEmail = email.trim()
            val typedPassword = password
            val typedAddress = address.trim()
            val typedCity = city.trim()
            val typedPin = pin.trim()
            app.scope.launch {
                try {
                    app.session.signIn(
                        app.repo.register(RegisterBody(typedName, typedPhone, typedEmail, typedPassword, typedAddress, typedCity, typedPin)),
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.message?.takeIf { it.isNotBlank() } ?: "Could not create the account"
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Create account") }
        TextButton(onClick = onBack) { Text("Back") }
    }
}

@Composable
private fun ResetScreen(onBack: () -> Unit) {
    val app = LocalApp.current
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
            app.scope.launch {
                try {
                    val sent = app.repo.requestReset(phone)
                    message = sent.devOtp?.let { "Development OTP: $it. $sent.message" } ?: sent.message
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = e.message?.takeIf { it.isNotBlank() } ?: "Could not send the OTP"
                }
            }
        }) { Text("Send OTP") }
        Field("OTP", code, { code = it })
        Button(onClick = {
            app.scope.launch {
                try {
                    token = app.repo.verifyReset(phone, code).resetToken
                    message = "OTP verified. Choose a new password."
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = e.message?.takeIf { it.isNotBlank() } ?: "OTP failed"
                }
            }
        }) { Text("Verify OTP") }
        Field("New password", password, { password = it })
        Button(onClick = {
            app.scope.launch {
                try {
                    message = app.repo.resetPassword(token, password).message
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = e.message?.takeIf { it.isNotBlank() } ?: "Could not reset the password"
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
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Caregiver sign in", style = MaterialTheme.typography.headlineMedium)
        Text("Use the mobile number an admin saved for you. The code expires in 5 minutes and cannot be reused.")
        Field("Mobile", phone, { phone = it })
        Button(onClick = {
            app.scope.launch {
                try {
                    val sent = app.repo.requestEmployeeOtp(phone)
                    message = sent.devOtp?.let { "Development OTP: $it" } ?: sent.message
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = e.message?.takeIf { it.isNotBlank() } ?: "Could not send the OTP"
                }
            }
        }) { Text("Send OTP") }
        Field("6-digit OTP", code, { code = it })
        Button(onClick = {
            app.scope.launch {
                try {
                    app.session.signIn(app.repo.verifyEmployeeOtp(phone, code))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = e.message?.takeIf { it.isNotBlank() } ?: "OTP failed"
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Sign in") }
        if (message.isNotBlank()) Text(message)
        TextButton(onClick = onBack) { Text("Back") }
    }
}

