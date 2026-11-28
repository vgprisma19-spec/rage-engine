package com.example

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainScreen
import com.example.ui.theme.RageTheme
import com.example.model.AppLanguage
import com.example.viewmodel.RageViewModel
import java.util.Locale

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val savedTag = newBase.getSharedPreferences("rage_app_settings", MODE_PRIVATE)
            .getString("language", AppLanguage.PT_BR.tag) ?: AppLanguage.PT_BR.tag
        val configuration = Configuration(newBase.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(savedTag))
        }
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            RageTheme {
                val vm: RageViewModel = viewModel()
                val state by vm.uiState.collectAsStateWithLifecycle()

                val projectOrScenePicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) vm.importProjectOrSceneUri(uri)
                }

                val assetFilesPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) vm.importAssetUris(uris)
                }

                val exportFileLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    val pending = state.pendingExport
                    if (uri != null && pending != null) {
                        runCatching {
                            contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                                it.write(pending.content)
                            }
                        }.onSuccess {
                            vm.showNotice("${pending.fileName} exportado")
                        }.onFailure {
                            vm.showNotice("Falha ao gravar arquivo exportado")
                        }
                    }
                    vm.clearPendingExport()
                }

                LaunchedEffect(state.pendingExport) {
                    val pending = state.pendingExport
                    if (pending != null) {
                        exportFileLauncher.launch(pending.fileName)
                    }
                }

                MainScreen(
                    state = state,
                    viewModel = vm,
                    onPickProjectOrSceneFile = {
                        projectOrScenePicker.launch(arrayOf("*/*"))
                    },
                    onPickAssetFiles = {
                        assetFilesPicker.launch(arrayOf("*/*"))
                    },
                    onAppLanguageChange = { language ->
                        vm.setAppLanguage(language)
                        recreate()
                    }
                )
            }
        }
    }
}
