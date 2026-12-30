package io.github.nyavotiana23.chessassets.feature.sync

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing

/** What Nearby Connections (and the scanner) need on this Android version (PRD F3.10). */
internal fun syncPermissions(sdk: Int, camera: Boolean): List<String> = buildList {
    if (sdk >= Build.VERSION_CODES.S) {
        add(Manifest.permission.BLUETOOTH_SCAN)
        add(Manifest.permission.BLUETOOTH_ADVERTISE)
        add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    if (sdk >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.NEARBY_WIFI_DEVICES)
    } else {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        // Android 12 ignores a request for the fine location alone.
        if (sdk >= Build.VERSION_CODES.S) add(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    if (camera) add(Manifest.permission.CAMERA)
}

private fun Context.allGranted(permissions: List<String>) =
    permissions.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

/** Shows [content] once the permissions are granted, and why they are needed before asking. */
@Composable
internal fun PermissionGate(camera: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val permissions = remember(camera) { syncPermissions(Build.VERSION.SDK_INT, camera) }
    var granted by remember(camera) { mutableStateOf(context.allGranted(permissions)) }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        asked = true
        granted = context.allGranted(permissions)
    }
    // The user may come back from the system settings.
    LifecycleResumeEffect(permissions) {
        granted = context.allGranted(permissions)
        onPauseOrDispose {}
    }
    if (granted) return content()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.m), Arrangement.spacedBy(Spacing.m)) {
        Text(stringResource(R.string.sync_permission_title), style = ChessAssetsType.titleM)
        Text(stringResource(R.string.sync_permission_nearby), style = ChessAssetsType.body)
        if (camera) Text(stringResource(R.string.sync_permission_camera), style = ChessAssetsType.body)
        PrimaryButton(stringResource(R.string.sync_permission_continue), { launcher.launch(permissions.toTypedArray()) })
        if (asked) {
            Text(stringResource(R.string.sync_permission_denied), style = ChessAssetsType.body)
            SecondaryButton(stringResource(R.string.sync_permission_settings), {
                val uri = Uri.fromParts("package", context.packageName, null)
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            })
        }
    }
}
