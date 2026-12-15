package echo.music.iad1tya.ui.screens.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import echo.music.iad1tya.echomusic.updater.SplitInstallOutcome
import echo.music.iad1tya.echomusic.updater.SplitInstaller
import echo.music.iad1tya.echomusic.updater.verifyApkFiles
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Installs a split APK set that is already on the device.
 *
 * The updater installs splits it downloaded itself for a release it offered; this is the manual
 * door for a release he grabbed another way. It hands the files to the same [SplitInstaller] session
 * the updater uses, so there is one install path, one set of checks and one system prompt.
 *
 * The files must all be signed with the same key as the installed app and carry the same
 * applicationId; a split set from another signing key is rejected by the system, which is why
 * [verifyApkFiles] runs first and the message says so rather than letting the prompt fail.
 */
@Composable
fun ManualSplitInstallCard() {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var status by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }

  val picker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
      if (uris.isEmpty()) return@rememberLauncherForActivityResult
      busy = true
      status = "Preparing ${uris.size} file(s)..."
      scope.launch {
        // One String result, built by explicit branches: an early `return@runCatching` inside an
        // untyped block makes the whole block Unit and poisons the inferred type.
        val result: String =
          withContext(Dispatchers.IO) {
            try {
              val dir = File(context.cacheDir, "manual_splits").apply { deleteRecursively(); mkdirs() }
              val files = uris.mapNotNull { uri -> copyToCache(context, uri, dir) }
              when {
                files.isEmpty() -> "Could not read the selected files."
                !verifyApkFiles(context, files) ->
                  "Those files are not this app's splits, or they are a different version. " +
                    "Use the base APK and splits from the same release, signed with the same key."
                else ->
                  when (val outcome = SplitInstaller.installSplits(context, files, versionLabel(context))) {
                    SplitInstallOutcome.Started -> "Handed to the system installer."
                    is SplitInstallOutcome.Failed -> outcome.message
                  }
              }
            } catch (t: Throwable) {
              t.message ?: "Install failed."
            }
          }
        status = result
        busy = false
      }
    }

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(24.dp),
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
      Text(
        text = "Install split APKs",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text =
          "Pick the base APK and its config splits from one release. The system installer takes " +
            "over from there; it is the same session the in-app update uses.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
      )
      Spacer(modifier = Modifier.height(12.dp))
      Button(
        enabled = !busy,
        onClick = {
          status = null
          picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream"))
        },
      ) {
        Text(if (busy) "Installing..." else "Choose APK set")
      }
      status?.let {
        Text(
          text = it,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 8.dp),
        )
      }
    }
  }
}

/**
 * Returns [name] unless a file with that name already exists in the chosen set, in which case a
 * numbered sibling is returned. Two picked documents can share a display name (for example the
 * same split exported twice); staging them under one cache name would silently overwrite the
 * first file before verification ever sees it.
 */
internal fun uniqueManualSplitCacheName(name: String, exists: (String) -> Boolean): String {
  if (!exists(name)) return name
  val dotIndex = name.lastIndexOf('.')
  val stem = if (dotIndex > 0) name.substring(0, dotIndex) else name
  val extension = if (dotIndex > 0) name.substring(dotIndex) else ""
  var suffix = 1
  while (true) {
    val candidate = "$stem ($suffix)$extension"
    if (!exists(candidate)) return candidate
    suffix++
  }
}

/** Version string used only for the session label; the manifest checks use the APK itself. */
private fun versionLabel(context: Context): String =
  runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    .getOrNull()
    .orEmpty()

/** Copies a picked document into [dir] so PackageInstaller can read it as a file. */
private fun copyToCache(context: Context, uri: Uri, dir: File): File? =
  runCatching {
      val name =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
          ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
          ?: "split_${System.currentTimeMillis()}.apk"
      val rawName =
        name.substringAfterLast('/').takeIf { it.isNotBlank() }
          ?: "split_${System.currentTimeMillis()}.apk"
      val target =
        File(
          dir,
          uniqueManualSplitCacheName(rawName) { candidate -> File(dir, candidate).exists() },
        )
      context.contentResolver.openInputStream(uri)?.use { input ->
        target.outputStream().use { output -> input.copyTo(output) }
      } ?: return null
      target
    }
    .getOrNull()
