package `in`.jojocare.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import `in`.jojocare.app.R
import java.io.File

@Composable
fun JojoLogo(modifier: Modifier = Modifier, compact: Boolean = false) {
    Image(
        painter = painterResource(R.drawable.jojo_logo),
        contentDescription = "JOJO, where motherhood meets tender care",
        modifier = modifier
            .fillMaxWidth()
            .then(if (compact) Modifier.height(112.dp) else Modifier)
            .clip(RoundedCornerShape(20.dp)),
        contentScale = if (compact) ContentScale.Crop else ContentScale.FillWidth,
    )
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Ok<T>(val value: T) : UiState<T>
    data class Err(val message: String) : UiState<Nothing>
}

@Composable
fun <T> Load(key: Any?, loader: suspend () -> T, content: @Composable (T, () -> Unit) -> Unit) {
    var tick by remember(key) { mutableIntStateOf(0) }
    var state by remember(key, tick) { mutableStateOf<UiState<T>>(UiState.Loading) }
    LaunchedEffect(key, tick) {
        state = try {
            UiState.Ok(loader())
        } catch (e: Exception) {
            UiState.Err(e.message ?: "Something went wrong")
        }
    }
    when (val current = state) {
        UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Err -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text(current.message, style = MaterialTheme.typography.bodyLarge)
            Button(onClick = { tick++ }, modifier = Modifier.padding(top = 16.dp)) { Text("Try again") }
        }
        is UiState.Ok -> content(current.value) { tick++ }
    }
}

@Composable
fun StatusChip(status: String) {
    val color = statusColor(status)
    Text(
        friendlyStatus(status),
        color = color,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, modifier = modifier.fillMaxWidth(), singleLine = true)
}

@Composable
fun Info(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun SoftCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
fun HireSteps(status: String, modifier: Modifier = Modifier) {
    val order = listOf("REQUESTED", "PROFILES_SHARED", "INTERVIEW", "CONFIRMED", "ACTIVE")
    val labels = listOf("Request", "Profiles", "Talk", "Confirm", "Starts")
    val index = when (status) {
        "REPLACEMENT_REQUESTED" -> 4
        else -> order.indexOf(status)
    }
    if (index < 0) return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        labels.forEachIndexed { i, label ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Box(
                    Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (i <= index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                )
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (i <= index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun RemoteImage(path: String?, modifier: Modifier = Modifier) {
    if (path.isNullOrBlank()) return
    val app = LocalApp.current
    val base = app.session.baseUrl.value.trimEnd('/')
    val url = if (path.startsWith("http")) path else base + path
    AsyncImage(model = url, imageLoader = app.images, contentDescription = null, modifier = modifier.clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
}

fun shareBytes(context: Context, name: String, bytes: ByteArray, mime: String) {
    val file = File(context.cacheDir, name)
    file.writeBytes(bytes)
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Save file"))
}

fun openMaps(context: Context, lat: Double, lng: Double, label: String) {
    val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})"))
    if (geo.resolveActivity(context.packageManager) != null) context.startActivity(geo)
    else context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/?mlat=$lat&mlon=$lng#map=17/$lat/$lng")))
}

@Composable
fun Page(padding: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
fun Line(title: String, subtitle: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(subtitle, color = MaterialTheme.colorScheme.primary)
        }
    }
}
