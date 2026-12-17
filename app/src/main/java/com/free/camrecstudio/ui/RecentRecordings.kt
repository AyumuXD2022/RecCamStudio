package com.free.camrecstudio.ui

import android.content.ContentUris
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.free.camrecstudio.R
import com.free.camrecstudio.capture.ElapsedClock
import com.free.camrecstudio.recording.RecentRecordingsRepo
import com.free.camrecstudio.ui.theme.Border
import com.free.camrecstudio.ui.theme.RecordRed
import com.free.camrecstudio.ui.theme.SelectionBlue
import com.free.camrecstudio.ui.theme.Surface
import com.free.camrecstudio.ui.theme.TextPrimary
import com.free.camrecstudio.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun RecentRecordingsRow(
    items: List<RecentRecordingsRepo.Item>,
    onPlay: (Uri) -> Unit,
    onShare: (Uri) -> Unit,
    onDelete: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.recent_recordings),
            color = TextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items) { item ->
                RecordingCard(item, onPlay, onShare, onDelete)
            }
        }
    }
}

@Composable
private fun RecordingCard(
    item: RecentRecordingsRepo.Item,
    onPlay: (Uri) -> Unit,
    onShare: (Uri) -> Unit,
    onDelete: (Uri) -> Unit
) {
    val thumb = rememberVideoThumbnail(item.uri)
    val durationMs = rememberVideoDurationMs(item.uri, item.durationMs)
    Column(
        modifier = Modifier
            .width(140.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Surface)
            .padding(8.dp)
    ) {
        // Tocar la miniatura reproduce el vídeo.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Border)
                .clickable { onPlay(item.uri) },
            contentAlignment = Alignment.Center
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Triángulo de "reproducir".
            Text("▶", color = TextPrimary, fontSize = 22.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.name,
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = formatDuration(durationMs),
            color = TextSecondary,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(4.dp))
        // Compartir / Borrar.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CardAction(stringResource(R.string.share), SelectionBlue) { onShare(item.uri) }
            CardAction(stringResource(R.string.delete), RecordRed) { onDelete(item.uri) }
        }
    }
}

@Composable
private fun CardAction(label: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Text(
        text = label,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 6.dp)
    )
}

/** "05:07" o, pasada una hora, "1:15:00" (mismo formato que el contador). */
private fun formatDuration(ms: Long): String =
    if (ms <= 0) "--:--" else ElapsedClock.format(ms)

/**
 * Lee la duración REAL del archivo MP4 con MediaMetadataRetriever (en segundo plano).
 * Es más fiable que el dato de MediaStore, que a veces viene mal en vídeos recién creados.
 * Mientras se calcula, muestra el valor de MediaStore como respaldo.
 */
@Composable
private fun rememberVideoDurationMs(uri: Uri, fallbackMs: Long): Long {
    val context = LocalContext.current
    val ms by produceState(initialValue = fallbackMs, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: fallbackMs
                } finally {
                    retriever.release()
                }
            }.getOrDefault(fallbackMs)
        }
    }
    return ms
}

/** Carga la miniatura del vídeo en segundo plano (sin bloquear la interfaz). */
@Composable
private fun rememberVideoThumbnail(uri: Uri): ImageBitmap? {
    val context = LocalContext.current
    val bmp by produceState<ImageBitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(uri, Size(320, 320), null).asImageBitmap()
                } else {
                    val id = ContentUris.parseId(uri)
                    @Suppress("DEPRECATION")
                    MediaStore.Video.Thumbnails.getThumbnail(
                        context.contentResolver, id,
                        MediaStore.Video.Thumbnails.MINI_KIND, null
                    )?.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    return bmp
}