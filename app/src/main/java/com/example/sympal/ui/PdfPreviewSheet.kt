package com.example.sympal.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sympal.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfPreviewSheet(
    file: File,
    onDismiss: () -> Unit,
    onShare: (File) -> Unit
) {
    var preview by remember(file) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(file) { mutableStateOf(false) }

    LaunchedEffect(file) {
        val rendered = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        renderer.openPage(0).use { page ->
                            val scale = 2
                            val bmp = Bitmap.createBitmap(
                                page.width * scale,
                                page.height * scale,
                                Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(AndroidColor.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp.asImageBitmap()
                        }
                    }
                }
            }.getOrNull()
        }
        if (rendered != null) preview = rendered else failed = true
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SymPalCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Visit brief preview", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("1-page A4 · Patient-Reported Regimen and Logs", style = MaterialTheme.typography.bodySmall, color = SymPalMuted)
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", maxLines = 1, softWrap = false)
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SymPalCard,
                border = BorderStroke(1.dp, SymPalBorder),
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth().aspectRatio(595f / 842f)
            ) {
                val bmp = preview
                when {
                    bmp != null -> Image(
                        bitmap = bmp,
                        contentDescription = "One-page A4 clinician brief preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("PDF ready to share.", style = MaterialTheme.typography.bodyMedium, color = SymPalMuted)
                    }
                    else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = SymPalTeal, trackColor = SymPalAqua)
                    }
                }
            }

            Button(
                onClick = { onShare(file) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) {
                Icon(Icons.Rounded.IosShare, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share or save PDF")
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
