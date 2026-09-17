package app.auriel.nocean.ui

import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.auriel.nocean.data.MediaKind
import app.auriel.nocean.editor.MediaRenderer
import app.auriel.nocean.editor.MediaSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun MediaViewer(span: MediaSpan, file: File, onDismiss: () -> Unit, onRemove: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val appear = remember { Animatable(0f) }
        LaunchedEffect(Unit) { appear.animateTo(1f, SoftSpring) }

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = appear.value }
                .background(Color.Black.copy(alpha = 0.88f)),
        ) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val s = 0.92f + 0.08f * appear.value
                    scaleX = s
                    scaleY = s
                },
                contentAlignment = Alignment.Center,
            ) {
                when (span.kind) {
                    MediaKind.IMAGE -> ZoomableImage(file)
                    MediaKind.VIDEO, MediaKind.AUDIO -> Player(file, span.kind, span.label)
                }
            }

            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.Rounded.Close, "Close", hazeState = null, tint = Color.White, onClick = onDismiss)
                Text(
                    span.label.orEmpty(),
                    color = Color.White.copy(alpha = 0.85f),
                    style = MonoSmall,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                GlassIconButton(Icons.Rounded.DeleteOutline, "Remove from note", hazeState = null, tint = Color.White, onClick = onRemove)
            }
        }
    }
}

@Composable
private fun ZoomableImage(file: File) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, file) {
        // 1.5x screen width leaves headroom for zoom; hardware bitmaps keep pixels off the Java heap.
        val max = context.resources.displayMetrics.widthPixels * 3 / 2
        value = withContext(Dispatchers.IO) { MediaRenderer.decodeImage(file, max, hardware = true)?.asImageBitmap() }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    bitmap?.let {
        Image(
            bitmap = it,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        if (scale == 1f) {
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            offsetX += pan.x
                            offsetY += pan.y
                        }
                    }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                },
        )
    }
}

@Composable
private fun Player(file: File, kind: MediaKind, label: String?) {
    var playing by remember { mutableStateOf(false) }
    var duration by remember { mutableIntStateOf(0) }
    var position by remember { mutableIntStateOf(0) }
    var videoView by remember { mutableStateOf<VideoView?>(null) }

    LaunchedEffect(videoView) {
        while (videoView != null) {
            videoView?.let {
                position = it.currentPosition
                playing = it.isPlaying
            }
            delay(100)
        }
    }
    DisposableEffect(Unit) { onDispose { videoView?.stopPlayback() } }

    Column(
        Modifier.fillMaxSize().navigationBarsPadding().padding(top = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        val view = VideoView(ctx).apply {
                            setVideoPath(file.absolutePath)
                            setOnPreparedListener { mp ->
                                duration = mp.duration
                                start()
                            }
                            setOnCompletionListener { playing = false }
                        }
                        val size = if (kind == MediaKind.AUDIO) 1 else FrameLayout.LayoutParams.WRAP_CONTENT
                        addView(view, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
                        videoView = view
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (kind == MediaKind.AUDIO) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(140.dp).glass(null, CircleShape, tint = Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.GraphicEq, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(label ?: "Audio", color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        // Glass transport controls
        Row(
            Modifier
                .padding(16.dp)
                .fillMaxWidth()
                .glass(null, RoundedCornerShape(28.dp), tint = Color.White.copy(alpha = 0.10f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .pressScale(interaction, 0.85f)
                    .size(46.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .clickable(interaction, indication = null) {
                        videoView?.let { if (it.isPlaying) it.pause() else it.start() }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (playing) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Slider(
                value = if (duration > 0) position.toFloat() / duration else 0f,
                onValueChange = { f ->
                    position = (f * duration).toInt()
                    videoView?.seekTo(position)
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text("${clock(position)} / ${clock(duration)}", style = MonoSmall, color = Color.White.copy(alpha = 0.85f))
            Spacer(Modifier.width(6.dp))
        }
    }
}

private fun clock(ms: Int): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
