package eu.kanade.presentation.yomikku

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.updater.YomikkuGitHubUpdater
import eu.kanade.tachiyomi.data.updater.YomikkuUpdateState
import kotlinx.coroutines.launch

@Composable
fun YomikkuUpdateDialog() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by YomikkuGitHubUpdater.state.collectAsState()

    when (val current = state) {
        is YomikkuUpdateState.Idle -> Unit

        is YomikkuUpdateState.Available -> {
            val release = current.release
            val codeSuffix = if (release.versionCode > 0) " (${release.versionCode})" else ""
            AlertDialog(
                onDismissRequest = { YomikkuGitHubUpdater.dismiss() },
                title = {
                    Text(
                        text = "Update available: v${release.version}$codeSuffix",
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Tag: ${release.tagName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = release.notes,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                YomikkuGitHubUpdater.downloadAndInstall(context, release)
                            }
                        },
                    ) {
                        Text("Download & Install")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { YomikkuGitHubUpdater.dismiss() }) {
                        Text("Later")
                    }
                },
            )
        }

        is YomikkuUpdateState.Downloading -> {
            val totalMb = current.totalBytes / (1024.0 * 1024.0)
            val readMb = current.bytesRead / (1024.0 * 1024.0)
            val subtitle = if (current.totalBytes > 0L) {
                "Downloading v${current.release.version}... %.1f / %.1f MB".format(readMb, totalMb)
            } else {
                "Downloading v${current.release.version}... %.1f MB".format(readMb)
            }
            AlertDialog(
                onDismissRequest = { /* Keep open during download */ },
                title = { Text("Downloading update") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (current.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { current.progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                },
                confirmButton = {},
            )
        }

        is YomikkuUpdateState.PermissionRequired -> {
            AlertDialog(
                onDismissRequest = { YomikkuGitHubUpdater.dismiss() },
                title = { Text("Allow app installs") },
                text = {
                    Text(
                        text = "Android requires \"Install unknown apps\" permission for Yomikku " +
                            "to install v${current.release.version}. Enable it in Settings, then tap Install Now.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            YomikkuGitHubUpdater.launchInstaller(
                                context = context,
                                release = current.release,
                                apkFile = current.apkFile,
                            )
                        },
                    ) {
                        Text("Install Now")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { YomikkuGitHubUpdater.openUnknownAppSourcesSettings(context) },
                    ) {
                        Text("Open Settings")
                    }
                },
            )
        }

        is YomikkuUpdateState.Error -> {
            AlertDialog(
                onDismissRequest = { YomikkuGitHubUpdater.dismiss() },
                title = { Text("Update error") },
                text = {
                    Text(
                        text = current.message,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(onClick = { YomikkuGitHubUpdater.dismiss() }) {
                        Text("Dismiss")
                    }
                },
            )
        }
    }
}
