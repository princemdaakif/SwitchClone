package com.televault.aakif.ui.screens

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WrapText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.televault.aakif.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Upgraded PDF viewer using native [PdfRenderer] with:
 * - Lazy on-demand LRU page rendering (handles large PDFs with no artificial 25-page cutoff)
 * - Pinch-to-zoom & pan across pages
 * - Quick page jump selector & live page indicator
 * - Night-reading color invert toggle
 */
@Composable
fun PdfViewerDialog(
    title: String,
    file: File,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var pageCount by remember(file) { mutableIntStateOf(0) }
    var errorMsg by remember(file) { mutableStateOf<String?>(null) }
    var isLoadingMeta by remember(file) { mutableStateOf(true) }
    var nightInvert by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var jumpInput by remember { mutableStateOf("") }

    val renderMutex = remember(file) { Mutex() }
    val pageCache = remember(file) {
        object : LruCache<Int, Bitmap>(10) {
            override fun entryRemoved(evicted: Boolean, key: Int, oldValue: Bitmap, newValue: Bitmap?) {
                if (evicted && !oldValue.isRecycled && oldValue !== newValue) {
                    oldValue.recycle()
                }
            }
        }
    }

    var pfdState by remember(file) { mutableStateOf<ParcelFileDescriptor?>(null) }
    var rendererState by remember(file) { mutableStateOf<PdfRenderer?>(null) }

    LaunchedEffect(file) {
        isLoadingMeta = true
        errorMsg = null
        withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                pfdState = pfd
                rendererState = renderer
                pageCount = renderer.pageCount
            }.onFailure { err ->
                errorMsg = err.message ?: "Unable to render PDF"
            }
        }
        isLoadingMeta = false
    }

    DisposableEffect(file) {
        onDispose {
            runCatching { rendererState?.close() }
            runCatching { pfdState?.close() }
            pageCache.evictAll()
        }
    }

    val currentVisiblePage by remember {
        derivedStateOf {
            if (pageCount <= 0) 0 else (listState.firstVisibleItemIndex + 1).coerceIn(1, pageCount)
        }
    }

    val invertColorFilter = remember(nightInvert) {
        if (!nightInvert) null
        else ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    if (showJumpDialog && pageCount > 0) {
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Jump to Page") },
            text = {
                OutlinedTextField(
                    value = jumpInput,
                    onValueChange = { jumpInput = it.filter { c -> c.isDigit() } },
                    label = { Text("Page (1–$pageCount)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        val target = (jumpInput.toIntOrNull() ?: 1).coerceIn(1, pageCount)
                        showJumpDialog = false
                        scope.launch { listState.animateScrollToItem(target - 1) }
                    })
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = (jumpInput.toIntOrNull() ?: 1).coerceIn(1, pageCount)
                    showJumpDialog = false
                    scope.launch { listState.animateScrollToItem(target - 1) }
                }) { Text("Go") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("Cancel") }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (nightInvert) Color(0xFF101216) else MaterialTheme.colorScheme.background)
        ) {
            Surface(tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("pdf_viewer_close")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close PDF")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (pageCount > 0) {
                            Text(
                                text = "Page $currentVisiblePage of $pageCount • ${Formatters.formatBytes(file.length())}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (pageCount > 1) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    jumpInput = currentVisiblePage.toString()
                                    showJumpDialog = true
                                }
                                .testTag("pdf_page_jump_chip")
                        ) {
                            Text(
                                text = "$currentVisiblePage/$pageCount",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { nightInvert = !nightInvert },
                        modifier = Modifier.testTag("pdf_night_toggle")
                    ) {
                        Icon(
                            imageVector = if (nightInvert) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = if (nightInvert) "Light page mode" else "Dark page invert"
                        )
                    }
                }
            }

            when {
                errorMsg != null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = errorMsg.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
                isLoadingMeta -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                pageCount == 0 -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("This PDF has no renderable pages.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val next = (zoomScale * zoom).coerceIn(1f, 3.2f)
                                    zoomScale = next
                                    panOffset = if (next > 1.02f) {
                                        Offset(
                                            x = (panOffset.x + pan.x).coerceIn(-600f, 600f),
                                            y = (panOffset.y + pan.y).coerceIn(-300f, 300f)
                                        )
                                    } else {
                                        Offset.Zero
                                    }
                                }
                            }
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                }
                        ) {
                            items(pageCount, key = { it }) { pageIdx ->
                                val renderedBitmap by produceState<Bitmap?>(
                                    initialValue = pageCache.get(pageIdx),
                                    key1 = pageIdx,
                                    key2 = rendererState
                                ) {
                                    val cached = pageCache.get(pageIdx)
                                    if (cached != null && !cached.isRecycled) {
                                        value = cached
                                        return@produceState
                                    }
                                    val renderer = rendererState ?: return@produceState
                                    val bmp = withContext(Dispatchers.IO) {
                                        renderMutex.withLock {
                                            pageCache.get(pageIdx)?.takeIf { !it.isRecycled } ?: runCatching {
                                                renderer.openPage(pageIdx).use { page ->
                                                    val scale = 1.75f
                                                    val w = (page.width * scale).toInt().coerceIn(320, 1600)
                                                    val h = (page.height * scale).toInt().coerceIn(320, 2400)
                                                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                                                        eraseColor(android.graphics.Color.WHITE)
                                                        page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                                    }
                                                }
                                            }.getOrNull()?.also { created ->
                                                pageCache.put(pageIdx, created)
                                            }
                                        }
                                    }
                                    value = bmp
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    tonalElevation = 2.dp,
                                    shadowElevation = 2.dp,
                                    color = if (nightInvert) Color(0xFF1A1D24) else Color.White,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        val bmp = renderedBitmap
                                        if (bmp != null && !bmp.isRecycled) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Page ${pageIdx + 1}",
                                                contentScale = ContentScale.FillWidth,
                                                colorFilter = invertColorFilter,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        } else {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(340.dp)
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                            }
                                        }
                                        Text(
                                            text = "Page ${pageIdx + 1} of $pageCount",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (nightInvert) Color.White.copy(alpha = 0.7f) else Color(0xFF5F6368),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (zoomScale > 1.05f) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .navigationBarsPadding()
                                    .padding(16.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        zoomScale = 1f
                                        panOffset = Offset.Zero
                                    }
                            ) {
                                Text(
                                    text = "Reset ${(zoomScale * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Upgraded monospace viewer for text, logs, JSON, XML, Markdown, CSV, and source files with:
 * - In-document Find search with match counter & Next/Previous match jump
 * - Line numbers toggle
 * - Word-wrap / horizontal scroll toggle
 * - Adjustable font size (10sp–20sp) & one-tap Copy All
 */
@Composable
fun TextCodeViewerDialog(
    title: String,
    file: File,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val vScrollState = rememberScrollState()
    var content by remember(file) { mutableStateOf<String?>(null) }
    var truncated by remember(file) { mutableStateOf(false) }

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var activeMatchIndex by remember { mutableIntStateOf(0) }

    var showLineNumbers by remember { mutableStateOf(true) }
    var wordWrap by remember { mutableStateOf(true) }
    var fontSizeSp by remember { mutableIntStateOf(12) }
    var copiedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery) {
        delay(200L)
        debouncedQuery = searchQuery.trim()
        activeMatchIndex = 0
    }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(1800L)
            copiedFeedback = false
        }
    }

    LaunchedEffect(file) {
        withContext(Dispatchers.IO) {
            val maxBytes = 2 * 1024 * 1024
            val len = file.length()
            truncated = len > maxBytes
            content = runCatching {
                file.inputStream().use { ins ->
                    val buf = ByteArray(len.coerceAtMost(maxBytes.toLong()).toInt())
                    val read = ins.read(buf)
                    if (read > 0) String(buf, 0, read, Charsets.UTF_8) else ""
                }
            }.getOrElse { "Unable to read text: ${it.message}" }
        }
    }

    val lines = remember(content) {
        content?.split('\n') ?: emptyList()
    }

    val matchLineIndices = remember(lines, debouncedQuery) {
        if (debouncedQuery.isBlank()) emptyList()
        else lines.mapIndexedNotNull { idx, line ->
            if (line.contains(debouncedQuery, ignoreCase = true)) idx else null
        }
    }

    val safeActiveMatch = if (matchLineIndices.isEmpty()) 0 else activeMatchIndex.coerceIn(0, matchLineIndices.lastIndex)

    val formattedText: AnnotatedString = remember(content, lines, showLineNumbers, debouncedQuery, safeActiveMatch, matchLineIndices) {
        val raw = content.orEmpty()
        if (raw.isEmpty()) return@remember AnnotatedString("")
        val lineNumWidth = lines.size.toString().length.coerceAtLeast(2)
        val activeLineIdx = matchLineIndices.getOrNull(safeActiveMatch) ?: -1

        buildAnnotatedString {
            lines.forEachIndexed { idx, line ->
                if (idx > 0) append('\n')
                if (showLineNumbers) {
                    val prefix = "${(idx + 1).toString().padStart(lineNumWidth, ' ')}  "
                    val prefixStart = length
                    append(prefix)
                    addStyle(
                        SpanStyle(color = Color(0xFF8A94A6), fontWeight = FontWeight.Normal),
                        prefixStart,
                        length
                    )
                }
                val lineStart = length
                append(line)
                if (debouncedQuery.isNotBlank()) {
                    var searchFrom = 0
                    while (searchFrom < line.length) {
                        val hit = line.indexOf(debouncedQuery, startIndex = searchFrom, ignoreCase = true)
                        if (hit < 0) break
                        val spanStart = lineStart + hit
                        val spanEnd = spanStart + debouncedQuery.length
                        val isCurrentLine = idx == activeLineIdx
                        addStyle(
                            SpanStyle(
                                background = if (isCurrentLine) Color(0xFFFFB300) else Color(0x55FFD54F),
                                color = Color.Black,
                                fontWeight = FontWeight.Bold
                            ),
                            spanStart,
                            spanEnd
                        )
                        searchFrom = hit + debouncedQuery.length.coerceAtLeast(1)
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Surface(tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("text_viewer_close")) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close viewer")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(Formatters.formatBytes(file.length()))
                                    if (lines.isNotEmpty()) append(" • ${lines.size} lines")
                                    if (truncated) append(" • First 2 MB")
                                    if (copiedFeedback) append(" • Copied!")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (copiedFeedback) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showSearch = !showSearch },
                            modifier = Modifier.testTag("text_viewer_find")
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = "Find in document",
                                tint = if (showSearch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showLineNumbers = !showLineNumbers },
                            modifier = Modifier.testTag("text_viewer_line_numbers")
                        ) {
                            Icon(
                                Icons.Rounded.FormatListNumbered,
                                contentDescription = "Toggle line numbers",
                                tint = if (showLineNumbers) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { wordWrap = !wordWrap },
                            modifier = Modifier.testTag("text_viewer_wrap")
                        ) {
                            Icon(
                                Icons.Rounded.WrapText,
                                contentDescription = "Toggle word wrap",
                                tint = if (wordWrap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                content?.let {
                                    clipboard.setText(AnnotatedString(it))
                                    copiedFeedback = true
                                }
                            },
                            modifier = Modifier.testTag("text_viewer_copy")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy text")
                        }
                    }

                    AnimatedVisibility(visible = showSearch) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Find in file...") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("text_viewer_search_input")
                            )
                            Spacer(Modifier.width(8.dp))
                            if (debouncedQuery.isNotBlank()) {
                                Text(
                                    text = if (matchLineIndices.isEmpty()) "0/0" else "${safeActiveMatch + 1}/${matchLineIndices.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                enabled = matchLineIndices.isNotEmpty(),
                                onClick = {
                                    activeMatchIndex = if (safeActiveMatch <= 0) matchLineIndices.lastIndex else safeActiveMatch - 1
                                }
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match")
                            }
                            IconButton(
                                enabled = matchLineIndices.isNotEmpty(),
                                onClick = {
                                    activeMatchIndex = if (safeActiveMatch >= matchLineIndices.lastIndex) 0 else safeActiveMatch + 1
                                }
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match")
                            }
                        }
                    }
                }
            }

            if (content == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val baseModifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(vScrollState)
                        .then(if (!wordWrap) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                        .padding(14.dp)

                    Text(
                        text = formattedText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp + 6).sp,
                        softWrap = wordWrap,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = baseModifier
                    )

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        tonalElevation = 4.dp,
                        shadowElevation = 2.dp,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { fontSizeSp = (fontSizeSp - 1).coerceAtLeast(10) }) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease font size")
                            }
                            Text(
                                text = "${fontSizeSp}sp",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(onClick = { fontSizeSp = (fontSizeSp + 1).coerceAtMost(20) }) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase font size")
                            }
                        }
                    }
                }
            }
        }
    }
}
