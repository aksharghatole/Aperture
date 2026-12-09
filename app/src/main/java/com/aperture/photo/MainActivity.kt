package com.aperture.photo

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModelProvider
import com.aperture.photo.ui.CameraReferenceState
import com.aperture.photo.ui.PhotoOperations
import com.aperture.photo.ui.CameraScreen
import com.aperture.photo.ui.DiagnosticsScreen
import com.aperture.photo.ui.EditorScreen
import com.aperture.photo.ui.LibraryReferencePicker
import com.aperture.photo.ui.LibraryScreen
import com.aperture.photo.library.Photo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var volumeShutter: (() -> Boolean)? = null

    private var consumedVolumeKey: Int? = null

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return super.onKeyDown(keyCode, event)
        }
        if (event.repeatCount == 0) {
            if (volumeShutter?.invoke() == true) consumedVolumeKey = keyCode
        }
        return consumedVolumeKey == keyCode || super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == consumedVolumeKey) {
            consumedVolumeKey = null
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val operations = ViewModelProvider(this)[PhotoOperations::class.java]
        val reference = ViewModelProvider(this)[CameraReferenceState::class.java]
        setContent {
            val library = operations.library
            LaunchedEffect(library) {
                withContext(Dispatchers.IO) { library.recoverInterruptedWork() }
            }
            val screenState = rememberSaveableStateHolder()
            var inLibrary by rememberSaveable { mutableStateOf(false) }
            var inReferenceLibrary by rememberSaveable { mutableStateOf(false) }
            var inDiagnostics by rememberSaveable { mutableStateOf(false) }
            var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
            var selectedPhotoOverride by remember { mutableStateOf<Photo?>(null) }
            var autoEnhancePhotoName by rememberSaveable { mutableStateOf<String?>(null) }
            var photos by remember(library) { mutableStateOf<List<Photo>?>(null) }
            LaunchedEffect(library, operations.libraryRevision) {
                photos = withContext(Dispatchers.IO) { library.all() }
            }
            val selected = selectedPhotoOverride?.takeIf { it.file.name == selectedName }
                ?: photos?.firstOrNull { it.file.name == selectedName }

            BackHandler(inLibrary) {
                if (selectedName != null) {
                    selectedName = null
                    selectedPhotoOverride = null
                    autoEnhancePhotoName = null
                } else inLibrary = false
            }
            BackHandler(inDiagnostics) { inDiagnostics = false }
            BackHandler(inReferenceLibrary) { inReferenceLibrary = false }

            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xffddf5a3),
                onPrimary = Color(0xff17200e),
                background = Color(0xff111413),
                onBackground = Color(0xfff4f5ed),
                surface = Color(0xff1b201d),
                onSurface = Color(0xfff4f5ed),
                onSurfaceVariant = Color(0xffaeb9ad),
                outline = Color(0xff424c43)
            )) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        when {
                            inDiagnostics -> DiagnosticsScreen(back = { inDiagnostics = false })
                            inReferenceLibrary -> LibraryReferencePicker(
                                photos = photos,
                                library = library,
                                back = { inReferenceLibrary = false },
                                select = {
                                    reference.loadLibraryPhoto(it, library)
                                    inReferenceLibrary = false
                                }
                            )
                            selected != null -> EditorScreen(
                                photo = selected,
                                operations = operations,
                                back = {
                                    selectedName = null
                                    selectedPhotoOverride = null
                                    autoEnhancePhotoName = null
                                },
                                onDeleted = {
                                    operations.libraryChanged()
                                    selectedName = null
                                    selectedPhotoOverride = null
                                    autoEnhancePhotoName = null
                                },
                                startWithAutoEnhance = autoEnhancePhotoName == selected.file.name,
                                onAutoEnhancePromptConsumed = { autoEnhancePhotoName = null }
                            )
                            inLibrary && photos == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                            inLibrary -> screenState.SaveableStateProvider("library") {
                                LibraryScreen(photos.orEmpty(), operations, { inLibrary = false }) {
                                    selectedPhotoOverride = it
                                    selectedName = it.file.name
                                }
                            }
                            else -> screenState.SaveableStateProvider("camera") {
                                CameraScreen(
                                    operations = operations,
                                    reference = reference,
                                    latest = photos?.firstOrNull(),
                                    onVolumeShutterChanged = { volumeShutter = it },
                                    openLibrary = { if (!operations.captureBusy) inLibrary = true },
                                    openReferenceLibrary = { if (!operations.captureBusy) inReferenceLibrary = true },
                                    openDiagnostics = { if (!operations.captureBusy) inDiagnostics = true },
                                    onReviewCapture = { photo, showEnhance ->
                                        selectedPhotoOverride = photo
                                        selectedName = photo.file.name
                                        autoEnhancePhotoName = photo.file.name.takeIf { showEnhance }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
