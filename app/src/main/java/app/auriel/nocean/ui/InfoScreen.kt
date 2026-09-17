package app.auriel.nocean.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.auriel.nocean.data.MEDIA_CHAR
import app.auriel.nocean.data.MediaKind
import app.auriel.nocean.data.NoteRepository
import app.auriel.nocean.data.RichBody
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val fullDate = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm")

/** Details about the open note, plus information about the app. */
@Composable
fun InfoScreen(
    repo: NoteRepository,
    title: String,
    body: RichBody,
    createdAt: Long,
    updatedAt: Long,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val hazeState = rememberHazeState()

    val stats = remember(body) {
        val plain = body.text.replace(MEDIA_CHAR, ' ')
        val media = body.spans.mapNotNull { MediaKind.fromTypeName(it.type) }
        NoteStats(
            words = plain.split(Regex("\\s+")).count { it.isNotBlank() },
            characters = plain.count { !it.isWhitespace() },
            paragraphs = body.text.split('\n').count { it.isNotBlank() },
            headings = body.spans.count { it.type == "heading" },
            images = media.count { it == MediaKind.IMAGE },
            videos = media.count { it == MediaKind.VIDEO },
            audio = media.count { it == MediaKind.AUDIO },
        )
    }
    val mediaBytes by produceState(0L, body) {
        value = withContext(Dispatchers.IO) {
            body.spans.filter { it.type in MediaKind.typeNames }.mapNotNull { it.value }.toSet()
                .sumOf { repo.mediaFile(it).length() }
        }
    }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
            Aurora()
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(top = 72.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Info", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(start = 4.dp))

                InfoCard("This note") {
                    InfoRow("Title", title.ifBlank { "Untitled" })
                    InfoRow("Created", formatFull(createdAt))
                    InfoRow("Edited", formatFull(updatedAt))
                    InfoDivider()
                    InfoRow("Words", stats.words.toString())
                    InfoRow("Characters", stats.characters.toString())
                    InfoRow("Paragraphs", stats.paragraphs.toString())
                    InfoRow("Headings", stats.headings.toString())
                    InfoDivider()
                    InfoRow("Images", stats.images.toString())
                    InfoRow("Videos", stats.videos.toString())
                    InfoRow("Audio", stats.audio.toString())
                    InfoRow("Media on disk", formatBytes(mediaBytes))
                }

                InfoCard("About Nocean") {
                    Text(
                        "Nocean is a pun on the infamous note-taking app Notion: all the notes, none of the cloud.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    InfoRow("Version", version)
                    InfoRow("Storage", "On this device only")
                    InfoRow("Network", "None, fully offline")
                    InfoRow("License", "MIT")
                    InfoDivider()
                    Text(
                        "Fonts: Inter, Geist Mono, Lora, Playfair Display, DM Serif Display, Nunito, Oswald and Caveat " +
                            "from Google Fonts, under the SIL Open Font License. Glass effects by Haze.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    "MADE WITH KOTLIN + JETPACK COMPOSE",
                    style = MonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
            GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", hazeState, onClick = onBack)
        }
    }
}

private data class NoteStats(
    val words: Int,
    val characters: Int,
    val paragraphs: Int,
    val headings: Int,
    val images: Int,
    val videos: Int,
    val audio: Int,
)

@Composable
private fun InfoCard(heading: String, content: @Composable () -> Unit) {
    val glass = LocalGlass.current
    Column(
        Modifier
            .fillMaxWidth()
            .glass(null, RoundedCornerShape(24.dp), tint = glass.cardTint)
            .padding(18.dp),
    ) {
        Text(heading.uppercase(), style = MonoSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(
            value,
            style = MonoSmall.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun InfoDivider() {
    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
}

private fun formatFull(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(fullDate)

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024f)
    else -> "%.1f MB".format(bytes / (1024f * 1024f))
}
