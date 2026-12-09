package `in`.jojocare.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import `in`.jojocare.app.ShiftSessionService
import `in`.jojocare.app.WorkClock
import `in`.jojocare.app.data.ScheduleItem
import `in`.jojocare.app.data.SessionBody
import `in`.jojocare.app.util.awaitFuture
import `in`.jojocare.app.util.awaitTask
import `in`.jojocare.app.util.metersBetween
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun CaptureScreen(item: ScheduleItem, purpose: String, consented: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var agreed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Your live photo, GPS location, and the server time are stored for this shift and shared with the family and JOJO CARE admin.") }
    var location by remember { mutableStateOf<Location?>(null) }
    var showCamera by remember { mutableStateOf(false) }
    BackHandler(showCamera) { showCamera = false }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted[Manifest.permission.CAMERA] == true && granted[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            scope.launch {
                location = currentLocation(context)
                message = locationMessage(item, location)
            }
        } else message = "Camera and location permission are required for attendance."
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (purpose == "CHECK_IN") "Check in" else "Check out", style = MaterialTheme.typography.headlineMedium)
        Text("${item.clientName} · ${item.shiftStart}–${item.shiftEnd}")
        Text(message)
        RowAgree(agreed) { agreed = it }
        Button(onClick = {
            permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }, enabled = agreed) { Text("Allow camera and location") }
        location?.let { loc ->
            val distance = if (item.latitude != null && item.longitude != null) metersBetween(loc.latitude, loc.longitude, item.latitude, item.longitude).toInt() else null
            if (distance != null) Text("You are about ${distance}m from the saved home pin. Allowed radius: ${item.radiusMeters}m.")
            Button(onClick = { showCamera = true }, enabled = !loc.mocked() && (distance == null || distance <= item.radiusMeters)) { Text("Open camera") }
        }
        if (showCamera && location != null) {
            CameraPane { bytes ->
                scope.launch {
                    try {
                        val loc = location ?: return@launch
                        if (loc.mocked()) {
                            message = "Mock location was detected. Attendance was not sent."
                            return@launch
                        }
                        val challenge = app.repo.challenge(purpose)
                        val fields = mapOf(
                            "clientId" to item.clientId,
                            "latitude" to loc.latitude.toString(),
                            "longitude" to loc.longitude.toString(),
                            "accuracy" to loc.accuracy.toString(),
                            "isMock" to loc.mocked().toString(),
                            "nonce" to challenge.nonce,
                            "deviceTime" to System.currentTimeMillis().toString(),
                            "captureSource" to "camera",
                        )
                        val path = if (purpose == "CHECK_IN") "/api/v1/employee/attendance/check-in" else "/api/v1/employee/attendance/check-out"
                        val saved = app.repo.check(path, fields, bytes)
                        if (purpose == "CHECK_IN" && consented) {
                            runCatching { context.startForegroundService(Intent(context, ShiftSessionService::class.java)) }
                        }
                        if (purpose == "CHECK_OUT") {
                            val started = WorkClock.startedAt.takeIf { it > 0 } ?: (System.currentTimeMillis() - 60_000)
                            val ended = System.currentTimeMillis()
                            context.stopService(Intent(context, ShiftSessionService::class.java))
                            if (consented) {
                                runCatching {
                                    app.repo.workSession(
                                        SessionBody(started, ended, WorkClock.jojoSeconds(), deviceActiveSeconds(context, started, ended), LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()),
                                    )
                                }
                            }
                            WorkClock.startedAt = 0
                        }
                        message = "Saved. ${friendlyStatus(saved.status)}. A shift is complete only after both photos are accepted."
                        showCamera = false
                    } catch (e: Exception) {
                        message = e.message ?: "Upload failed"
                    }
                }
            }
        }
        TextButton(onClick = onDone) { Text("Close") }
    }
}

@Composable
private fun RowAgree(value: Boolean, onChange: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row {
        Checkbox(checked = value, onCheckedChange = onChange)
        Text("I understand this photo and location will be shared with my assigned family and JOJO CARE administrators.")
    }
}

@Composable
private fun CameraPane(onPhoto: (ByteArray) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val capture = remember { ImageCapture.Builder().build() }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val provider = ProcessCameraProvider.getInstance(context).awaitFuture(context)
        provider.unbindAll()
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val bound = listOf(CameraSelector.DEFAULT_FRONT_CAMERA, CameraSelector.DEFAULT_BACK_CAMERA).any { selector ->
            runCatching { provider.bindToLifecycle(lifecycleOwner, selector, preview, capture) }.isSuccess
        }
        if (!bound) error = "No camera is available."
    }
    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxWidth().height(360.dp))
    Button(onClick = {
        capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val buffer = image.planes[0].buffer
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                image.close()
                onPhoto(bytes)
            }
            override fun onError(exception: ImageCaptureException) {
                error = exception.message ?: "Could not take the photo"
            }
        })
    }, modifier = Modifier.fillMaxWidth()) { Text("Take photo and upload") }
}

@SuppressLint("MissingPermission")
private suspend fun currentLocation(context: android.content.Context): Location? {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
    return LocationServices.getFusedLocationProviderClient(context)
        .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
        .awaitTask()
}

private fun locationMessage(item: ScheduleItem, location: Location?): String {
    if (location == null) return "Location is unavailable. Turn on GPS and try again."
    if (location.mocked()) return "Mock location was detected. Attendance cannot be submitted from a fake GPS location."
    if (item.latitude == null || item.longitude == null) return "This home does not have a map pin yet. Ask an admin to save it."
    return "GPS accuracy ${location.accuracy.toInt()}m. The server will reject the photo if you are outside the home radius."
}

private fun Location.mocked(): Boolean = if (Build.VERSION.SDK_INT >= 31) isMock else isFromMockProvider

private fun deviceActiveSeconds(context: android.content.Context, start: Long, end: Long): Int {
    val ops = context.getSystemService(AppOpsManager::class.java)
    val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
    if (mode != AppOpsManager.MODE_ALLOWED) return 0
    val stats = context.getSystemService(UsageStatsManager::class.java)
        ?.queryUsageStats(UsageStatsManager.INTERVAL_BEST, start, end)
        ?: return 0
    return (stats.sumOf { it.totalTimeInForeground } / 1000L).toInt().coerceAtLeast(0)
}
