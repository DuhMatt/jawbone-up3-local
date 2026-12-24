package com.up3local.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.lifecycle.lifecycleScope
import com.up3local.app.data.withAppLanguage
import com.up3local.app.ui.MainScreen
import com.up3local.app.ui.Up3ViewModel
import com.up3local.app.ui.theme.Up3ExpressiveTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<Up3ViewModel>()

    private val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasPermissions()) viewModel.startScan()
        else notifyUser(R.string.permissions_required)
    }

    private val createJson = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> export(uri) { viewModel.buildJsonExport() } }

    private val createCsv = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> export(uri) { viewModel.buildCsvExport() } }

    private fun hasPermissions() = permissions.all {
        checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private fun scan() {
        if (hasPermissions()) viewModel.startScan()
        else requestPermissionsLauncher.launch(permissions)
    }

    private fun notifyUser(@StringRes id: Int) {
        val message = withAppLanguage(viewModel.uiState.value.language).getString(id)
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun export(uri: Uri?, build: () -> String) {
        if (uri == null) return
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val data = build()
                    checkNotNull(contentResolver.openOutputStream(uri, "wt"))
                        .bufferedWriter(Charsets.UTF_8).use { it.write(data) }
                }
                notifyUser(R.string.records_exported)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notifyUser(R.string.export_failed)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Up3ExpressiveTheme {
                MainScreen(
                    viewModel = viewModel,
                    onScan = ::scan,
                    onExportJson = { createJson.launch("UP3.json") },
                    onExportCsv = { createCsv.launch("UP3.csv") },
                )
            }
        }
    }
}
