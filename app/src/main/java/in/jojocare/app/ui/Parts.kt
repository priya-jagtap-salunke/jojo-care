package `in`.jojocare.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import `in`.jojocare.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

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
        val result = try {
            UiState.Ok(withContext(Dispatchers.IO) { loader() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!coroutineContext.isActive) throw CancellationException(e.message, e)
            UiState.Err(e.userMessage())
        }
        if (coroutineContext.isActive) state = result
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
fun NoteLines(text: String) {
    text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.forEach { Text("• $it") }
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
fun SoftCard(
    modifier: Modifier = Modifier,
    lifted: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val tap = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Column(
        modifier
            .fillMaxWidth()
            .then(if (lifted) Modifier.shadow(6.dp, shape) else Modifier)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .background(MaterialTheme.colorScheme.surface)
            .then(tap)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
fun HireSteps(status: String, modifier: Modifier = Modifier) {
    val order = listOf("REQUESTED", "PROFILES_SHARED", "INTERVIEW", "CONFIRMED", "ACTIVE")
    val labels = listOf("Choose", "Profiles", "Talk", "Confirm", "Starts")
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

private enum class CareKind { Crib, Stroller, Scooter, Duck, Governess, Other }

private fun careKind(name: String): CareKind {
    val n = name.lowercase()
    return when {
        "governess" in n -> CareKind.Governess
        "instant" in n -> CareKind.Scooter
        "japa" in n -> CareKind.Duck
        "24" in n || "live" in n -> CareKind.Crib
        "day" in n -> CareKind.Stroller
        else -> CareKind.Other
    }
}

fun isGoverness(name: String) = careKind(name) == CareKind.Governess

@Composable
fun CareGlyph(name: String, modifier: Modifier = Modifier) {
    val art = when (careKind(name)) {
        CareKind.Crib -> R.drawable.care_crib
        CareKind.Stroller -> R.drawable.care_stroller
        CareKind.Duck -> R.drawable.care_duck
        else -> null
    }
    if (art != null) {
        Image(
            painterResource(art),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Fit,
        )
    } else if (careKind(name) == CareKind.Scooter) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("🛵", style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Default))
        }
    } else if (careKind(name) == CareKind.Governess) {
        GovernessMarks(modifier)
    }
}

@Composable
fun GovernessMarks(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(
            R.drawable.care_pinwheel to "Screen-free engagement",
            R.drawable.care_suitcase to "Extensively trained",
            R.drawable.care_blocks to "English speaking",
        ).forEach { (art, label) ->
            Image(
                painterResource(art),
                contentDescription = label,
                modifier = Modifier.size(40.dp),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

@Composable
fun PremiumChip() {
    Text(
        "Premium",
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun ServiceStickers(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(
                "24-hour Live-in" to "24hrs",
                "Day Nanny" to "Day",
                "Instant Nanny" to "Instant",
                "Japa Nanny" to "Japa",
            ).forEach { (name, label) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    CareGlyph(name, Modifier.size(64.dp))
                    Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PremiumChip()
            Text("Governess", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            GovernessMarks()
        }
    }
}

private val HireStepsArt = listOf(
    Triple(R.drawable.step_choose, "1. Choose a Service", "Pick the kind of care you need."),
    Triple(R.drawable.step_profiles, "2. Select Profiles", "Review caregiver profiles that match."),
    Triple(R.drawable.step_call, "3. Talk to Your Nanny (video call)", "Meet them on a video call before you decide."),
    Triple(R.drawable.step_start, "4. Your Nanny Starts", "Care begins at home once you confirm."),
)

@Composable
fun HowItWorks(modifier: Modifier = Modifier) {
    val pager = rememberPagerState { HireStepsArt.size }
    val scope = rememberCoroutineScope()
    val magenta = Color(0xFFB8164A)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("How it Works?", color = Color(0xFF24181C), fontWeight = FontWeight.ExtraBold, fontSize = 28.sp)
        Text("Hire with confidence", color = magenta, fontWeight = FontWeight.Medium, fontSize = 16.sp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(magenta)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { page ->
                val (art, title, detail) = HireStepsArt[page]
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(
                        painterResource(art),
                        contentDescription = title,
                        modifier = Modifier.fillMaxWidth().height(280.dp),
                        contentScale = ContentScale.Fit,
                    )
                    Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, textAlign = TextAlign.Center)
                    Text(detail, color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp, textAlign = TextAlign.Center)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HireStepsArt.indices.forEach { index ->
                    val selected = pager.currentPage == index
                    Box(
                        Modifier
                            .size(if (selected) 18.dp else 8.dp, 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) Color(0xFFF6C445) else Color.White.copy(alpha = 0.55f))
                            .clickable { scope.launch { pager.animateScrollToPage(index) } },
                    )
                }
            }
        }
    }
}

@Composable
fun HireConfidence(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Everything you need", style = MaterialTheme.typography.headlineSmall)
        Text("to hire with confidence", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        Text("Every caregiver is background verified, professionally trained, and backed by dedicated support, so you can hire without second-guessing.")
        listOf(
            listOf("Background verified", "Dedicated support"),
            listOf("Replacement support", "Professionally trained"),
        ).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { label ->
                    SoftCard(Modifier.weight(1f), lifted = true) {
                        Text(label, style = MaterialTheme.typography.titleSmall)
                    }
                }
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

private fun Throwable.userMessage(): String {
    val text = generateSequence(this) { it.cause }
        .take(8)
        .mapNotNull { err -> err.message?.trim()?.takeIf { it.isNotEmpty() } }
        .firstOrNull()
    if (!text.isNullOrEmpty()) return if (text.length > 200) text.take(200).trim() + "…" else text
    val name = javaClass.simpleName.ifBlank { "Error" }
    return "Could not load ($name). Try again."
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
