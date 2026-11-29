package com.ambatukamera.app

import android.content.ContentUris
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AmbatuMedia(
    val uri: Uri,
    val isVideo: Boolean,
    val dateAdded: Long
)

@Composable
internal fun AmbatuGalleryScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var media by remember { mutableStateOf<List<AmbatuMedia>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        media = withContext(Dispatchers.IO) {
            val items = mutableListOf<AmbatuMedia>()
            fun readCollection(collection: Uri, isVideo: Boolean) {
                val projection = arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.DATE_ADDED
                )
                val selection = if (isVideo) {
                    "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
                } else {
                    "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
                }
                val path = if (isVideo) "Movies/Ambatukamera/" else "Pictures/Ambatukamera/"
                context.contentResolver.query(
                    collection, projection, selection, arrayOf(path),
                    "${MediaStore.MediaColumns.DATE_ADDED} DESC"
                )?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idColumn)
                        items += AmbatuMedia(ContentUris.withAppendedId(collection, id), isVideo, cursor.getLong(dateColumn))
                    }
                }
            }
            readCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false)
            readCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
            items.sortedByDescending { it.dateAdded }
        }
        loading = false
    }

    Surface(Modifier.fillMaxSize(), color = Color(0xFF080A0D)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Kembali", tint = Color.White)
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("AMBATU GALLERY", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
                    Text("${media.size} MEDIA • LOKAL DI PERANGKAT", color = Color(0xFF9CA3AF), fontSize = 9.sp, letterSpacing = 1.sp)
                }
            }
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFFFFD36A))
                }
                media.isEmpty() -> Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Belum ada hasil jepretan", color = Color.White, fontSize = 17.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Foto dan video Ambatukamera akan muncul di sini.", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                    }
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    items(media, key = { it.uri.toString() }) { item ->
                        AmbatuMediaTile(item)
                    }
                }
            }
        }
    }
}

@Composable
private fun AmbatuMediaTile(item: AmbatuMedia) {
    val context = LocalContext.current
    var bitmap by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.uri) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= 29) {
                    context.contentResolver.loadThumbnail(item.uri, android.util.Size(360, 360), null)
                } else {
                    context.contentResolver.openInputStream(item.uri)?.use { BitmapFactory.decodeStream(it) }
                }
            }.getOrNull()
        }
    }
    Box(
        Modifier.aspectRatio(1f).background(Color(0xFF171B21), RoundedCornerShape(3.dp))
            .clickable {
                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                    setDataAndType(item.uri, if (item.isVideo) "video/*" else "image/*")
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { context.startActivity(intent) }
            }
    ) {
        bitmap?.let {
            Image(it.asImageBitmap(), contentDescription = if (item.isVideo) "Video" else "Foto", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (item.isVideo) {
            Icon(Icons.Default.PlayArrow, contentDescription = "Video", tint = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp))
        }
    }
}
