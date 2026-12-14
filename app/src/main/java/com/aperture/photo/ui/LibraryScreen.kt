package com.aperture.photo.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aperture.photo.imaging.CropWindow
import com.aperture.photo.imaging.BestShot
import com.aperture.photo.imaging.EditHistory
import com.aperture.photo.imaging.EditHistoryCodec
import com.aperture.photo.imaging.ExportSettings
import com.aperture.photo.imaging.ImageSize
import com.aperture.photo.imaging.PhotoRenderer
import com.aperture.photo.imaging.LocalMask
import com.aperture.photo.imaging.LocalAdjustment
import com.aperture.photo.imaging.HueBand
import com.aperture.photo.imaging.HslAdjustment
import com.aperture.photo.imaging.Recipe
import com.aperture.photo.imaging.RgbCurves
import com.aperture.photo.imaging.comparisonBaseline
import com.aperture.photo.imaging.Film
import com.aperture.photo.imaging.InspectionTransform
import com.aperture.photo.library.PhotoInformation
import com.aperture.photo.library.readPhotoInformation
import com.aperture.photo.library.Photo
import com.aperture.photo.library.PhotoLibrary
import com.aperture.photo.library.ThumbnailPreview
import com.aperture.photo.library.filterFavoritePhotos
import com.aperture.photo.library.PhotoSortMode
import com.aperture.photo.library.CaptureTimeCache
import com.aperture.photo.library.sortPhotos
import com.aperture.photo.library.SavedEditException
import com.aperture.photo.library.SavedEditProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun LibraryScreen(photos: List<Photo>, operations: PhotoOperations, back: () -> Unit, open: (Photo) -> Unit) {
    val library = operations.library
    val importing = operations.importProgress
    val importResult = operations.importResult
    val archiveOperation = operations.archiveOperation
    val archiving = archiveOperation != null
    var showBackupOptions by rememberSaveable { mutableStateOf(false) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable(stateSaver = SelectionSaver) { mutableStateOf(emptyList<String>()) }
    var batchMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var showBatchExportOptions by rememberSaveable { mutableStateOf(false) }
    var comparePhotos by remember { mutableStateOf<List<Photo>?>(null) }
    val progress = operations.batchProgress
    val selectMode = selecting || progress != null
    var favoriteNames by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(library, operations.libraryRevision) {
        favoriteNames = withContext(Dispatchers.IO) { library.favoriteNames() }
    }
    val gridState = rememberLazyGridState()
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var sortMode by rememberSaveable { mutableStateOf(PhotoSortMode.IMPORT_NEWEST) }
    var libraryMenuExpanded by remember { mutableStateOf(false) }
    var sortedPhotos by remember { mutableStateOf(photos) }
    LaunchedEffect(photos, sortMode) {
        sortedPhotos = withContext(Dispatchers.IO) {
            val captures = if (sortMode.captureDate) photos.associate { photo ->
                photo.file.name to CaptureTimeCache.get(photo.file)
            } else emptyMap()
            sortPhotos(photos, sortMode, captures)
        }
    }
    var filmRolls by remember { mutableStateOf(emptyList<com.aperture.photo.library.VirtualFilmRoll>()) }
    var rollLoadFailed by remember { mutableStateOf(false) }
    var selectedRollId by rememberSaveable { mutableStateOf<String?>(null) }
    var showRollPicker by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(operations, operations.libraryRevision, operations.activeFilmRoll) {
        val result = withContext(Dispatchers.IO) { runCatching { operations.filmRolls() } }
        result.onSuccess { filmRolls = it; rollLoadFailed = false }
            .onFailure { rollLoadFailed = true }
    }
    val selectedRoll = filmRolls.firstOrNull { it.id == selectedRollId }
    val sheetScope = rememberCoroutineScope()
    var sheetExporting by remember { mutableStateOf(false) }
    var sheetMessage by remember { mutableStateOf<String?>(null) }
    var showContactSheet by rememberSaveable { mutableStateOf(false) }
    if (showContactSheet && selectedRoll != null) {
        val byName = remember(photos) { photos.associateBy { it.file.name } }
        AlertDialog(onDismissRequest = { if (!sheetExporting) showContactSheet = false },
            title = { Text("${selectedRoll.name} · Contact sheet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${selectedRoll.film.title} · ${selectedRoll.photoIds.size}/${selectedRoll.capacity} exposed")
                    sheetMessage?.let { Text(it) }
                    LazyVerticalGrid(columns = GridCells.Fixed(3),
                        modifier = Modifier.heightIn(max = 360.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(selectedRoll.capacity) { index ->
                            val photo = selectedRoll.photoIds.getOrNull(index)?.let { byName[it] }
                            Column(Modifier.background(androidx.compose.ui.graphics.Color(0xFF202020)).padding(4.dp)) {
                                Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                                    if (photo != null) PhotoThumbnail(photo, library, Modifier.fillMaxSize(), "Frame ${index + 1}")
                                    else Text(if (index < selectedRoll.photoIds.size) "Missing" else "Unused",
                                        color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 10.sp)
                                }
                                Text((index + 1).toString().padStart(2, '0'),
                                    color = androidx.compose.ui.graphics.Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !sheetExporting, onClick = {
                    sheetExporting = true
                    sheetMessage = null
                    sheetScope.launch {
                        try {
                            withContext(Dispatchers.IO) { library.exportContactSheet(selectedRoll) }
                            sheetMessage = "Saved to Pictures/Aperture"
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            sheetMessage = "Contact sheet export failed"
                        } catch (_: OutOfMemoryError) {
                            sheetMessage = "Not enough memory to export contact sheet"
                        } finally { sheetExporting = false }
                    }
                }) { Text(if (sheetExporting) "Exporting…" else "Export JPEG") }
            },
            dismissButton = { TextButton(enabled = !sheetExporting, onClick = { showContactSheet = false }) { Text("Close") } })
    }
    val rollPhotoNames = selectedRoll?.photoIds?.toSet()
    val visiblePhotos = filterFavoritePhotos(sortedPhotos, favoritesOnly, favoriteNames)
        .filter { rollPhotoNames == null || it.file.name in rollPhotoNames }
    if (showRollPicker) {
        AlertDialog(onDismissRequest = { showRollPicker = false },
            title = { Text("Film rolls") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    TextButton(onClick = { selectedRollId = null; showRollPicker = false }) { Text("All rolls and photos") }
                    if (rollLoadFailed) Text("Could not read film rolls.")
                    else if (filmRolls.isEmpty()) Text("Start a film roll in the camera.")
                    filmRolls.asReversed().forEach { roll ->
                        val count = photos.count { it.file.name in roll.photoIds }
                        TextButton(onClick = { selectedRollId = roll.id; showRollPicker = false }) {
                            Column {
                                Text(roll.name)
                                Text("${roll.film.title} · $count available · ${if (roll.canCapture) "Active" else "Completed"}",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showRollPicker = false }) { Text("Close") } })
    }
    val pending = if (selectMode) visiblePhotos.filter { it.file.name in selected } else emptyList()
    val stopBatch = progress?.stopping == true
    comparePhotos?.let { candidates ->
        if (progress == null && importing == null && !archiving && candidates.all { it in photos }) {
            BestShotDialog(candidates, dismiss = { comparePhotos = null }, open = { chosen ->
                comparePhotos = null
                selected = emptyList()
                selecting = false
                open(chosen)
            })
        } else LaunchedEffect(candidates) { comparePhotos = null }
    }

    fun cancelSelection() {
        selected = emptyList()
        selecting = false
    }

    BackHandler(enabled = selectMode || importing != null || archiving) {
        when {
            archiving -> Unit
            importing != null -> operations.stopImport()
            progress == null -> cancelSelection()
            else -> operations.stopBatch()
        }
    }

    LaunchedEffect(importResult) {
        if (importResult != null && importResult.imported > 0) { favoritesOnly = false; selectedRollId = null }
        importResult?.openSingle?.let { photo ->
            operations.consumeImportResult()
            open(photo)
        }
    }

    LaunchedEffect(operations.batchResult) {
        operations.batchResult?.let {
            selected = it.remaining
            selecting = selected.isNotEmpty()
            batchMessage = it.message
            operations.consumeBatchResult()
        }
    }

    fun exportSelected() {
        if (pending.isEmpty() || progress != null) return
        showBatchExportOptions = true
    }
    if (showBatchExportOptions && pending.isNotEmpty() && progress == null) {
        ExportOptions(library, pending, onClose = { showBatchExportOptions = false }) { settings ->
            showBatchExportOptions = false
            batchMessage = null
            operations.exportBatch(pending, settings)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents(), operations::importPhotos)
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        it?.let(operations::backupLibrary)
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(operations::restoreLibrary)
    }
    if (showBackupOptions && !archiving) {
        AlertDialog(
            onDismissRequest = { showBackupOptions = false },
            title = { Text("Library backup and restore") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your originals and saved edits are stored inside Aperture. Uninstalling the app or losing the device removes this library.")
                    Text("Create a backup in a location you control. It includes original photo bytes and saved edit histories, and film rolls, not favorites or presets. The archive is not encrypted.")
                    Text("Restore a trusted Aperture backup to add photos and saved edits. Existing filenames and their edits are skipped, never replaced. Restored rolls are archived; conflicting rolls are skipped. Restoring requires free local space for the validated archive.")
                    Text("Limit: 10,000 photos, 256 MiB per photo, and 16 GiB of photo/edit data per backup.")
                }
            },
            confirmButton = { TextButton(enabled = photos.isNotEmpty(), onClick = {
                showBackupOptions = false
                createBackup.launch("Aperture-library.aperture-backup")
            }) { Text("Create backup") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { showBackupOptions = false; openBackup.launch(arrayOf("*/*")) }) { Text("Restore") }
                    TextButton(onClick = { showBackupOptions = false }) { Text("Close") }
                }
            }
        )
    }

    if (importResult != null && importResult.openSingle == null) {
        ImportResultsDialog(importResult, operations::consumeImportResult)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader(if (selectMode) "${progress?.total ?: pending.size} selected" else "Library",
            if (archiving) "Working" else if (importing != null) "Stop" else if (selectMode) "Done" else "Camera", {
                when {
                    archiving -> Unit
                    importing != null -> operations.stopImport()
                    !selectMode -> back()
                    progress == null -> cancelSelection()
                }
            }, backEnabled = !archiving) {
            if (importing == null && !selectMode && !archiving) {
                TextButton(onClick = { picker.launch("image/*") }) { Text("Import") }
                TextButton(enabled = photos.isNotEmpty(), onClick = {
                    selecting = true
                    batchMessage = null
                }) { Text("Select") }
                Box {
                    TextButton(onClick = { libraryMenuExpanded = true }) { Text("More") }
                    DropdownMenu(expanded = libraryMenuExpanded, onDismissRequest = { libraryMenuExpanded = false }) {
                        PhotoSortMode.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                trailingIcon = if (sortMode == option) {
                                    { Text("✓", Modifier.semantics { contentDescription = "Current sort order" }) }
                                } else null,
                                onClick = {
                                    sortMode = option
                                    libraryMenuExpanded = false
                                }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Backup & restore") }, onClick = {
                            libraryMenuExpanded = false
                            showBackupOptions = true
                        })
                    }
                }
            } else if (selectMode && progress == null) {
                TextButton(enabled = pending.isNotEmpty(), onClick = ::exportSelected) { Text("Export") }
                TextButton(enabled = pending.size in 2..BestShot.MaxPhotos && importing == null && !archiving,
                    onClick = { comparePhotos = pending.toList() }) { Text("Compare") }
            } else if (progress != null) {
                TextButton(enabled = !stopBatch, onClick = operations::stopBatch) { Text("Stop") }
            }
        }
        if (selectMode && progress == null) {
            Text("Select 2–6 similar photos to compare original tones.", style = MaterialTheme.typography.bodySmall)
        }
        if (!selectMode && importing == null) {
            Text("Local library · Uninstalling Aperture removes its photos.",
                modifier = Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodySmall)
        }
        if (archiveOperation != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(archiveOperation, modifier = Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall)
        }
        operations.archiveMessage?.let { message ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(message, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = operations::dismissArchiveMessage) { Text("Dismiss") }
            }
        }
        if (progress != null) {
            LinearProgressIndicator(progress = { progress.completed.toFloat() / progress.total }, Modifier.fillMaxWidth())
            Text(if (stopBatch) "Stopping after the current photo…" else
                "Processed ${progress.completed} of ${progress.total}",
                modifier = Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !favoritesOnly, enabled = !selectMode && !archiving,
                onClick = { favoritesOnly = false }, label = { Text("All") })
            FilterChip(selected = favoritesOnly, enabled = !selectMode && !archiving,
                onClick = { favoritesOnly = true }, label = { Text("Favorites") })
            FilterChip(selected = selectedRollId != null, enabled = !selectMode && !archiving && importing == null,
                onClick = { showRollPicker = true }, label = { Text(selectedRoll?.name ?: "Film rolls") })
            if (selectedRoll != null) TextButton(enabled = !selectMode && !archiving && importing == null,
                onClick = { showContactSheet = true }) { Text("Contact sheet") }
        }
        batchMessage?.let {
            Text(it, modifier = Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall)
        }
        if (importing != null) {
            LinearProgressIndicator(progress = { importing.completed.toFloat() / importing.total }, Modifier.fillMaxWidth())
            Text(if (importing.stopping) "Stopping after the current photo…" else
                "Importing · ${importing.completed} of ${importing.total} processed",
                modifier = Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall)
        }
        if (visiblePhotos.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (selectedRoll != null) "No matching photos in this roll." else if (favoritesOnly) "No favorite photos yet." else "Take or import a photo to get started.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(112.dp),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(visiblePhotos, key = { it.file.name }) { photo ->
                    val name = photo.file.name
                    val checked = name in selected
                    val tile = Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                    val interaction = if (selectMode) {
                        tile.toggleable(value = checked, enabled = progress == null) {
                            selected = if (it) selected + name else selected - name
                        }
                    } else {
                        tile.clickable(enabled = importing == null && !archiving, onClickLabel = "Edit photo") { open(photo) }
                    }
                    Box(interaction) {
                        PhotoThumbnail(photo, library, Modifier.fillMaxSize(), "${photo.film.title} photo")
                        if (selectMode && checked) {
                            Box(Modifier.matchParentSize().border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)))
                            Surface(
                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text("✓", modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    color = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportResultsDialog(result: ImportResult, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Import results") },
        text = {
            val error = result.error
            if (error != null) {
                Text(error)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(buildString {
                        append("${result.imported} imported")
                        if (result.failed > 0) append(" · ${result.failed} failed")
                        if (result.skipped > 0) append(" · ${result.skipped} skipped")
                    })
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(result.outcomes.size) { index ->
                            val outcome = result.outcomes[index]
                            Column {
                                Text(outcome.name, style = MaterialTheme.typography.labelLarge)
                                Text(outcome.error ?: "Imported",
                                    color = if (outcome.error == null) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } }
    )
}

private val SelectionSaver = listSaver<List<String>, String>(save = { it }, restore = { it })

@Composable
fun PhotoThumbnail(photo: Photo, library: PhotoLibrary, modifier: Modifier, description: String?) {
    var thumbnail by remember(photo, library) { mutableStateOf<ThumbnailPreview?>(null) }
    LaunchedEffect(photo, library) {
        thumbnail = library.thumbnailPreview(photo)
    }
    Box(modifier.background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
        val preview = thumbnail
        val bitmap = preview?.bitmap
        if (bitmap != null) {
            val image = remember(bitmap) { bitmap.asImageBitmap() }
            Image(image, description, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (preview != null) {
            Text("Preview unavailable", Modifier.padding(6.dp)
                .semantics { if (description != null) contentDescription = "$description, preview unavailable" },
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun EditorScreen(
    photo: Photo,
    operations: PhotoOperations,
    back: () -> Unit,
    onDeleted: () -> Unit,
    startWithAutoEnhance: Boolean = false,
    onAutoEnhancePromptConsumed: () -> Unit = {}
) {
    val library = operations.library
    var isFavorite by remember(photo, library) { mutableStateOf(photo.file.name in library.favoriteNames()) }
    val context = LocalContext.current
    var showPhotoInfo by rememberSaveable(photo.file.name) { mutableStateOf(false) }
    var photoInfo by remember(photo.file) { mutableStateOf<PhotoInformation?>(null) }
    LaunchedEffect(photo.file) {
        photoInfo = withContext(Dispatchers.IO) { runCatching { readPhotoInformation(photo.file) }.getOrNull() }
    }
    val scope = rememberCoroutineScope()
    val original = remember(photo) { Recipe(photo.film) }
    var history by rememberSaveable(photo.file.name, stateSaver = EditHistorySaver) {
        mutableStateOf(EditHistory(original))
    }
    var editsLoaded by rememberSaveable(photo.file.name) { mutableStateOf(false) }
    var lastSaved by rememberSaveable(photo.file.name, stateSaver = EditHistorySaver) {
        mutableStateOf(EditHistory(original))
    }
    var savedByUser by rememberSaveable(photo.file.name) { mutableStateOf(false) }
    var confirmLeave by rememberSaveable(photo.file.name) { mutableStateOf(false) }
    var savedEditProblem by rememberSaveable(photo.file.name) { mutableStateOf<SavedEditProblem?>(null) }
    var confirmReplacement by remember { mutableStateOf(false) }
    var saving by remember(photo) { mutableStateOf(false) }
    var draft by remember(photo) { mutableStateOf<Recipe?>(null) }
    var selectedTool by rememberSaveable { mutableStateOf("Exposure") }
    var selectedMask by rememberSaveable { mutableStateOf(0) }
    var showMaskOverlay by rememberSaveable { mutableStateOf(true) }
    var moveMask by rememberSaveable { mutableStateOf(false) }
    val recipe = draft ?: history.current
    fun commit(edit: Recipe) {
        history = history.commit(edit)
        draft = null
    }
    val loaded by loadedPhoto(photo, 1400)
    val source = loaded?.getOrNull()
    var curveDraft by remember(photo) { mutableStateOf<RgbCurves?>(null) }
    val previewRecipe = if (savedEditProblem != null) Recipe() else curveDraft?.let { recipe.copy(curves = it) } ?: recipe
    val rendered by key(previewRecipe.crop, previewRecipe.quarterTurns) { renderedPhoto(source, previewRecipe) }
    val preview = rendered?.getOrNull()
    var showBefore by rememberSaveable(photo.file.name) { mutableStateOf(false) }
    var compareRequested by remember(photo) { mutableStateOf(false) }
    val baseline = previewRecipe.comparisonBaseline(photo.film)
    val before = when {
        baseline == Recipe() -> loaded
        compareRequested || showBefore -> key(baseline) { renderedPhoto(source, baseline).value }
        else -> null
    }
    val comparing = showBefore && editsLoaded && savedEditProblem == null
    val displayed = if (comparing) before else rendered
    val displayedImage = displayed?.getOrNull()
    val inspection = remember(photo, previewRecipe.crop, previewRecipe.quarterTurns) { EditorInspectionState() }
    var showHistogram by rememberSaveable { mutableStateOf(false) }
    var showReview by rememberSaveable(photo.file.name) { mutableStateOf(false) }
    var showEnhance by remember(photo.file.name) { mutableStateOf(false) }
    LaunchedEffect(startWithAutoEnhance, editsLoaded, source) {
        if (startWithAutoEnhance && editsLoaded) {
            if (source != null && savedEditProblem == null) showEnhance = true
            onAutoEnhancePromptConsumed()
        }
    }
    if (showReview) {
        val reviewImage = displayedImage
        if (reviewImage != null) PhotoReviewDialog(reviewImage,
            if (comparing) "Before-edit preview" else "Displayed photo preview", dismiss = { showReview = false })
        else LaunchedEffect(Unit) { showReview = false }
    }
    val currentExport = operations.editorExport?.takeIf { it.photo == photo }
    val exportRecipe = if (savedEditProblem == null) recipe else Recipe()
    val shareUri = currentExport?.result?.matching(exportRecipe)
    val smallerExport = currentExport?.smallerEdge
    var showExportOptions by rememberSaveable(photo.file.name) { mutableStateOf(false) }
    val exporting = currentExport?.running == true
    var deleting by remember(photo) { mutableStateOf(false) }
    if (showEnhance && source != null && editsLoaded && savedEditProblem == null &&
        draft == null && curveDraft == null && !saving && !exporting && !deleting) {
        val baseRecipe = history.current
        AutoEnhanceDialog(source, baseRecipe, dismiss = { showEnhance = false }) { enhanced ->
            if (history.current == baseRecipe) {
                commit(enhanced)
                showBefore = false
            }
            showEnhance = false
        }
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(photo.file.name, library, editsLoaded) {
        if (!editsLoaded) {
            try {
                withContext(Dispatchers.IO) { library.loadEdits(photo) }?.let {
                    history = it
                    lastSaved = it
                }
                savedEditProblem = null
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: SavedEditException) {
                savedEditProblem = failure.problem
            } catch (_: Exception) {
                savedEditProblem = SavedEditProblem.UNREADABLE
            }
            editsLoaded = true
        }
    }
    fun requestBack() {
        if (saving || deleting || exporting) return
        if (history.differsFrom(lastSaved, draft)) confirmLeave = true else back()
    }

    fun save(replace: SavedEditProblem? = null, leave: Boolean = false) {
        val snapshot = draft?.let(history::commit) ?: history
        if (leave) {
            history = snapshot
            draft = null
        }
        saving = true
        message = "Saving edits…"
        scope.launch {
            try {
                withContext(Dispatchers.IO) { library.saveEdits(photo, snapshot, replace) }
                savedEditProblem = null
                lastSaved = snapshot
                savedByUser = true
                message = null
                if (leave && !history.differsFrom(snapshot, draft)) back()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: SavedEditException) {
                savedEditProblem = failure.problem
                message = "The existing edit file was preserved."
            } catch (_: Exception) {
                message = "Edits could not be saved. Try again."
            } finally {
                saving = false
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Unsaved edits") },
            text = { Text("Save this photo’s edit history before leaving Darkroom?") },
            confirmButton = {
                TextButton(enabled = savedEditProblem == null, onClick = {
                    confirmLeave = false
                    save(leave = true)
                }) { Text("Save and leave") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmLeave = false }) { Text("Stay") }
                    TextButton(onClick = { confirmLeave = false; back() }) { Text("Discard") }
                }
            }
        )
    }

    if (confirmReplacement) {
        AlertDialog(
            onDismissRequest = { confirmReplacement = false },
            title = { Text("Replace saved edits?") },
            text = { Text("This will replace the unreadable edit history for this photo. The original photo is preserved.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReplacement = false
                    savedEditProblem?.let { save(it) }
                }) { Text("Replace") }
            },
            dismissButton = { TextButton(onClick = { confirmReplacement = false }) { Text("Cancel") } }
        )
    }

    BackHandler(onBack = ::requestBack)
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) confirmDelete = false },
            title = { Text("Delete photo?") },
            text = { Text("This permanently removes the original photo and its saved Darkroom edits from Aperture.") },
            confirmButton = {
                TextButton(enabled = !deleting, onClick = {
                    confirmDelete = false
                    deleting = true
                    message = null
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { library.delete(photo) }
                            onDeleted()
                        } catch (failure: CancellationException) {
                            throw failure
                        } catch (_: Exception) {
                            message = "The photo could not be deleted. Try again."
                        } finally {
                            deleting = false
                        }
                    }
                }) { Text(if (deleting) "Deleting…" else "Delete") }
            },
            dismissButton = {
                TextButton(enabled = !deleting, onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
    curveDraft?.let { curves ->
        EditorCurves(curves, preview, { curveDraft = it }, { curveDraft = null }) {
            commit(recipe.copy(curves = curves))
            curveDraft = null
        }
    }
    var showPresets by remember { mutableStateOf(false) }
    if (showPresets) {
        AnalogPresets(library.presets, recipe, { showPresets = false }) { edit ->
            commit(edit)
            showPresets = false
        }
    }
    var cropping by rememberSaveable(photo.file.name) { mutableStateOf(false) }
    if (cropping) {
        val fullRecipe = recipe.copy(crop = CropWindow.Full)
        val fullPreview by renderedPhoto(source, fullRecipe)
        var originalSize by remember(photo, recipe.quarterTurns) { mutableStateOf<Result<ImageSize>?>(null) }
        LaunchedEffect(photo, recipe.quarterTurns) {
            originalSize = withContext(Dispatchers.IO) {
                try {
                    Result.success(library.exportDimensions(photo, fullRecipe))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Result.failure(failure)
                } catch (failure: OutOfMemoryError) {
                    Result.failure(failure)
                }
            }
        }
        EditorCrop(fullPreview, originalSize, recipe.crop, { cropping = false }) { crop ->
            commit(recipe.copy(crop = crop))
            cropping = false
        }
    }

    fun startExport(snapshot: Recipe, settings: ExportSettings) {
        if (exporting || saving || deleting) return
        message = null
        operations.export(photo, snapshot, settings)
    }

    if (showExportOptions && !exporting) {
        ExportOptions(library, listOf(photo), exportRecipe, { showExportOptions = false }) { settings ->
            showExportOptions = false
            startExport(exportRecipe, settings)
        }
    }

    smallerExport?.let { edge ->
        val failedExport = checkNotNull(currentExport)
        AlertDialog(
            onDismissRequest = { operations.dismissExportOffer() },
            title = { Text("Export a smaller JPEG?") },
            text = { Text("The requested size needs more memory. Export up to $edge px on the finished crop’s longest edge at quality ${failedExport.settings.quality}?") },
            confirmButton = {
                TextButton(onClick = { startExport(failedExport.snapshot, failedExport.settings.copy(longEdge = edge)) }) { Text("Export smaller") }
            },
            dismissButton = {
                TextButton(onClick = { operations.dismissExportOffer() }) { Text("Cancel") }
            }
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val compact = maxHeight < 520.dp || LocalDensity.current.fontScale >= 1.5f
    val previewHeight = (maxHeight * .48f).coerceIn(120.dp, 300.dp)
    val editorLayout = Modifier.fillMaxSize().padding(horizontal = 16.dp)
    Column(if (compact) editorLayout.verticalScroll(rememberScrollState()) else editorLayout) {
        var photoMenuExpanded by remember { mutableStateOf(false) }
        val busy = saving || exporting || deleting
        ScreenHeader("Darkroom", "Library", ::requestBack) {
            TextButton(enabled = source != null && editsLoaded && savedEditProblem == null && !busy &&
                draft == null && curveDraft == null, onClick = { showEnhance = true }) { Text("Enhance") }
            TextButton(enabled = editsLoaded && source != null && !busy, onClick = { showExportOptions = true }) {
                Text(if (savedEditProblem == null) "Export" else "Export original")
            }
            shareUri?.let { uri ->
                TextButton(enabled = !busy, onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { context.startActivity(Intent.createChooser(send, "Share photo")) }
                        .onFailure { message = "Could not open sharing. Find the JPEG in Pictures/Aperture." }
                }) { Text("Share") }
            }
            Box {
                TextButton(onClick = { photoMenuExpanded = true }) { Text("More") }
                DropdownMenu(expanded = photoMenuExpanded, onDismissRequest = { photoMenuExpanded = false }) {
                    DropdownMenuItem(text = { Text(if (showPhotoInfo) "Hide photo info" else "Photo info") }, onClick = {
                        photoMenuExpanded = false
                        showPhotoInfo = !showPhotoInfo
                    })
                    DropdownMenuItem(text = { Text("Review photo") }, enabled = displayedImage != null && editsLoaded &&
                        !busy && draft == null && curveDraft == null, onClick = {
                        photoMenuExpanded = false
                        showReview = true
                    })
                    DropdownMenuItem(text = { Text(if (isFavorite) "Remove from favorites" else "Add to favorites") },
                        enabled = !busy, onClick = {
                            photoMenuExpanded = false
                            val next = !isFavorite
                            runCatching { library.setFavorite(photo, next) }
                                .onSuccess { isFavorite = next; operations.libraryChanged() }
                                .onFailure { message = "Favorite could not be updated." }
                        })
                    DropdownMenuItem(text = { Text("Delete photo") }, enabled = !busy, onClick = {
                        photoMenuExpanded = false
                        confirmDelete = true
                    })
                }
            }
        }

        if (showPhotoInfo) {
            if (photoInfo == null) {
                Text("Reading photo information…", modifier = Modifier.padding(vertical = 8.dp))
            } else {
                PhotoInfoPanel(photoInfo!!)
            }
        }

        if (editsLoaded) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (savedEditProblem == null) {
                    FilterChip(selected = showBefore, enabled = showBefore || preview != null, onClick = {
                        compareRequested = true
                        showBefore = !showBefore
                    }, label = {
                        Text(when {
                            !showBefore -> "Before"
                            photo.film == Film.CLEAN -> "Before · original tones"
                            else -> "Before · ${photo.film.title}"
                        })
                    })
                }
                val aspect = displayedImage?.let { it.width.toFloat() / it.height }
                val zoom = inspection.transform.zoom
                TextButton(enabled = aspect != null && zoom > 1f,
                    onClick = { aspect?.let { inspection.move(it, .5f) } },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(48.dp).semantics { contentDescription = "Zoom out" }) { Text("−") }
                TextButton(enabled = aspect != null && zoom < InspectionTransform.MaxZoom,
                    onClick = { aspect?.let { inspection.move(it, 2f) } },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(48.dp).semantics { contentDescription = "Zoom in" }) { Text("+") }
                TextButton(enabled = zoom > 1f, onClick = inspection::reset,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(48.dp).semantics { contentDescription = "Reset photo zoom to fit" }) { Text("Fit") }
                Text("${"%.1f".format(zoom)}× preview", style = MaterialTheme.typography.labelMedium)
            }
        }

        Box((if (compact) Modifier.height(previewHeight) else Modifier.weight(1f))
            .fillMaxWidth().onSizeChanged(inspection::resize).clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
            val image = displayedImage
            when {
                image != null -> InspectablePhoto(image, if (comparing) "Before edits" else "Edited photo", inspection)
                loaded?.isFailure == true -> Text("This photo could not be opened.", color = MaterialTheme.colorScheme.error)
                displayed?.isFailure == true -> Text(
                    if (comparing) "Before preview unavailable." else "This edit could not be previewed.",
                    color = MaterialTheme.colorScheme.error
                )
                else -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            }
            if (image != null && !comparing && selectedTool == "Masks" && showMaskOverlay &&
                inspection.transform.zoom == 1f) {
                recipe.localAdjustments.getOrNull(selectedMask.coerceIn(0, (recipe.localAdjustments.size - 1).coerceAtLeast(0)))?.let { a ->
                    val maskIndex = selectedMask.coerceIn(0, recipe.localAdjustments.lastIndex)
                    val gesture = if (moveMask && !busy) Modifier.pointerInput(photo, maskIndex, image.width, image.height) {
                        val scale = minOf(size.width.toFloat() / image.width, size.height.toFloat() / image.height)
                        val w = image.width * scale
                        val h = image.height * scale
                        val left = (size.width - w) / 2f
                        val top = (size.height - h) / 2f
                        var moveEnd = false
                        var resizeAxis = 0
                        var active = false
                        detectDragGestures(
                            onDragStart = { pos ->
                                active = draft == null && w > 0f && h > 0f
                                val m = history.current.localAdjustments.getOrNull(maskIndex)?.mask
                                resizeAxis = 0
                                if (m is LocalMask.Radial) {
                                    val dx = pos.x - (left + m.centerX * w)
                                    val dy = pos.y - (top + m.centerY * h)
                                    val tolerance = 24.dp.toPx()
                                    if (kotlin.math.abs(dx - m.radiusX * w) <= tolerance && kotlin.math.abs(dy) <= tolerance) resizeAxis = 1
                                    else if (kotlin.math.abs(dy - m.radiusY * h) <= tolerance && kotlin.math.abs(dx) <= tolerance) resizeAxis = 2
                                }
                                if (m is LocalMask.Linear) {
                                    val x = (pos.x - left) / w
                                    val y = (pos.y - top) / h
                                    fun distance(px: Float, py: Float) = (px - x) * (px - x) * w * w + (py - y) * (py - y) * h * h
                                    moveEnd = distance(m.endX, m.endY) < distance(m.startX, m.startY)
                                }
                            },
                            onDragEnd = { if (active) draft?.let(::commit); active = false },
                            onDragCancel = { if (active) draft = null; active = false }
                        ) { change, _ ->
                            if (active) {
                                change.consume()
                                val base = draft ?: history.current
                                val list = base.localAdjustments.toMutableList()
                                val old = list.getOrNull(maskIndex)
                                if (old != null) {
                                    val x = ((change.position.x - left) / w).coerceIn(0f, 1f)
                                    val y = ((change.position.y - top) / h).coerceIn(0f, 1f)
                                    val mask = when (val m = old.mask) {
                                        is LocalMask.Radial -> when (resizeAxis) {
                                            1 -> m.copy(radiusX = kotlin.math.abs((change.position.x - left) / w - m.centerX).coerceIn(.01f, 2f))
                                            2 -> m.copy(radiusY = kotlin.math.abs((change.position.y - top) / h - m.centerY).coerceIn(.01f, 2f))
                                            else -> m.copy(centerX = x, centerY = y)
                                        }
                                        is LocalMask.Linear -> runCatching {
                                            if (moveEnd) m.copy(endX = x, endY = y) else m.copy(startX = x, startY = y)
                                        }.getOrDefault(m)
                                    }
                                    list[maskIndex] = old.copy(mask = mask)
                                    draft = base.copy(localAdjustments = list.toList())
                                }
                            }
                        }
                    } else Modifier
                    androidx.compose.foundation.Canvas(Modifier.matchParentSize().then(gesture)) {
                        val scale = minOf(size.width / image.width, size.height / image.height)
                        val w = image.width * scale
                        val h = image.height * scale
                        val left = (size.width - w) / 2f
                        val top = (size.height - h) / 2f
                        fun point(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(left + x * w, top + y * h)
                        val color = androidx.compose.ui.graphics.Color.Cyan
                        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                        when (val m = a.mask) {
                            is LocalMask.Radial -> {
                                drawOval(color, topLeft = point(m.centerX - m.radiusX, m.centerY - m.radiusY),
                                    size = androidx.compose.ui.geometry.Size(2 * m.radiusX * w, 2 * m.radiusY * h), style = stroke)
                                val core = 1f - m.feather
                                if (core > 0f) {
                                    drawOval(color.copy(alpha = .75f),
                                        topLeft = point(m.centerX - m.radiusX * core, m.centerY - m.radiusY * core),
                                        size = androidx.compose.ui.geometry.Size(2 * m.radiusX * w * core, 2 * m.radiusY * h * core),
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx(),
                                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
                                }
                                drawCircle(color, radius = 4.dp.toPx(), center = point(m.centerX, m.centerY))
                                if (moveMask) {
                                    drawCircle(color, radius = 6.dp.toPx(), center = point(m.centerX + m.radiusX, m.centerY), style = stroke)
                                    drawCircle(color, radius = 6.dp.toPx(), center = point(m.centerX, m.centerY + m.radiusY), style = stroke)
                                }
                            }
                            is LocalMask.Linear -> {
                                val start = point(m.startX, m.startY)
                                val end = point(m.endX, m.endY)
                                drawLine(color, start, end, strokeWidth = 2.dp.toPx())
                                drawCircle(color, radius = 5.dp.toPx(), center = start)
                                drawCircle(color, radius = 5.dp.toPx(), center = end, style = stroke)
                            }
                        }
                    }
                }
            }
            if (image != null && showHistogram) {
                EditorHistogram(image, Modifier.align(Alignment.BottomEnd).padding(8.dp))
            }
        }

        savedEditProblem?.let { problem ->
            val explanation = when (problem) {
                SavedEditProblem.CORRUPT -> "Saved edits are damaged."
                SavedEditProblem.UNSUPPORTED -> "These saved edits use a format this version cannot open."
                SavedEditProblem.UNREADABLE -> "Saved edits could not be read."
            }
            Text("$explanation You can export the original.", modifier = Modifier.padding(vertical = 8.dp))
            if (problem == SavedEditProblem.UNREADABLE) {
                TextButton(onClick = { editsLoaded = false }) { Text("Retry saved edits") }
            } else {
                TextButton(enabled = !saving && !exporting && !deleting, onClick = { confirmReplacement = true }) {
                    Text("Replace saved edits")
                }
            }
        }
        if (editsLoaded && savedEditProblem == null) Column(Modifier.padding(top = 6.dp)) {
            FilmPicker(recipe.film) { if (recipe.film != it) commit(recipe.copy(film = it, vignette = it.vignette)) }
            val controls = listOf(
                EditControl("Exposure", recipe.exposure, -2f..2f) { draft = (draft ?: history.current).copy(exposure = it) },
                EditControl("Contrast", recipe.contrast, -0.5f..0.5f) { draft = (draft ?: history.current).copy(contrast = it) },
                EditControl("Color", recipe.saturation, -1f..1f) { draft = (draft ?: history.current).copy(saturation = it) },
                EditControl("Warmth", recipe.warmth, -1f..1f) { draft = (draft ?: history.current).copy(warmth = it) },
                EditControl("Tint", recipe.tint, -1f..1f) { draft = (draft ?: history.current).copy(tint = it) },
                EditControl("Vignette", recipe.vignette, 0f..1f) { draft = (draft ?: history.current).copy(vignette = it) },
                EditControl("Grain", recipe.grainIntensity, 0f..1f) { draft = (draft ?: history.current).copy(grainIntensity = it) },
                EditControl("Grain size", recipe.grainSize, 0f..1f) { draft = (draft ?: history.current).copy(grainSize = it) },
                EditControl("Bloom", recipe.bloom, 0f..1f) { draft = (draft ?: history.current).copy(bloom = it) },
                EditControl("Halation", recipe.halation, 0f..1f) { draft = (draft ?: history.current).copy(halation = it) },
                EditControl("Denoise", recipe.noiseReduction, 0f..1f) { draft = (draft ?: history.current).copy(noiseReduction = it) },
                EditControl("Sharpen", recipe.sharpening, 0f..1f) { draft = (draft ?: history.current).copy(sharpening = it) }
            )
            val tool = controls.firstOrNull { it.label == selectedTool }
            var selectedBand by rememberSaveable { mutableStateOf(HueBand.RED.name) }
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(controls.size) { index ->
                    val option = controls[index]
                    FilterChip(selected = selectedTool == option.label, onClick = { selectedTool = option.label },
                        label = { Text(option.label, fontSize = 11.sp) })
                }
                item { FilterChip(selected = selectedTool == "Masks", enabled = draft == null, onClick = { selectedTool = "Masks" }, label = { Text("Masks") }) }
                item { FilterChip(selected = selectedTool == "Light leak", enabled = draft == null, onClick = { selectedTool = "Light leak" }, label = { Text("Light leak") }) }
                item { FilterChip(selected = selectedTool == "HSL", onClick = { selectedTool = "HSL" }, label = { Text("HSL") }) }
            }
            if (tool != null) LabeledEditSlider(tool.label, tool.value, tool.range, tool.change,
                onFinished = { draft?.let(::commit) })
            if (selectedTool == "Light leak") {
                val leak = recipe.lightLeak
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (edge in com.aperture.photo.imaging.LeakEdge.entries) {
                        FilterChip(selected = leak.edge == edge, enabled = draft == null,
                            onClick = { commit(recipe.copy(lightLeak = leak.copy(edge = edge))) },
                            label = { Text(edge.name.lowercase().replaceFirstChar { it.uppercase() }) })
                    }
                }
                LabeledEditSlider("Leak intensity", leak.intensity, 0f..1f,
                    { v -> val base = draft ?: history.current; draft = base.copy(lightLeak = base.lightLeak.copy(intensity = v)) },
                    onFinished = { draft?.let(::commit) })
                LabeledEditSlider("Leak spread", leak.spread, .05f..1f,
                    { v -> val base = draft ?: history.current; draft = base.copy(lightLeak = base.lightLeak.copy(spread = v)) },
                    onFinished = { draft?.let(::commit) })
                TextButton(enabled = draft == null && leak != com.aperture.photo.imaging.LightLeak(),
                    onClick = { commit(recipe.copy(lightLeak = com.aperture.photo.imaging.LightLeak())) }) { Text("Reset light leak") }
            }
            if (selectedTool == "HSL") {
                val band = HueBand.valueOf(selectedBand)
                val adjustment = recipe.hsl[band] ?: HslAdjustment()
                fun update(transform: (HslAdjustment) -> HslAdjustment) {
                    val base = draft ?: history.current
                    val next = transform(base.hsl[band] ?: HslAdjustment())
                    draft = base.copy(hsl = if (next == HslAdjustment()) base.hsl - band else base.hsl + (band to next))
                }
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(HueBand.entries.size) { index ->
                        val option = HueBand.entries[index]
                        FilterChip(selected = option == band, enabled = draft == null,
                            onClick = { selectedBand = option.name },
                            label = { Text(option.name.lowercase().replaceFirstChar { it.uppercase() }) })
                    }
                }
                LabeledEditSlider("Hue", adjustment.hue, -1f..1f, { value -> update { it.copy(hue = value) } }, onFinished = { draft?.let(::commit) })
                LabeledEditSlider("Saturation", adjustment.saturation, -1f..1f, { value -> update { it.copy(saturation = value) } }, onFinished = { draft?.let(::commit) })
                LabeledEditSlider("Luminance", adjustment.luminance, -1f..1f, { value -> update { it.copy(luminance = value) } }, onFinished = { draft?.let(::commit) })
                TextButton(enabled = draft == null && band in recipe.hsl, onClick = { commit(recipe.copy(hsl = recipe.hsl - band)) }) { Text("Reset channel") }
                TextButton(enabled = draft == null && recipe.hsl.isNotEmpty(), onClick = { commit(recipe.copy(hsl = emptyMap())) }) { Text("Reset HSL") }
            }
            if (selectedTool == "Masks") {
                TextButton(onClick = { showMaskOverlay = !showMaskOverlay }) { Text(if (showMaskOverlay) "Hide mask outline" else "Show mask outline") }
                if (showMaskOverlay && inspection.transform.zoom != 1f) Text("Fit photo to see mask outline")
                TextButton(enabled = draft == null, onClick = { moveMask = !moveMask; if (moveMask) { showMaskOverlay = true; inspection.reset() } }) { Text(if (moveMask) "Finish moving mask" else "Move mask on photo") }
                if (moveMask) Text("Drag to move the radial centre or nearest gradient endpoint. Drag radial edge handles to resize.")
                val masks = recipe.localAdjustments
                val index = selectedMask.coerceIn(0, (masks.size - 1).coerceAtLeast(0))
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(enabled = draft == null && masks.size < 8, onClick = {
                        selectedMask = masks.size
                        commit(recipe.copy(localAdjustments = masks + LocalAdjustment(LocalMask.Radial(.5f, .5f, .35f, .35f))))
                    }) { Text("Add radial") }
                    TextButton(enabled = draft == null && masks.size < 8, onClick = {
                        selectedMask = masks.size
                        commit(recipe.copy(localAdjustments = masks + LocalAdjustment(LocalMask.Linear(.5f, 0f, .5f, 1f))))
                    }) { Text("Add linear") }
                }
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(masks.size) { i ->
                        FilterChip(selected = i == index, enabled = draft == null, onClick = { selectedMask = i },
                            label = { Text("${i + 1} · " + if (masks[i].mask is LocalMask.Radial) "Radial" else "Linear") })
                    }
                }
                masks.getOrNull(index)?.let { adjustment ->
                    if (showMaskOverlay && adjustment.mask is LocalMask.Radial) Text("Dashed outline: feather transition begins. Solid outline: transition ends.")
                    fun update(transform: (LocalAdjustment) -> LocalAdjustment) {
                        val base = draft ?: history.current
                        val list = base.localAdjustments.toMutableList()
                        if (index in list.indices) {
                            list[index] = transform(list[index])
                            draft = base.copy(localAdjustments = list.toList())
                        }
                    }
                    var showGeometry by rememberSaveable { mutableStateOf(false) }
                    TextButton(onClick = { showGeometry = !showGeometry }, enabled = draft == null) {
                        Text(if (showGeometry) "Hide mask geometry" else "Position and size")
                    }
                    if (showGeometry) {
                        fun geometry(transform: (LocalMask) -> LocalMask) {
                            update { it.copy(mask = transform(it.mask)) }
                        }
                        when (val m = adjustment.mask) {
                            is LocalMask.Radial -> {
                                LabeledEditSlider("Center X", m.centerX, 0f..1f, { v -> geometry { (it as LocalMask.Radial).copy(centerX = v) } }, onFinished = { draft?.let(::commit) })
                                LabeledEditSlider("Center Y", m.centerY, 0f..1f, { v -> geometry { (it as LocalMask.Radial).copy(centerY = v) } }, onFinished = { draft?.let(::commit) })
                                LabeledEditSlider("Radius X", m.radiusX, .01f..2f, { v -> geometry { (it as LocalMask.Radial).copy(radiusX = v) } }, onFinished = { draft?.let(::commit) })
                                LabeledEditSlider("Radius Y", m.radiusY, .01f..2f, { v -> geometry { (it as LocalMask.Radial).copy(radiusY = v) } }, onFinished = { draft?.let(::commit) })
                                LabeledEditSlider("Feather", m.feather, .01f..1f, { v -> geometry { (it as LocalMask.Radial).copy(feather = v) } }, onFinished = { draft?.let(::commit) })
                            }
                            is LocalMask.Linear -> {
                                fun endpoint(transform: (LocalMask.Linear) -> LocalMask.Linear) {
                                    geometry { old -> runCatching { transform(old as LocalMask.Linear) }.getOrDefault(old) }
                                }
                                LabeledEditSlider("Start X", m.startX, 0f..1f, { v -> endpoint { it.copy(startX = v) } }, onFinished = { draft?.let(::commit) })
                                LabeledEditSlider("Start Y", m.startY, 0f..1f, { v -> endpoint { it.copy(startY = v) } }, onFinished = { draft?.let(::commit) })
                                LabeledEditSlider("End X", m.endX, 0f..1f, { v -> endpoint { it.copy(endX = v) } }, onFinished = { draft?.let(::commit) })
                                LabeledEditSlider("End Y", m.endY, 0f..1f, { v -> endpoint { it.copy(endY = v) } }, onFinished = { draft?.let(::commit) })
                            }
                        }
                    }
                    LabeledEditSlider("Local exposure", adjustment.exposure, -2f..2f, { v -> update { it.copy(exposure = v) } }, onFinished = { draft?.let(::commit) })
                    LabeledEditSlider("Local contrast", adjustment.contrast, -.7f..1f, { v -> update { it.copy(contrast = v) } }, onFinished = { draft?.let(::commit) })
                    LabeledEditSlider("Local saturation", adjustment.saturation, -1f..1f, { v -> update { it.copy(saturation = v) } }, onFinished = { draft?.let(::commit) })
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(enabled = draft == null, onClick = {
                            update { a -> a.copy(mask = when (val m = a.mask) {
                                is LocalMask.Radial -> m.copy(inverted = !m.inverted)
                                is LocalMask.Linear -> m.copy(inverted = !m.inverted)
                            }) }
                            draft?.let(::commit)
                        }) { Text("Invert") }
                        TextButton(enabled = draft == null, onClick = {
                            commit(recipe.copy(localAdjustments = masks.filterIndexed { i, _ -> i != index }))
                        }) { Text("Delete mask") }
                    }
                }
            }
            if (tool?.label == "Denoise") Text(
                "Denoise can soften fine texture. Compare the preview at full zoom before applying.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (tool?.label == "Sharpen") Text(
                "Sharpening can emphasize noise and artifacts; it cannot restore missing detail.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(enabled = source != null && !saving && !exporting && draft == null,
                    onClick = { save() }) { Text(if (saving) "Saving…" else "Save edits") }
                TextButton(enabled = preview != null, onClick = { showHistogram = !showHistogram }) {
                    Text(if (showHistogram) "Hide histogram" else "Histogram")
                }
                TextButton(enabled = source != null && draft == null, onClick = { cropping = true }) { Text("Crop") }
                TextButton(enabled = source != null && draft == null, onClick = { curveDraft = recipe.curves }) { Text("Curves") }
                TextButton(enabled = source != null && draft == null && !saving && !exporting && !deleting,
                    onClick = { showPresets = true }) { Text("Presets") }
                TextButton(enabled = history.canUndo && draft == null, onClick = { history = history.undo() }) {
                    Text("Undo")
                }
                TextButton(enabled = history.canRedo && draft == null, onClick = { history = history.redo() }) {
                    Text("Redo")
                }
                TextButton(onClick = {
                    commit(recipe.copy(quarterTurns = (recipe.quarterTurns + 1) % 4, crop = recipe.crop.rotateClockwise()))
                }) { Text("Rotate") }
                TextButton(onClick = { commit(original) }) { Text("Reset") }
            }
        }
        val completion = when {
            shareUri != null -> "JPEG saved in Pictures/Aperture"
            savedByUser && !history.differsFrom(lastSaved, draft) -> "Edits saved"
            else -> null
        }
        if (source?.hasAlpha() == true) {
            Text("JPEG exports fill transparency with white.", style = MaterialTheme.typography.labelSmall)
        }
        (message ?: currentExport?.message ?: completion)?.let {
            Text(it, modifier = Modifier.padding(bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp)
        }
    }
    }
}

@Composable
internal fun LabeledEditSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit, onFinished: () -> Unit) {
    val display = String.format(java.util.Locale.getDefault(), "%.2f", value)
    Text("$label · $display", style = MaterialTheme.typography.bodySmall)
    Slider(value = value, onValueChange = onChange, valueRange = range,
        onValueChangeFinished = onFinished, modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = label
            stateDescription = display
        })
}

private data class EditControl(val label: String, val value: Float, val range: ClosedFloatingPointRange<Float>,
    val change: (Float) -> Unit)

private val EditHistorySaver = Saver<EditHistory, Any>(
    save = { EditHistoryCodec.encode(it) },
    restore = { (it as? String)?.let(EditHistoryCodec::decode) }
)

@Composable
private fun loadedPhoto(photo: Photo, maxEdge: Int): State<Result<Bitmap>?> {
    val result = remember(photo, maxEdge) { mutableStateOf<Result<Bitmap>?>(null) }
    LaunchedEffect(photo, maxEdge) {
        result.value = withContext(Dispatchers.IO) {
            runCatching { PhotoRenderer.decode(photo.file, maxEdge) }
        }
    }
    return result
}

@Composable
private fun renderedPhoto(source: Bitmap?, recipe: Recipe): State<Result<Bitmap>?> {
    val result = remember(source) { mutableStateOf<Result<Bitmap>?>(null) }
    LaunchedEffect(source, recipe) {
        if (source != null) {
            result.value = withContext(Dispatchers.Default) {
                runCatching { PhotoRenderer.render(source, recipe) }
            }
        }
    }
    return result
}

@Composable
private fun PhotoInfoPanel(info: PhotoInformation) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        PhotoInfoRow("Dimensions", info.dimensions)
        PhotoInfoRow("Format", info.format)
        PhotoInfoRow("File size", info.fileSize)
        PhotoInfoRow("File date", info.fileDate)
        PhotoInfoRow("Capture date", info.captureDate ?: "Unavailable")
        PhotoInfoRow("Exposure", info.exposure ?: "Unavailable")
        PhotoInfoRow("ISO", info.iso ?: "Unavailable")
        PhotoInfoRow("Aperture", info.aperture ?: "Unavailable")
        PhotoInfoRow("Focal length", info.focalLength ?: "Unavailable")
        PhotoInfoRow("Orientation", info.orientation ?: "Unavailable")
    }
}

@Composable
private fun PhotoInfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Text(value, fontSize = 12.sp)
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ScreenHeader(title: String, backLabel: String, onBack: () -> Unit, backEnabled: Boolean = true, action: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, enabled = backEnabled, contentPadding = PaddingValues(end = 10.dp)) { Text("‹ $backLabel") }
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f).semantics { heading() })
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) { action() }
    }
}
