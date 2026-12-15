package app.auriel.nocean

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.auriel.nocean.data.Note
import app.auriel.nocean.data.NoteRepository
import app.auriel.nocean.data.RichBody
import app.auriel.nocean.ui.AppTheme
import app.auriel.nocean.ui.Aurora
import app.auriel.nocean.ui.EditorScreen
import app.auriel.nocean.ui.NoceanTheme
import app.auriel.nocean.ui.NoteListScreen
import app.auriel.nocean.ui.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

private data class SharedText(val subject: String?, val text: String)

// Retain prompt-mode edits across rotation without putting large notes in a Bundle.
class EditorDraft : ViewModel() {
    var note: Note? = null
}

class MainActivity : ComponentActivity() {
    private val draft by viewModels<EditorDraft> {
        viewModelFactory { initializer { EditorDraft() } }
    }
    private val incomingShare = MutableStateFlow<SharedText?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleShare(intent)
        val repo = NoteRepository.get(this)
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        setContent {
            var theme by rememberSaveable {
                mutableStateOf(AppTheme.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: AppTheme.OCEAN)
            }
            var mode by rememberSaveable { mutableStateOf(ThemeMode.byName(prefs.getString("themeMode", null))) }
            NoceanTheme(
                theme = theme,
                mode = mode,
                onThemeChange = {
                    theme = it
                    prefs.edit().putString("theme", it.name).apply()
                },
                onModeChange = {
                    mode = it
                    prefs.edit().putString("themeMode", it.name).apply()
                },
            ) { NoceanApp(repo, incomingShare) { draft } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        incomingShare.value = SharedText(intent.getStringExtra(Intent.EXTRA_SUBJECT), text)
    }
}

@Composable
private fun NoceanApp(repo: NoteRepository, incomingShare: MutableStateFlow<SharedText?>, draft: () -> EditorDraft) {
    val loaded by repo.loaded.collectAsStateWithLifecycle()
    val share by incomingShare.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var isNew by rememberSaveable { mutableStateOf(false) }

    // Text shared from another app becomes a new note, opened right away.
    LaunchedEffect(loaded, share, openId) {
        val shared = share ?: return@LaunchedEffect
        if (!loaded || openId != null) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val note = Note(
            id = UUID.randomUUID().toString(),
            title = shared.subject.orEmpty(),
            body = RichBody(shared.text),
            createdAt = now,
            updatedAt = now,
        )
        repo.save(note)
        incomingShare.value = null
        isNew = false
        openId = note.id
    }

    Box(Modifier.fillMaxSize()) {
        Aurora()
        if (!loaded) return@Box

        AnimatedContent(
            targetState = openId,
            transitionSpec = {
                val opening = targetState != null
                val enter = fadeIn(tween(260)) + scaleIn(
                    spring(dampingRatio = 0.82f, stiffness = 420f),
                    initialScale = if (opening) 0.92f else 1.06f,
                )
                val exit = fadeOut(tween(180)) + scaleOut(
                    spring(dampingRatio = 0.9f, stiffness = 500f),
                    targetScale = if (opening) 1.04f else 0.94f,
                )
                enter togetherWith exit
            },
            label = "screen",
        ) { id ->
            if (id == null) {
                NoteListScreen(
                    repo = repo,
                    onOpen = {
                        isNew = false
                        openId = it
                    },
                    onCreate = {
                        isNew = true
                        openId = UUID.randomUUID().toString()
                    },
                )
            } else {
                EditorScreen(repo, id, draft(), focusOnOpen = isNew, onClose = { openId = null })
            }
        }
    }
}
