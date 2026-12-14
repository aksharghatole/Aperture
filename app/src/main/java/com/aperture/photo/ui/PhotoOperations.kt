package com.aperture.photo.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aperture.photo.imaging.ExportMemoryException
import com.aperture.photo.imaging.ExportReceipt
import com.aperture.photo.imaging.ExportSettings
import com.aperture.photo.imaging.Film
import com.aperture.photo.imaging.ImageInputException
import com.aperture.photo.imaging.Recipe
import com.aperture.photo.library.Photo
import com.aperture.photo.library.BackupException
import com.aperture.photo.library.PhotoImport
import com.aperture.photo.library.PhotoImportException
import com.aperture.photo.library.PhotoLibrary
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class BatchProgress(val completed: Int, val total: Int, val stopping: Boolean = false)
internal data class BatchResult(val remaining: List<String>, val message: String)
internal data class ImportOutcome(val name: String, val photo: Photo? = null, val error: String? = null)
internal data class ImportResult(val outcomes: List<ImportOutcome>, val skipped: Int = 0, val error: String? = null) {
    val imported: Int get() = outcomes.count { it.photo != null }
    val failed: Int get() = outcomes.size - imported
    val openSingle: Photo? get() = outcomes.singleOrNull()?.photo?.takeIf { skipped == 0 }
}
internal enum class CaptureOutcome(val message: String) {
    SAVED("Photo saved to library"),
    AUTO_EDITED("Photo saved · auto edit applied"),
    NO_AUTO_EDIT("Photo saved · no tonal adjustment suggested"),
    AUTO_EDIT_FAILED("Photo saved · auto edit unavailable")
}
internal data class CompletedCapture(val photo: Photo, val outcome: CaptureOutcome)
internal data class EditorExport(
    val photo: Photo,
    val snapshot: Recipe,
    val settings: ExportSettings = ExportSettings(),
    val running: Boolean = true,
    val result: ExportReceipt<Uri>? = null,
    val smallerEdge: Int? = null,
    val message: String? = null
)

/** Retains in-process photo operations across Activity recreation. */
internal class PhotoOperations(application: Application) : AndroidViewModel(application) {
    val library = PhotoLibrary(application)
    private val rollManager = com.aperture.photo.library.VirtualFilmRollManager(
        com.aperture.photo.library.VirtualFilmRollStore(File(application.filesDir, "virtual-rolls.json")))
    var activeFilmRoll by mutableStateOf(runCatching { rollManager.active() }.getOrNull())
        private set
    var rollMessage by mutableStateOf<String?>(null)
        private set

    fun filmRolls(): List<com.aperture.photo.library.VirtualFilmRoll> = rollManager.rolls()

    fun startFilmRoll(name: String, film: Film, capacity: Int) {
        if (busy) return
        runCatching { rollManager.start(name, film, capacity) }
            .onSuccess { activeFilmRoll = it; rollMessage = null }
            .onFailure { rollMessage = "Could not start film roll" }
    }

    fun finishFilmRoll() {
        if (busy) return
        val roll = activeFilmRoll ?: return
        runCatching { rollManager.finish(roll.id) }
            .onSuccess { activeFilmRoll = null; rollMessage = null }
            .onFailure { rollMessage = "Could not finish film roll" }
    }

    var libraryRevision by mutableIntStateOf(0)
        private set
    var captureBusy by mutableStateOf(false)
        private set
    var captureMessage by mutableStateOf<String?>(null)
        private set
    private var lastCapture by mutableStateOf<CompletedCapture?>(null)
    val latestCapturedPhoto: Photo? get() = lastCapture?.photo
    val captureReview: CompletedCapture? get() = lastCapture?.takeIf { it.outcome.message == captureMessage }
    var editorExport by mutableStateOf<EditorExport?>(null)
        private set
    var batchProgress by mutableStateOf<BatchProgress?>(null)
        private set
    var batchResult by mutableStateOf<BatchResult?>(null)
        private set
    var importProgress by mutableStateOf<BatchProgress?>(null)
        private set
    var importResult by mutableStateOf<ImportResult?>(null)
        private set

    var archiveOperation by mutableStateOf<String?>(null)
        private set
    var archiveMessage by mutableStateOf<String?>(null)
        private set

    private val busy: Boolean get() = captureBusy || editorExport?.running == true ||
        batchProgress != null || importProgress != null || archiveOperation != null

    fun libraryChanged() { libraryRevision++ }

    fun clearCaptureMessage() { if (!captureBusy) captureMessage = null }

    fun dismissArchiveMessage() { archiveMessage = null }

    fun backupLibrary(uri: Uri) = runArchiveOperation("Creating backup…", restoring = false) {
        val count = library.backupLibrary(uri, rollManager.backupMetadata())
        "Backup saved · $count photos, saved edits and film rolls."
    }

    fun restoreLibrary(uri: Uri) = runArchiveOperation("Validating and restoring backup…", restoring = true) {
        val result = library.restoreLibrary(uri, rollManager::validateBackupMetadata)
        val rollCount = try {
            result.rollMetadata?.let(rollManager::restoreMetadata) ?: 0
        } catch (_: Exception) {
            return@runArchiveOperation "Restored ${result.restored} photos, but film roll metadata could not be saved. Existing files were not overwritten."
        }
        "Restored ${result.restored} photos · ${result.skipped} existing names skipped · $rollCount film rolls added. Existing photos and edits were not overwritten."
    }

    private fun runArchiveOperation(label: String, restoring: Boolean, task: () -> String) {
        if (busy) return
        archiveMessage = null
        archiveOperation = label
        viewModelScope.launch {
            try {
                archiveMessage = withContext(Dispatchers.IO) { task() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: BackupException) {
                archiveMessage = failure.message.orEmpty() + if (restoring) "" else " Discard any incomplete backup file."
            } catch (failure: ImageInputException) {
                archiveMessage = if (restoring) "A photo in the backup is not a supported still image. Nothing was restored."
                    else "Backup failed. Discard any incomplete backup file."
            } catch (_: Exception) {
                archiveMessage = if (restoring) "Restore failed. Check the backup file and free storage."
                    else "Backup failed. Check the destination and discard any incomplete backup file."
            } catch (_: OutOfMemoryError) {
                archiveMessage = if (restoring) "Not enough memory to validate this backup."
                    else "Backup failed. Discard any incomplete backup file."
            } finally {
                if (restoring) libraryChanged()
                archiveOperation = null
            }
        }
    }

    fun stopImport() {
        importProgress = importProgress?.copy(stopping = true)
    }

    fun consumeImportResult() {
        importResult = null
    }

    fun importPhotos(selection: List<Uri>) {
        if (busy || selection.isEmpty()) return
        val selected = selection.asSequence().distinct().take(PhotoImport.MaxFiles + 1).toList()
        if (selected.size > PhotoImport.MaxFiles) {
            importResult = ImportResult(emptyList(), error = "Select up to ${PhotoImport.MaxFiles} photos per import.")
            return
        }
        importResult = null
        importProgress = BatchProgress(0, selected.size)
        viewModelScope.launch {
            val outcomes = ArrayList<ImportOutcome>(selected.size)
            try {
                for ((index, uri) in selected.withIndex()) {
                    if (importProgress?.stopping == true) break
                    outcomes.add(withContext(Dispatchers.IO) { importOne(uri, index + 1) })
                    importProgress = importProgress?.copy(completed = outcomes.size)
                }
                importResult = ImportResult(outcomes.toList(), selected.size - outcomes.size)
            } finally {
                if (outcomes.any { it.photo != null }) libraryChanged()
                importProgress = null
            }
        }
    }

    private fun importOne(uri: Uri, number: Int): ImportOutcome {
        val source = library.importSource(uri, "Photo $number")
        return try {
            ImportOutcome(source.name, photo = library.import(uri, source))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: PhotoImportException) {
            ImportOutcome(source.name, error = failure.message ?: "Could not import this photo.")
        } catch (failure: ImageInputException) {
            ImportOutcome(source.name, error = failure.message ?: "Could not open this image.")
        } catch (_: Exception) {
            ImportOutcome(source.name, error = "Could not read or save this photo.")
        } catch (_: OutOfMemoryError) {
            ImportOutcome(source.name, error = "This image is too large to decode.")
        }
    }

    fun capture(film: Film, autoEdit: Boolean = false, request: (File, (Boolean) -> Unit) -> Unit) {
        if (busy) return
        val captureRoll = activeFilmRoll
        val captureFilm = captureRoll?.film ?: film
        val pending = try {
            library.beginCapture()
        } catch (_: Exception) {
            captureMessage = "Could not create a photo file"
            return
        }
        captureBusy = true
        captureMessage = "Saving photo…"
        var completed = false
        fun publish(photo: Photo, outcome: CaptureOutcome) {
            lastCapture = CompletedCapture(photo, outcome)
            captureMessage = outcome.message
            libraryChanged()
            captureBusy = false
        }
        fun complete(saved: Boolean) {
            if (completed) return
            completed = true
            if (!saved) {
                library.discardCapture(pending)
                captureMessage = "Capture interrupted or failed · try again"
                captureBusy = false
                return
            }
            val photo = runCatching { library.commitCapture(pending, captureFilm) }.getOrNull()
            if (photo == null) {
                captureMessage = "Could not save the photo"
                captureBusy = false
            } else {
                if (captureRoll != null) {
                    runCatching { rollManager.record(captureRoll.id, photo.file.name) }
                        .onSuccess { activeFilmRoll = it.takeIf { r -> r.canCapture }; rollMessage = if (it.canCapture) null else "Film roll complete" }
                        .onFailure { rollMessage = "Photo saved, but roll frame could not be recorded" }
                }
                if (!autoEdit) {
                publish(photo, CaptureOutcome.SAVED)
            } else {
                captureMessage = "Auto editing photo…"
                viewModelScope.launch {
                    try {
                        val applied = withContext(Dispatchers.IO) { library.applyCaptureAutoEdit(photo) }
                        publish(photo, if (applied) CaptureOutcome.AUTO_EDITED else CaptureOutcome.NO_AUTO_EDIT)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        publish(photo, CaptureOutcome.AUTO_EDIT_FAILED)
                    } catch (_: OutOfMemoryError) {
                        publish(photo, CaptureOutcome.AUTO_EDIT_FAILED)
                    }
                }
            }
        }
        }
        try {
            request(pending, ::complete)
        } catch (_: Exception) {
            complete(false)
        }
    }

    fun export(photo: Photo, snapshot: Recipe, settings: ExportSettings = ExportSettings()) {
        if (busy) return
        val started = EditorExport(photo, snapshot, settings, message =
            if (settings.longEdge == null) "Exporting full resolution…" else "Exporting JPEG up to ${settings.longEdge} px…")
        editorExport = started
        viewModelScope.launch {
            editorExport = try {
                val uri = withContext(Dispatchers.IO) { library.export(photo, snapshot, settings) }
                started.copy(running = false, result = ExportReceipt(snapshot, uri), message = null)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: ImageInputException) {
                started.copy(running = false, message = failure.message)
            } catch (failure: ExportMemoryException) {
                started.copy(running = false, smallerEdge = failure.suggestedMaxEdge,
                    message = if (failure.suggestedMaxEdge == null) "There is not enough memory to export this photo." else null)
            } catch (_: OutOfMemoryError) {
                started.copy(running = false,
                    message = "There is not enough memory at the selected export size. Choose a smaller size.")
            } catch (_: Exception) {
                started.copy(running = false, message = "Export failed. Check available storage and try again.")
            }
        }
    }

    fun dismissExportOffer() {
        editorExport = editorExport?.copy(smallerEdge = null)
    }

    fun stopBatch() {
        batchProgress = batchProgress?.copy(stopping = true)
    }

    fun consumeBatchResult() {
        batchResult = null
    }

    fun exportBatch(photos: List<Photo>, settings: ExportSettings = ExportSettings()) {
        if (busy || photos.isEmpty()) return
        batchResult = null
        batchProgress = BatchProgress(0, photos.size)
        viewModelScope.launch {
            val failures = arrayListOf<String>()
            var exported = 0
            var attempted = 0
            var memoryFailures = 0
            try {
                for (photo in photos) {
                    if (batchProgress?.stopping == true) break
                    try {
                        withContext(Dispatchers.IO) { library.exportSavedEdits(photo, settings) }
                        exported++
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (failure: Exception) {
                        if (failure is ExportMemoryException) memoryFailures++
                        failures.add(photo.file.name)
                    } catch (_: OutOfMemoryError) {
                        memoryFailures++
                        failures.add(photo.file.name)
                    }
                    attempted++
                    batchProgress = batchProgress?.copy(completed = attempted)
                }
                val remaining = failures + photos.drop(attempted).map { it.file.name }
                val summary = buildString {
                    append("Exported ").append(exported).append(" of ").append(photos.size)
                    if (failures.isNotEmpty()) append(" · ").append(failures.size).append(" failed")
                    if (memoryFailures > 0) append(" · Select a smaller export size and retry")
                    if (attempted < photos.size) append(" · ").append(photos.size - attempted).append(" stopped before export")
                    if (exported > 0) append(" · Pictures/Aperture")
                }
                batchResult = BatchResult(remaining, summary)
            } finally {
                batchProgress = null
            }
        }
    }
}
