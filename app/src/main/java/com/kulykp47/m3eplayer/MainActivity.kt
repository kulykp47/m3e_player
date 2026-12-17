package com.kulykp47.m3eplayer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kulykp47.m3eplayer.ui.i18n.ProvideAppLocale
import com.kulykp47.m3eplayer.ui.screens.MainScreen
import com.kulykp47.m3eplayer.ui.state.MainViewModel
import com.kulykp47.m3eplayer.ui.theme.M3EPlayerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as M3EPlayerApp
        MainViewModel.Factory(
            repository = app.musicRepository,
            playerController = app.playerController,
            settingsRepository = app.settingsRepository
        )
    }

    private var hasAudioPermission by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioPerm = requiredAudioPermission()
        hasAudioPermission = results[audioPerm] == true || checkAudioPermission()
        if (hasAudioPermission) {
            viewModel.scanLibrary()
        }
    }

    private val pickAudioFilesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            viewModel.importAudioFiles(uris)
        }
    }

    private val pickMusicFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.addSafFolder(treeUri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        hasAudioPermission = checkAudioPermission()
        handleIncomingAudioIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val activeSeedArgb by viewModel.activeArtworkSeedColorArgb.collectAsStateWithLifecycle()

            M3EPlayerTheme(
                settings = settings,
                activeArtworkSeedArgb = activeSeedArgb
            ) {
                ProvideAppLocale(appLanguage = settings.appLanguage) {
                    MainScreen(
                        viewModel = viewModel,
                        hasAudioPermission = hasAudioPermission,
                        onRequestAudioPermission = ::requestAudioAndNotificationPermissions,
                        onPickAudioFiles = { pickAudioFilesLauncher.launch(arrayOf("audio/*")) },
                        onPickMusicFolder = { pickMusicFolderLauncher.launch(null) }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingAudioIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        val nowGranted = checkAudioPermission()
        if (nowGranted && !hasAudioPermission) {
            hasAudioPermission = true
            viewModel.scanLibrary()
        }
    }

    private fun handleIncomingAudioIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            viewModel.playFromExternalUri(uri)
        }
    }

    private fun requiredAudioPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    private fun checkAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            requiredAudioPermission()
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestAudioAndNotificationPermissions() {
        val perms = buildList {
            add(requiredAudioPermission())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(perms)
    }
}
