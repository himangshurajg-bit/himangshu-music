package echo.music.iad1tya.echomusic.updater

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import echo.music.iad1tya.echomusic.updater.downloadmanager.PremiumDownloadProgress
import echo.music.iad1tya.ui.utils.safeOpenUri
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Observer
import androidx.navigation.NavHostController
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import coil3.compose.AsyncImage
import echo.music.iad1tya.BuildConfig
import echo.music.iad1tya.R
import echo.music.iad1tya.echomusic.updater.downloadmanager.DownloadNotificationManager
import echo.music.iad1tya.echomusic.updater.downloadmanager.UpdateDownloadWorker
import echo.music.iad1tya.ui.component.AnimatedActionButton
import echo.music.iad1tya.ui.component.ChangelogItem
import echo.music.iad1tya.ui.component.DefaultDialog
import echo.music.iad1tya.ui.component.ErrorSnackbar
import echo.music.iad1tya.ui.component.ExpressiveIconButton
import echo.music.iad1tya.ui.component.detachedItemShape
import echo.music.iad1tya.ui.component.endItemShape
import echo.music.iad1tya.ui.component.leadingItemShape
import echo.music.iad1tya.ui.component.middleItemShape
import echo.music.iad1tya.ui.component.parseMarkdown
import echo.music.iad1tya.ui.utils.parseMarkdownToSections
import echo.music.iad1tya.ui.utils.parseSimpleMarkdown
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.regex.Pattern
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class ChangelogSection(val title: String, val items: List<String>)

sealed class EchoUpdateStatus {
  object Idle : EchoUpdateStatus()

  object Checking : EchoUpdateStatus()

  data class Available(
    val version: String,
    val changelog: List<ChangelogSection>,
    val size: String,
    val releaseDate: String,
    val description: String?,
    val imageUrl: String?,
    // Legacy single-APK URL (also the fallback when a split update fails).
    val apkUrl: String?,
    val manifest: UpdateManifest? = null,
    val splitSelection: List<ManifestSplitAsset> = emptyList(),
    // Universal APK size in MB when a split manifest is present.
    val universalSize: String? = null,
    // Manifest schema-v2 policy fields (0/false for legacy releases).
    val versionCode: Long = 0L,
    val forceUpdate: Boolean = false
  ) : EchoUpdateStatus()

  data class NoUpdate(val version: String) : EchoUpdateStatus()

  data class Error(val message: String) : EchoUpdateStatus()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpdateScreen(navController: NavHostController) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var status by remember {
    mutableStateOf<EchoUpdateStatus>(EchoUpdateStatus.NoUpdate(BuildConfig.VERSION_NAME))
  }
  var isDownloading by remember { mutableStateOf(false) }
  var downloadProgress by remember { mutableStateOf(0f) }
  var isDownloadComplete by remember { mutableStateOf(false) }
  var downloadedFile by remember { mutableStateOf<File?>(null) }
  var downloadedVersion by remember { mutableStateOf<String?>(null) }
  var splitFiles by remember { mutableStateOf<List<File>?>(null) }
  var splitDownloadedVersion by remember { mutableStateOf<String?>(null) }
  var splitFailed by remember { mutableStateOf(false) }
  var downloadBytes by remember { mutableStateOf(0L) }
  var downloadTotalBytes by remember { mutableStateOf(0L) }
  val snackbarHostState = remember { SnackbarHostState() }

  val currentVersion = BuildConfig.VERSION_NAME
  val autoUpdateCheckEnabled = getAutoUpdateCheckSetting(context)

  LaunchedEffect(Unit) { DownloadNotificationManager.initialize(context) }

  DisposableEffect(context) {
    val workLiveData = WorkManager.getInstance(context).getWorkInfosForUniqueWorkLiveData("update_download")
    val observer = Observer<List<WorkInfo>> { workInfos ->
      val workInfo = workInfos.firstOrNull() ?: return@Observer
      when (workInfo.state) {
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> {
          isDownloading = true
        }
        WorkInfo.State.RUNNING -> {
          isDownloading = true
          downloadProgress = workInfo.progress.getFloat("progress", 0f)
          downloadBytes = workInfo.progress.getLong("bytes_downloaded", 0L)
          downloadTotalBytes = workInfo.progress.getLong("total_bytes", 0L)
        }
        WorkInfo.State.SUCCEEDED -> {
          isDownloading = false
          isDownloadComplete = true
          val filePath = workInfo.outputData.getString("file_path")
          downloadedFile = filePath?.let(::File)
          downloadedVersion = workInfo.outputData.getString("version")
          val splitPaths = workInfo.outputData.getStringArray("file_paths")
          if (splitPaths != null && splitPaths.isNotEmpty()) {
            splitFiles = splitPaths.map(::File)
            splitDownloadedVersion = workInfo.outputData.getString("version")
          } else {
            splitFiles = null
            splitDownloadedVersion = null
          }
        }
        WorkInfo.State.FAILED -> {
          isDownloading = false
          isDownloadComplete = false
          if (workInfo.outputData.getString("split_error") != null) {
            splitFailed = true
            splitFiles = null
            splitDownloadedVersion = null
          }
          // The worker explains what went wrong (integrity, storage, build number);
          // fall back to the generic string only when it could not.
          val reason = workInfo.outputData.getString("error_message")
          scope.launch {
            snackbarHostState.showSnackbar(
              reason?.takeIf { it.isNotBlank() } ?: context.getString(R.string.download_failed)
            )
          }
        }
        WorkInfo.State.CANCELLED -> {
          isDownloading = false
          downloadProgress = 0f
          downloadBytes = 0L
          downloadTotalBytes = 0L
        }
        else -> {}
      }
    }
    workLiveData.observeForever(observer)
    onDispose { workLiveData.removeObserver(observer) }
  }

  LaunchedEffect(status, downloadedFile, downloadedVersion, splitFiles, splitDownloadedVersion) {
    val file = downloadedFile
    if (file != null && !file.isFile) {
      downloadedFile = null
      downloadedVersion = null
      downloadProgress = 0f
    }
    if (splitFiles != null && splitFiles?.any { !it.isFile } == true) {
      splitFiles = null
      splitDownloadedVersion = null
    }
    val offeredVersion = (status as? EchoUpdateStatus.Available)?.version
    val legacyComplete =
      file?.isFile == true && downloadedVersion != null && downloadedVersion == offeredVersion
    val splitComplete =
      splitFiles?.all { it.isFile } == true &&
        splitDownloadedVersion != null && splitDownloadedVersion == offeredVersion
    isDownloadComplete = legacyComplete || splitComplete
  }

  fun launchApkInstaller(
    file: File,
    expectedPackageName: String = "",
    expectedVersionCode: Long = 0L
  ) {
    if (!verifyApkFiles(context, listOf(file), expectedPackageName, expectedVersionCode)) {
      downloadedFile = null
      downloadedVersion = null
      isDownloadComplete = false
      scope.launch {
        snackbarHostState.showSnackbar(
          "The downloaded file failed verification. Download it again."
        )
      }
      return
    }
    try {
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
      val installIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      ContextCompat.startActivity(context, installIntent, null)
    } catch (_: ActivityNotFoundException) {
      scope.launch { snackbarHostState.showSnackbar("No Android package installer is available.") }
    } catch (e: Exception) {
      Log.e("UpdateCheck", "Could not open the Android installer", e)
      scope.launch { snackbarHostState.showSnackbar("Could not open the Android installer. Try again.") }
    }
  }

  fun launchSplitInstaller(
    files: List<File>,
    version: String,
    expectedPackageName: String = "",
    expectedVersionCode: Long = 0L
  ) {
    if (!verifyApkFiles(context, files, expectedPackageName, expectedVersionCode)) {
      splitFiles = null
      splitDownloadedVersion = null
      isDownloadComplete = false
      splitFailed = true
      scope.launch {
        snackbarHostState.showSnackbar(
          "The downloaded files failed verification. Download the full update instead."
        )
      }
      return
    }
    if (files.any { !it.isFile }) {
      splitFiles = null
      splitDownloadedVersion = null
      isDownloadComplete = false
      scope.launch { snackbarHostState.showSnackbar("The downloaded update is no longer available. Download it again.") }
      return
    }
    scope.launch {
      when (val outcome = SplitInstaller.installSplits(context, files, version)) {
        // The system install prompt is in charge from here.
        SplitInstallOutcome.Started -> Unit
        is SplitInstallOutcome.Failed -> {
          splitFiles = null
          splitDownloadedVersion = null
          isDownloadComplete = false
          splitFailed = true
          snackbarHostState.showSnackbar("${outcome.message} You can also try the full download.")
        }
      }
    }
  }

  var pendingInstallAction by remember { mutableStateOf<(() -> Unit)?>(null) }

  val installPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()) {
      val action = pendingInstallAction
      pendingInstallAction = null
      if (action != null) {
        action()
      } else {
        // The pending action can be lost if the settings trip recreates this
        // screen; resume whichever download actually completed instead of
        // losing a finished small (split) update and only retrying the
        // legacy full-APK file. A single work output carries one or the
        // other, set by the observer above.
        val available = status as? EchoUpdateStatus.Available
        val splits = splitFiles
        val file = downloadedFile
        if (
          available != null &&
            splits != null &&
            splits.isNotEmpty() &&
            splits.all { it.isFile } &&
            splitDownloadedVersion == available.version
        ) {
          launchSplitInstaller(
            splits,
            available.version,
            available.manifest?.packageName.orEmpty(),
            available.versionCode,
          )
        } else if (file != null && file.isFile) {
          launchApkInstaller(
            file,
            available?.manifest?.packageName.orEmpty(),
            available?.versionCode ?: 0L,
          )
        }
        else scope.launch { snackbarHostState.showSnackbar("The downloaded update is no longer available. Download it again.") }
      }
    } else {
      scope.launch { snackbarHostState.showSnackbar("Allow RajTune to install unknown apps, then tap Install again.") }
    }
  }

  fun startInstall(onReady: () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      !context.packageManager.canRequestPackageInstalls()
    ) {
      pendingInstallAction = onReady
      val permissionIntent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
        .setData(Uri.parse("package:${context.packageName}"))
      installPermissionLauncher.launch(permissionIntent)
    } else {
      onReady()
    }
  }

  fun startSplitDownload(currentStatus: EchoUpdateStatus.Available) {
    val selection = currentStatus.splitSelection
    if (selection.isEmpty()) return
    autoClearOldApks(context)
    val constraints =
      Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    val downloadRequest =
      OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
        .setInputData(
          workDataOf(
            "split_urls" to selection.map { it.url }.toTypedArray(),
            "split_names" to selection.map { it.name }.toTypedArray(),
            "split_sha256" to selection.map { it.sha256 }.toTypedArray(),
            "split_sizes" to LongArray(selection.size) { selection[it].sizeBytes },
            "version" to currentStatus.version,
            "file_size" to currentStatus.size
          )
        )
        .setConstraints(constraints)
        .setBackoffCriteria(
          BackoffPolicy.EXPONENTIAL,
          10,
          java.util.concurrent.TimeUnit.SECONDS
        )
        .addTag("update_download")
        .build()
    WorkManager.getInstance(context)
      .enqueueUniqueWork(
        "update_download",
        ExistingWorkPolicy.REPLACE,
        downloadRequest
      )
    isDownloading = true
    downloadBytes = 0L
    downloadTotalBytes = 0L
  }

  fun startFullDownload(currentStatus: EchoUpdateStatus.Available, sizeLabel: String? = null) {
    // Never guess an asset URL: a wrong guess downloads an error page straight into
    // the installer. A release with no universal APK only offers the small update.
    val urlToDownload = currentStatus.apkUrl
    if (urlToDownload.isNullOrBlank()) {
      scope.launch {
        snackbarHostState.showSnackbar("This release has no full download available.")
      }
      return
    }
    splitFailed = false
    autoClearOldApks(context)
    val constraints =
      Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    val downloadRequest =
      OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
        .setInputData(
          workDataOf(
            "apk_url" to urlToDownload,
            "version" to currentStatus.version,
            "file_size" to (sizeLabel ?: currentStatus.universalSize ?: currentStatus.size),
            // Verified by the download worker before the file reaches the installer.
            "apk_sha256" to (currentStatus.manifest?.fallbackApk?.sha256 ?: ""),
            "apk_expected_bytes" to (currentStatus.manifest?.fallbackApk?.sizeBytes ?: 0L)
          )
        )
        .setConstraints(constraints)
        .setBackoffCriteria(
          BackoffPolicy.EXPONENTIAL,
          10,
          java.util.concurrent.TimeUnit.SECONDS
        )
        .addTag("update_download")
        .build()
    WorkManager.getInstance(context)
      .enqueueUniqueWork(
        "update_download",
        ExistingWorkPolicy.REPLACE,
        downloadRequest
      )
    isDownloading = true
    downloadBytes = 0L
    downloadTotalBytes = 0L
  }

  fun triggerUpdateCheck(manualCheck: Boolean = true) {
    status = EchoUpdateStatus.Checking
    scope.launch {
      checkForUpdate(
        context = context,
        manualCheck = manualCheck,
        onSuccess = { tag, isAvailable, changelog, size, date, description, imageUrl, apkUrl, manifest, splitSelection, universalSize, versionCode, forceUpdate ->
          saveLastCheckedTime(
            context,
            LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy, h:mm a"))
          )
          saveUpdateAvailableState(context, isAvailable)
          status =
            if (isAvailable) {
              EchoUpdateStatus.Available(
                version = tag,
                changelog = changelog,
                size = size,
                releaseDate = date,
                description = description,
                imageUrl = imageUrl,
                apkUrl = apkUrl,
                manifest = manifest,
                splitSelection = splitSelection,
                universalSize = universalSize,
                versionCode = versionCode,
                forceUpdate = forceUpdate
              )
            } else {
              EchoUpdateStatus.NoUpdate(tag)
            }
        },
        onError = { message ->
          status = EchoUpdateStatus.Error(message.ifBlank { context.getString(R.string.cant_check_updates) })
        }
      )
    }
  }

  LaunchedEffect(Unit) {
    if (autoUpdateCheckEnabled) {
      // Opening the screen is an automatic check: throttling, skip and snooze apply.
      triggerUpdateCheck(manualCheck = false)
    }
  }

  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

  Scaffold(
    topBar = {
      LargeTopAppBar(
        title = {
          val titleText =
            if (status is EchoUpdateStatus.Available) {
              buildAnnotatedString {
                append(stringResource(R.string.new_update) + " ")
                withStyle(
                  SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                ) {
                  append((status as EchoUpdateStatus.Available).version)
                }
              }
            } else {
              AnnotatedString(stringResource(R.string.settings_check_updates_title))
            }
          Text(text = titleText, maxLines = 1)
        },
        navigationIcon = {
          Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp)) {
            ExpressiveIconButton(
              onClick = { navController.navigateUp() },
              painter = painterResource(R.drawable.arrow_back),
              contentDescription = stringResource(R.string.cancel),
              containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              contentColor = MaterialTheme.colorScheme.onSurface
            )
          }
        },
        scrollBehavior = scrollBehavior,
        colors =
          TopAppBarDefaults.largeTopAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground
          )
      )
    },
    bottomBar = {
      Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .padding(WindowInsets.navigationBars.asPaddingValues())
              .padding(horizontal = 24.dp, vertical = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          when (val currentStatus = status) {
            is EchoUpdateStatus.Idle,
            is EchoUpdateStatus.Checking,
            is EchoUpdateStatus.NoUpdate,
            is EchoUpdateStatus.Error -> {
              AnimatedActionButton(
                text = stringResource(R.string.check_for_update),
                onClick = { triggerUpdateCheck(manualCheck = true) },
                enabled = currentStatus !is EchoUpdateStatus.Checking && !isDownloading,
                modifier = Modifier.fillMaxWidth()
              )
            }
            is EchoUpdateStatus.Available -> {
              val hasDual =
                currentStatus.manifest != null &&
                  currentStatus.splitSelection.isNotEmpty() &&
                  !currentStatus.apkUrl.isNullOrBlank()
              if (isDownloadComplete) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                  if (!currentStatus.forceUpdate) {
                    AnimatedActionButton(
                      text = stringResource(R.string.later),
                      onClick = { navController.navigateUp() },
                      modifier = Modifier.weight(1f),
                      isOutlined = true,
                      enabled = !isDownloading
                    )
                  }
                  AnimatedActionButton(
                    text = stringResource(R.string.install),
                    onClick = {
                      val file = downloadedFile
                      val splitComplete =
                        splitFiles?.all { it.isFile } == true &&
                          splitDownloadedVersion == currentStatus.version
                      if (file != null && file.isFile && !splitComplete) {
                        startInstall {
                          launchApkInstaller(
                            file,
                            currentStatus.manifest?.packageName.orEmpty(),
                            currentStatus.versionCode,
                          )
                        }
                      } else {
                        val splitDownload = splitFiles
                        if (splitDownload.isNullOrEmpty()) {
                          isDownloadComplete = false
                          downloadedFile = null
                          downloadProgress = 0f
                          return@AnimatedActionButton
                        }
                        startInstall {
                          launchSplitInstaller(
                            splitDownload,
                            currentStatus.version,
                            currentStatus.manifest?.packageName.orEmpty(),
                            currentStatus.versionCode,
                          )
                        }
                      }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !isDownloading || isDownloadComplete
                  )
                }
              } else if (isDownloading) {
                val animatedPercent by
                  animateIntAsState(
                    targetValue = (downloadProgress * 100).toInt().coerceIn(0, 100),
                    label = "downloadPercent",
                  )
                AnimatedActionButton(
                  text = "$animatedPercent%",
                  onClick = {},
                  modifier = Modifier.fillMaxWidth(),
                  enabled = false
                )
              } else if (hasDual) {
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                  horizontalAlignment = Alignment.CenterHorizontally
                ) {
                  AnimatedActionButton(
                    text =
                      stringResource(
                        R.string.small_update_button,
                        currentStatus.size
                      ),
                    onClick = { startSplitDownload(currentStatus) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isDownloading
                  )
                  AnimatedActionButton(
                    text =
                      stringResource(
                        R.string.full_download_button,
                        currentStatus.universalSize ?: currentStatus.size
                      ),
                    onClick = { startFullDownload(currentStatus) },
                    modifier = Modifier.fillMaxWidth(),
                    isOutlined = true,
                    enabled = !isDownloading
                  )
                  if (!currentStatus.forceUpdate) {
                    TextButton(
                      onClick = {
                        saveSkippedVersion(context, currentStatus.version, currentStatus.versionCode)
                        navController.navigateUp()
                      },
                      enabled = !isDownloading
                    ) {
                      Text(text = stringResource(R.string.skip_this_version))
                    }
                    TextButton(
                      onClick = { navController.navigateUp() },
                      enabled = !isDownloading
                    ) {
                      Text(text = stringResource(R.string.later))
                    }
                  }
                }
              } else {
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                  horizontalAlignment = Alignment.CenterHorizontally
                ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                  if (!currentStatus.forceUpdate) {
                    AnimatedActionButton(
                      text = stringResource(R.string.later),
                      onClick = { navController.navigateUp() },
                      modifier = Modifier.weight(1f),
                      isOutlined = true,
                      enabled = !isDownloading
                    )
                  }
                  AnimatedActionButton(
                    text = stringResource(R.string.update_available),
                    onClick = {
                      if (
                        currentStatus.manifest != null &&
                          currentStatus.splitSelection.isNotEmpty() &&
                          !splitFailed
                      ) {
                        startSplitDownload(currentStatus)
                      } else {
                        startFullDownload(currentStatus)
                      }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !isDownloading
                  )
                }
                if (!currentStatus.forceUpdate) {
                  TextButton(
                    onClick = {
                      saveSkippedVersion(context, currentStatus.version, currentStatus.versionCode)
                      navController.navigateUp()
                    },
                    enabled = !isDownloading
                  ) {
                    Text(text = stringResource(R.string.skip_this_version))
                  }
                }
                }
              }
            }
          }
        }
      }
    },
    snackbarHost = { ErrorSnackbar(hostState = snackbarHostState) },
    containerColor = MaterialTheme.colorScheme.background,
    modifier =
      Modifier.widthIn(max = 700.dp)
        .fillMaxSize()
        .nestedScroll(scrollBehavior.nestedScrollConnection)
  ) { padding ->
    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        item {
          val contentModifier =
            if (status is EchoUpdateStatus.Available) {
              Modifier.fillMaxWidth()
            } else {
              Modifier.fillParentMaxSize()
            }

          Box(modifier = contentModifier, contentAlignment = Alignment.Center) {
            when (val currentStatus = status) {
              is EchoUpdateStatus.Checking -> {
                androidx.compose.material3.ContainedLoadingIndicator(
                  modifier = Modifier.size(64.dp)
                )
              }
              is EchoUpdateStatus.NoUpdate -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Icon(
                    painter = painterResource(R.drawable.deployed_app_update),
                    contentDescription = null,
                    modifier = Modifier.size(120.dp),
                    tint = MaterialTheme.colorScheme.primary
                  )
                  Spacer(modifier = Modifier.height(24.dp))
                  Text(
                    text = stringResource(R.string.on_latest_version),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold
                  )
                  Spacer(modifier = Modifier.height(8.dp))
                  Text(
                    text = stringResource(R.string.current_version_v, currentStatus.version),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                  )
                }
              }
              is EchoUpdateStatus.Error -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Icon(
                    painter = painterResource(R.drawable.error),
                    contentDescription = null,
                    modifier = Modifier.size(120.dp),
                    tint = MaterialTheme.colorScheme.error
                  )
                  Spacer(modifier = Modifier.height(24.dp))
                  Text(
                    text = currentStatus.message,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
              is EchoUpdateStatus.Available -> {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                  Spacer(modifier = Modifier.height(12.dp))
                  Text(
                    text = stringResource(R.string.release_date_v, currentStatus.releaseDate),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                  if (currentStatus.forceUpdate) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                      text = stringResource(R.string.required_update_notice),
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.error
                    )
                  }
                  if (!currentStatus.universalSize.isNullOrBlank()) {
                    Text(
                      text =
                        stringResource(
                          R.string.small_update_size_v,
                          currentStatus.size
                        ),
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                      text =
                        stringResource(
                          R.string.full_download_size_v,
                          currentStatus.universalSize
                        ),
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  } else {
                    Text(
                      text =
                        stringResource(R.string.update_size_v, currentStatus.size),
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                  Spacer(modifier = Modifier.height(24.dp))
                  if (!currentStatus.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                      model = currentStatus.imageUrl,
                      contentDescription = null,
                      modifier =
                        Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(24.dp)),
                      contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                  }
                  if (!currentStatus.description.isNullOrBlank()) {
                    val annotatedText = currentStatus.description.parseMarkdown()

                    ClickableText(
                      text = annotatedText,
                      onClick = { offset ->
                        annotatedText
                          .getStringAnnotations("URL", offset, offset)
                          .firstOrNull()
                          ?.let {
                            context.safeOpenUri(it.item)
                          }
                      },
                      style =
                        MaterialTheme.typography.bodyMedium.copy(
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          lineHeight = 20.sp
                        ),
                      modifier = Modifier.padding(bottom = 24.dp)
                    )
                  }

                  currentStatus.changelog.forEach { section ->
                    Text(
                      text = section.title,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onBackground,
                      modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                    )
                    section.items.forEachIndexed { index, item ->
                      val shape =
                        when {
                          section.items.size == 1 -> detachedItemShape()
                          index == 0 -> leadingItemShape()
                          index == section.items.size - 1 -> endItemShape()
                          else -> middleItemShape()
                        }
                      ChangelogItem(text = item, shape = shape)
                      if (index != section.items.size - 1) {
                        Spacer(modifier = Modifier.height(2.dp))
                      }
                    }
                  }

                  if (currentStatus.changelog.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(24.dp))
                  }

                  if (isDownloading) {
                    PremiumAnimatedDownloadBar(
                      progress = if (downloadProgress > 0f) downloadProgress else null,
                      modifier = Modifier.fillMaxWidth(),
                    )
                    var uiSpeedAnchorBytes by remember { mutableStateOf(-1L) }
                    var uiSpeedAnchorTimeMs by remember { mutableStateOf(0L) }
                    var uiSpeedBps by remember { mutableStateOf(0.0) }
                    LaunchedEffect(downloadBytes, downloadTotalBytes) {
                      val now = System.currentTimeMillis()
                      if (uiSpeedAnchorBytes < 0 || downloadBytes < uiSpeedAnchorBytes) {
                        uiSpeedAnchorBytes = downloadBytes
                        uiSpeedAnchorTimeMs = now
                        uiSpeedBps = 0.0
                      } else {
                        uiSpeedBps =
                          PremiumDownloadProgress.estimateSpeed(
                            uiSpeedAnchorBytes,
                            uiSpeedAnchorTimeMs,
                            downloadBytes,
                            now,
                            uiSpeedBps,
                          )
                        uiSpeedAnchorBytes = downloadBytes
                        uiSpeedAnchorTimeMs = now
                      }
                    }
                    if (downloadTotalBytes > 0) {
                      Spacer(modifier = Modifier.height(8.dp))
                      Text(
                        text =
                          PremiumDownloadProgress.buildDetail(
                            downloadBytes,
                            downloadTotalBytes,
                            uiSpeedBps,
                          ) ?: "${formatMiB(downloadBytes)} / ${formatMiB(downloadTotalBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                      )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                  }
                }
              }
              else -> {}
            }
          }
        }
      }
    }
  }
}

const val PREFS_NAME = "settings"
const val KEY_AUTO_UPDATE_CHECK = "auto_update_check"
const val KEY_LAST_CHECKED_TIME = "last_checked_time"
const val KEY_BETA_UPDATES = "beta_updates"
const val KEY_UPDATE_AVAILABLE = "update_available"

fun getUpdateAvailableState(context: Context): Boolean {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getBoolean(KEY_UPDATE_AVAILABLE, false)
}

fun saveUpdateAvailableState(context: Context, available: Boolean) {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  sharedPrefs.edit().putBoolean(KEY_UPDATE_AVAILABLE, available).apply()
}

fun getAutoUpdateCheckSetting(context: Context): Boolean {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getBoolean(KEY_AUTO_UPDATE_CHECK, true)
}

fun saveAutoUpdateCheckSetting(context: Context, enabled: Boolean) {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  sharedPrefs.edit().putBoolean(KEY_AUTO_UPDATE_CHECK, enabled).apply()
}

const val KEY_UPDATE_NOTIFICATIONS = "update_notifications"

fun getUpdateNotificationsSetting(context: Context): Boolean {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getBoolean(KEY_UPDATE_NOTIFICATIONS, true)
}

fun saveUpdateNotificationsSetting(context: Context, enabled: Boolean) {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  sharedPrefs.edit().putBoolean(KEY_UPDATE_NOTIFICATIONS, enabled).apply()
}

fun saveLastCheckedTime(context: Context, timestamp: String) {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  sharedPrefs.edit().putString(KEY_LAST_CHECKED_TIME, timestamp).apply()
}

fun getLastCheckedTime(context: Context): String {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getString(KEY_LAST_CHECKED_TIME, "") ?: ""
}

fun getBetaUpdatesSetting(context: Context): Boolean {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getBoolean(KEY_BETA_UPDATES, false)
}

fun saveBetaUpdatesSetting(context: Context, enabled: Boolean) {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  sharedPrefs.edit().putBoolean(KEY_BETA_UPDATES, enabled).apply()
}

/**
 * GitHub publishes `published_at` in UTC ("2026-12-06T15:58:59Z"). Parsing it into a
 * LocalDateTime with a literal 'Z' dropped the offset and then printed the UTC clock as
 * if it were local time, so every release date was shifted by the device's UTC offset.
 */
private fun formatGitHubDate(githubDate: String): String =
  try {
    val displayFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy, h:mm a")
    java.time.Instant.parse(githubDate)
      .atZone(java.time.ZoneId.systemDefault())
      .format(displayFormatter)
  } catch (e: Exception) {
    githubDate
  }

/** Build flavor of this binary ("gms" or "foss"); release assets are matched against it. */
private fun flavorToken(): String =
  if (BuildConfig.FLAVOR.contains("gms", ignoreCase = true)) "gms" else "foss"

/** True when [name] is the universal single-APK artifact for this build flavor. */
private fun isCompatibleUniversalApk(name: String): Boolean {
  val lower = name.lowercase()
  return lower.endsWith(".apk") &&
    !lower.contains("debug") &&
    lower.contains("universal") &&
    lower.contains("release") &&
    lower.contains(flavorToken())
}

/** Tag names are used inside a URL path; keep only characters a git tag can hold. */
private fun safeTag(tag: String): String =
  tag.filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }

fun isNewerVersion(latestVersion: String, currentVersion: String): Boolean {
  fun normalize(version: String): Pair<List<Int>, Boolean> {
    val trimmed = version.trim().removePrefix("v")
    val isBeta = trimmed.startsWith("b", ignoreCase = true)
    val numericVersion = trimmed.removePrefix("b").removePrefix("B").substringBefore('-')
    val parts = numericVersion.split('.').map { segment ->
      segment.takeWhile(Char::isDigit).toIntOrNull() ?: 0
    }
    return parts to isBeta
  }

  val (latestParts, latestIsBeta) = normalize(latestVersion)
  val (currentParts, currentIsBeta) = normalize(currentVersion)
  for (i in 0 until maxOf(latestParts.size, currentParts.size)) {
    val latest = latestParts.getOrElse(i) { 0 }
    val current = currentParts.getOrElse(i) { 0 }
    if (latest != current) return latest > current
  }
  // A stable release supersedes a beta with the same numeric version, not vice versa.
  return currentIsBeta && !latestIsBeta
}

suspend fun checkForUpdate(
  context: Context,
  manualCheck: Boolean = false,
  onSuccess:
    (
      tag: String,
      isAvailable: Boolean,
      changelog: List<ChangelogSection>,
      size: String,
      date: String,
      description: String?,
      imageUrl: String?,
      apkUrl: String?,
      manifest: UpdateManifest?,
      splitSelection: List<ManifestSplitAsset>,
      universalSize: String?,
      versionCode: Long,
      forceUpdate: Boolean
    ) -> Unit,
  onError: (String) -> Unit,
) {
  withContext(Dispatchers.IO) {
    val currentVersion = BuildConfig.VERSION_NAME
    val currentVersionCode = getCurrentVersionCode(context)
    val nowEpochMillis = System.currentTimeMillis()

    // Automatic checks are throttled so reopening the app does not burn the
    // shared GitHub API budget on every launch; a manual check always runs.
    if (OtaPolicy.shouldThrottle(getLastCheckEpochMillis(context), nowEpochMillis, manualCheck)) {
      withContext(Dispatchers.Main) {
        onSuccess(currentVersion, false, emptyList(), "", "", null, null, null, null, emptyList(), null, 0L, false)
      }
      return@withContext
    }

    try {
      val betaEnabled = getBetaUpdatesSetting(context)
      val targetRelease: JSONObject
      if (betaEnabled) {
        val listJson =
          fetchTextCached(
              context,
              "releases_list",
              "https://api.github.com/repos/himangshurajg-bit/himangshu-music/releases?per_page=10",
            )
            ?: throw IOException("Beta release list unavailable")
        val releases = JSONArray(listJson)
        var chosen: JSONObject? = null
        for (i in 0 until releases.length()) {
          val candidate = releases.optJSONObject(i) ?: continue
          if (candidate.optBoolean("draft", false)) continue
          val tag = candidate.optString("tag_name", "")
          if (tag.isBlank()) continue
          if (isNewerVersion(tag, currentVersion)) {
            chosen = candidate
            break
          }
        }
        targetRelease =
          chosen
            ?: run {
              withContext(Dispatchers.Main) {
                onSuccess(currentVersion, false, emptyList(), "", "", null, null, null, null, emptyList(), null, 0L, false)
              }
              return@withContext
            }
      } else {
        val releaseJson =
          fetchTextCached(
              context,
              "releases_latest",
              "https://api.github.com/repos/himangshurajg-bit/himangshu-music/releases/latest",
            )
            ?: throw IOException("Latest release unavailable")
        targetRelease = JSONObject(releaseJson)
      }
      saveLastCheckEpochMillis(context, System.currentTimeMillis())

      val targetTagName = targetRelease.optString("tag_name", "")
      val isNewerByTag =
        targetTagName.isNotBlank() && isNewerVersion(targetTagName, currentVersion)
      if (!isNewerByTag) {
        saveOtaAvailableOffer(context, null, 0L, false)
        withContext(Dispatchers.Main) {
          onSuccess(currentVersion, false, emptyList(), "", "", null, null, null, null, emptyList(), null, 0L, false)
        }
        return@withContext
      }
      val displayTag = targetTagName

      val changelogList = mutableListOf<ChangelogSection>()
      var description: String? = null
      var imageUrl: String? = null
      try {
        val changelogUrl =
          "https://github.com/himangshurajg-bit/himangshu-music/releases/download/${safeTag(displayTag)}/changelog.json"
        val changelogJsonText =
          fetchTextCached(context, "changelog_$displayTag", changelogUrl)
            ?: throw IOException("changelog.json unavailable")
        val changelogData = JSONObject(changelogJsonText)

        description = changelogData.optString("description").takeIf { it.isNotEmpty() }
        imageUrl = changelogData.optString("image").takeIf { it.isNotEmpty() }

        val changelogArray = changelogData.getJSONArray("changelog")
        for (j in 0 until changelogArray.length()) {
          val sectionObj = changelogArray.getJSONObject(j)
          val title = sectionObj.getString("title")
          val itemsArray = sectionObj.getJSONArray("items")
          val itemsList = mutableListOf<String>()
          for (k in 0 until itemsArray.length()) {
            itemsList.add(itemsArray.getString(k))
          }
          changelogList.add(ChangelogSection(title, itemsList))
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        var body =
          targetRelease.optString("body", context.getString(R.string.no_changelog_available))

        val imageRegex = Regex("!\\[(.*?)\\]\\((.*?)\\)")
        val match = imageRegex.find(body)
        if (match != null) {
          imageUrl = match.groupValues[2]
          body = body.replace(match.value, "").trim()
        }
        val (parsedDesc, parsedSections) = parseMarkdownToSections(body)
        description = parsedDesc ?: body.takeIf { parsedSections.isEmpty() }
        changelogList.addAll(parsedSections)
      }

      val publishedAt = targetRelease.optString("published_at", "")
      val formattedReleaseDate = formatGitHubDate(publishedAt)
      val assets = targetRelease.optJSONArray("assets") ?: JSONArray()

      // Split releases also publish update-manifest.json. When one is present,
      // parses, and belongs to this package, this build prefers it: only the
      // artifacts whose sha256 changed are downloaded, and the universal APK
      // (always shipped alongside) stays the fallback.
      var manifest: UpdateManifest? = null
      try {
        val manifestAsset =
          (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name").equals("update-manifest.json", ignoreCase = true) }
        val assetUrl =
          manifestAsset
            ?.optString("browser_download_url")
            ?.takeIf { isAllowedReleaseAssetUrl(it) }
        val directUrl =
          "https://github.com/himangshurajg-bit/himangshu-music/releases/download/${safeTag(displayTag)}/update-manifest.json"
        val manifestText =
          assetUrl?.let { fetchTextCached(context, "manifest_$displayTag", it) }
            ?: fetchTextCached(context, "manifest_$displayTag", directUrl)
        if (!manifestText.isNullOrBlank()) {
          val parsed = parseUpdateManifest(manifestText)
          val buildNumberRejected =
            parsed != null && !manifestCanInstallOver(parsed, currentVersionCode)
          if (parsed != null &&
            (parsed.packageName == null || parsed.packageName == context.packageName) &&
            (parsed.variant == null ||
              parsed.variant == flavorToken().lowercase(java.util.Locale.US)) &&
            !buildNumberRejected
          ) {
            manifest = parsed
          } else if (parsed != null && !buildNumberRejected) {
            Log.w(
              "UpdateCheck",
              "Manifest package ${parsed.packageName} does not match ${context.packageName}; ignoring it",
            )
          }
          if (buildNumberRejected) {
            withContext(Dispatchers.Main) {
              onError(
                "This release was published with a build number that is not newer than the " +
                  "build you have installed, so Android cannot install it. Please report " +
                  "this release."
              )
            }
            return@withContext
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w("UpdateCheck", "Split manifest unavailable; trying the legacy APK", e)
      }

      val confirmNow = System.currentTimeMillis()
      val forced = OtaPolicy.isForcedUpdate(manifest, currentVersionCode)
      val offerAllowed =
        OtaPolicy.shouldOfferUpdate(
          isNewerByTag = true,
          versionTag = displayTag,
          manifest = manifest,
          currentVersionCode = currentVersionCode,
          installId = getOrCreateOtaInstallId(context),
          manualCheck = manualCheck,
          skippedVersionTag = getSkippedVersionTag(context),
          skippedVersionCode = getSkippedVersionCode(context),
          snoozedVersionTag = getSnoozedVersionTag(context),
          snoozedVersionCode = getSnoozedVersionCode(context),
          snoozedUntilEpochMillis = getSnoozedUntilEpochMillis(context),
          nowEpochMillis = confirmNow,
        )
      if (!offerAllowed) {
        // Newer release exists, but policy hides it for now (skipped, snoozed,
        // outside the rollout, or not ahead by versionCode).
        withContext(Dispatchers.Main) {
          onSuccess(currentVersion, false, emptyList(), "", "", null, null, null, null, emptyList(), null, 0L, false)
        }
        return@withContext
      }

      val legacyAsset =
        (0 until assets.length())
          .map { assets.getJSONObject(it) }
          .firstOrNull { asset -> isCompatibleUniversalApk(asset.optString("name")) }
      val legacyUrl =
        legacyAsset
          ?.optString("browser_download_url")
          ?.takeIf { isAllowedReleaseAssetUrl(it) }
      val fallbackBytes =
        manifest?.fallbackApk?.sizeBytes?.takeIf { it > 0L }
          ?: legacyAsset?.optLong("size", 0L)?.takeIf { it > 0L }
      val universalSizeMB =
        fallbackBytes?.let { bytes ->
          String.format(java.util.Locale.US, "%.1f", bytes / (1024.0 * 1024.0))
        }
      val apkSizeInMB =
        fallbackBytes?.let { bytes ->
          String.format(java.util.Locale.US, "%.1f", bytes / (1024.0 * 1024.0))
        } ?: ""

      val parsedManifest = manifest
      val plan: List<ManifestSplitAsset>? =
        parsedManifest?.let { m ->
          val installed = collectInstalledSplitHashes(context)
          planSplitUpdate(m, installedAbi(installed, Build.SUPPORTED_ABIS.toList()), installed)
        }
      val preferredUrl = parsedManifest?.fallbackApk?.url ?: legacyUrl
      val targetVersionCode = parsedManifest?.versionCode ?: 0L
      saveOtaAvailableOffer(context, displayTag, targetVersionCode, forced)

      withContext(Dispatchers.Main) {
        if (parsedManifest != null && !plan.isNullOrEmpty()) {
          val splitSizeMB =
            String.format(java.util.Locale.US, "%.1f", plan.sumOf { it.sizeBytes } / (1024.0 * 1024.0))
          onSuccess(
            displayTag,
            true,
            changelogList,
            splitSizeMB,
            formattedReleaseDate,
            description,
            imageUrl,
            preferredUrl?.takeIf { it.isNotBlank() },
            parsedManifest,
            plan,
            universalSizeMB,
            targetVersionCode,
            forced,
          )
        } else if (!preferredUrl.isNullOrBlank()) {
          onSuccess(
            displayTag,
            true,
            changelogList,
            apkSizeInMB,
            formattedReleaseDate,
            description,
            imageUrl,
            preferredUrl,
            parsedManifest,
            emptyList(),
            null,
            targetVersionCode,
            forced,
          )
        } else {
          onError("A newer release is available, but it does not include a compatible RajTune APK yet.")
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e("UpdateCheck", "Error checking for updates: ${e.message}", e)
      withContext(Dispatchers.Main) { onError(context.getString(R.string.cant_check_updates)) }
    }
  }
}

/** Result of one OTA text fetch; [text] is null on a 304 or any non-200 answer. */
private data class FetchedText(val text: String?, val etag: String?)

private val OTA_ALLOWED_HOSTS =
  setOf(
    "api.github.com",
    "github.com",
    "release-assets.githubusercontent.com",
    "objects.githubusercontent.com",
    "objects-origin.githubusercontent.com",
    "nightly.link",
  )

/**
 * Fetches a small OTA text resource following redirects manually. GitHub
 * release-asset URLs redirect across hosts (github.com ->
 * release-assets.githubusercontent.com), which the old plain-URL code never
 * followed, so manifest/changelog fetches silently failed. Every hop must be
 * https on an allow-listed host. The first request may carry an [etag]; a 304
 * comes back as a null text so the caller can serve its cached copy.
 */
private fun fetchTextFollowingRedirects(urlText: String, etag: String?): FetchedText {
  var current = urlText
  var hops = 0
  while (true) {
    val url = URL(current)
    require(url.protocol == "https") { "Refusing non-https OTA fetch: $current" }
    require(url.host.lowercase() in OTA_ALLOWED_HOSTS) {
      "Refusing OTA fetch to untrusted host: ${url.host}"
    }
    val connection =
      (url.openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        connectTimeout = 15_000
        readTimeout = 15_000
        setRequestProperty(
          "User-Agent",
          "RajTune-OTA (+https://github.com/himangshurajg-bit/himangshu-music)",
        )
        setRequestProperty("Accept", "application/vnd.github+json, application/json;q=0.9, */*;q=0.8")
        if (!etag.isNullOrBlank() && hops == 0) {
          setRequestProperty("If-None-Match", etag)
        }
      }
    try {
      when (val code = connection.responseCode) {
        HttpURLConnection.HTTP_NOT_MODIFIED -> return FetchedText(null, etag)
        HttpURLConnection.HTTP_OK -> {
          val body = connection.inputStream.bufferedReader().use { it.readText() }
          return FetchedText(body, connection.getHeaderField("ETag") ?: etag)
        }
        in 300..399 -> {
          val location = connection.getHeaderField("Location")
          if (location.isNullOrBlank() || ++hops > 10) return FetchedText(null, etag)
          current = URL(url, location).toString()
        }
        else -> {
          Log.w("UpdateCheck", "OTA fetch got HTTP $code for ${url.host}")
          return FetchedText(null, etag)
        }
      }
    } finally {
      connection.disconnect()
    }
  }
}

/**
 * ETag-cached fetch for OTA text endpoints. The body and validator are kept
 * in the shared settings prefs; a 304 (or a network failure) serves the last
 * good copy instead of failing the whole update check.
 */
fun fetchTextCached(context: Context, key: String, urlText: String): String? {
  val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  val etagKey = "ota_etag_$key"
  val bodyKey = "ota_body_$key"
  val cachedEtag = prefs.getString(etagKey, null)
  val cachedBody = prefs.getString(bodyKey, null)
  val fetched =
    try {
      fetchTextFollowingRedirects(urlText, cachedEtag)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w("UpdateCheck", "OTA fetch failed for $key: ${e.message}")
      return cachedBody
    }
  val text = fetched.text ?: return cachedBody
  prefs
    .edit()
    .putString(bodyKey, text)
    .putString(etagKey, fetched.etag ?: cachedEtag)
    .apply()
  return text
}

// ---- OTA policy persistence (keys live alongside the other update prefs) ----

const val KEY_OTA_LAST_CHECK_EPOCH = "ota_last_check_epoch"

fun getLastCheckEpochMillis(context: Context): Long {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getLong(KEY_OTA_LAST_CHECK_EPOCH, 0L)
}

fun saveLastCheckEpochMillis(context: Context, epochMillis: Long) {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  sharedPrefs.edit().putLong(KEY_OTA_LAST_CHECK_EPOCH, epochMillis).apply()
}

const val KEY_OTA_INSTALL_ID = "ota_install_id"

/** Stable per-install random id used only to bucket rollout percentages. */
fun getOrCreateOtaInstallId(context: Context): String {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  sharedPrefs.getString(KEY_OTA_INSTALL_ID, null)?.takeIf { it.isNotBlank() }?.let { return it }
  val id = UUID.randomUUID().toString()
  sharedPrefs.edit().putString(KEY_OTA_INSTALL_ID, id).apply()
  return id
}

const val KEY_OTA_SKIPPED_TAG = "ota_skip_tag"
const val KEY_OTA_SKIPPED_CODE = "ota_skip_code"

fun saveSkippedVersion(context: Context, tag: String, versionCode: Long) {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  sharedPrefs
    .edit()
    .putString(KEY_OTA_SKIPPED_TAG, tag)
    .putLong(KEY_OTA_SKIPPED_CODE, versionCode)
    .apply()
}

fun getSkippedVersionTag(context: Context): String {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getString(KEY_OTA_SKIPPED_TAG, "") ?: ""
}

fun getSkippedVersionCode(context: Context): Long {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getLong(KEY_OTA_SKIPPED_CODE, 0L)
}

fun clearSkippedVersion(context: Context) {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  sharedPrefs.edit().remove(KEY_OTA_SKIPPED_TAG).remove(KEY_OTA_SKIPPED_CODE).apply()
}

const val KEY_OTA_SNOOZE_UNTIL = "ota_snooze_until"
const val KEY_OTA_SNOOZE_TAG = "ota_snooze_tag"
const val KEY_OTA_SNOOZE_CODE = "ota_snooze_code"

fun saveSnoozedOffer(context: Context, tag: String, versionCode: Long) {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  sharedPrefs
    .edit()
    .putLong(KEY_OTA_SNOOZE_UNTIL, System.currentTimeMillis() + OtaPolicy.SNOOZE_DURATION_MS)
    .putString(KEY_OTA_SNOOZE_TAG, tag)
    .putLong(KEY_OTA_SNOOZE_CODE, versionCode)
    .apply()
}

fun getSnoozedUntilEpochMillis(context: Context): Long {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getLong(KEY_OTA_SNOOZE_UNTIL, 0L)
}

fun getSnoozedVersionTag(context: Context): String {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getString(KEY_OTA_SNOOZE_TAG, "") ?: ""
}

fun getSnoozedVersionCode(context: Context): Long {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getLong(KEY_OTA_SNOOZE_CODE, 0L)
}

const val KEY_OTA_AVAILABLE_TAG = "ota_available_tag"
const val KEY_OTA_AVAILABLE_CODE = "ota_available_code"
const val KEY_OTA_AVAILABLE_FORCE = "ota_available_force"

/** Persists the latest offered release so other surfaces can reuse it; null tag clears. */
fun saveOtaAvailableOffer(context: Context, tag: String?, versionCode: Long, force: Boolean) {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  val editor = sharedPrefs.edit()
  if (tag.isNullOrBlank()) {
    editor
      .remove(KEY_OTA_AVAILABLE_TAG)
      .remove(KEY_OTA_AVAILABLE_CODE)
      .remove(KEY_OTA_AVAILABLE_FORCE)
  } else {
    editor
      .putString(KEY_OTA_AVAILABLE_TAG, tag)
      .putLong(KEY_OTA_AVAILABLE_CODE, versionCode)
      .putBoolean(KEY_OTA_AVAILABLE_FORCE, force)
  }
  editor.apply()
}

fun getOtaAvailableTag(context: Context): String {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getString(KEY_OTA_AVAILABLE_TAG, "") ?: ""
}

fun getOtaAvailableCode(context: Context): Long {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getLong(KEY_OTA_AVAILABLE_CODE, 0L)
}

fun getOtaAvailableForce(context: Context): Boolean {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getBoolean(KEY_OTA_AVAILABLE_FORCE, false)
}

/** Periodic background OTA check (every 12h, network required). */
fun scheduleOtaChecks(context: Context) {
  try {
    val request =
      PeriodicWorkRequestBuilder<OtaCheckWorker>(12, TimeUnit.HOURS)
        .setConstraints(
          Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        )
        .build()
    WorkManager.getInstance(context)
      .enqueueUniquePeriodicWork("ota_periodic_check", ExistingPeriodicWorkPolicy.UPDATE, request)
  } catch (e: Exception) {
    Log.w("UpdateCheck", "Could not schedule OTA checks: ${e.message}", e)
  }
}

fun cancelOtaChecks(context: Context) {
  try {
    WorkManager.getInstance(context).cancelUniqueWork("ota_periodic_check")
  } catch (_: Exception) {
  }
}

const val KEY_LAST_SEEN_CHANGELOG_VERSION = "last_seen_changelog_version"

fun getLastSeenChangelogVersion(context: Context): String {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  return sharedPrefs.getString(KEY_LAST_SEEN_CHANGELOG_VERSION, "") ?: ""
}

fun saveLastSeenChangelogVersion(context: Context, version: String) {
  val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  sharedPrefs.edit().putString(KEY_LAST_SEEN_CHANGELOG_VERSION, version).apply()
}

data class WhatsNewInfo(
  val changelog: List<ChangelogSection>,
  val description: String?,
)

/**
 * URLConnection defaults both connect and read timeouts to 0 (infinite) — opening a stream without
 * setting them can hang this Dispatchers.IO call indefinitely on a stalled request.
 */
private fun formatMiB(bytes: Long): String =
  if (bytes <= 0) "0.0 MiB" else String.format("%.1f MiB", bytes / (1024.0 * 1024.0))

/**
 * Looks up the release whose tag matches [currentVersion] (not necessarily the latest — the user
 * may be a version or two behind "latest" right after installing an update) and returns its
 * changelog, mirroring the parsing [checkForUpdate] does for the newest release. Fetches go
 * through the ETag cache + redirect-following helper, so a release-asset redirect no longer
 * silently empties the result.
 */
suspend fun fetchChangelogForVersion(context: Context, currentVersion: String): WhatsNewInfo? =
  withContext(Dispatchers.IO) {
    try {
      val cleanCurrent = currentVersion.removePrefix("b").removePrefix("v").trim()
      val releasesJson =
        fetchTextCached(
          context,
          "releases_list",
          "https://api.github.com/repos/himangshurajg-bit/himangshu-music/releases?per_page=100",
        )
          ?: return@withContext null
      val releases = JSONArray(releasesJson)

      var matchedRelease: JSONObject? = null
      for (i in 0 until releases.length()) {
        val release = releases.getJSONObject(i)
        val tagClean = release.getString("tag_name").removePrefix("b").removePrefix("v").trim()
        if (tagClean == cleanCurrent) {
          matchedRelease = release
          break
        }
      }
      val release = matchedRelease ?: return@withContext null
      val tag = release.getString("tag_name")

      val changelogList = mutableListOf<ChangelogSection>()
      var description: String? = null
      try {
        val changelogJsonText =
          fetchTextCached(
            context,
            "changelog_$tag",
            "https://github.com/himangshurajg-bit/himangshu-music/releases/download/${safeTag(tag)}/changelog.json",
          )
            ?: throw IOException("changelog.json unavailable")
        val changelogData = JSONObject(changelogJsonText)
        description = changelogData.optString("description").takeIf { it.isNotEmpty() }
        val changelogArray = changelogData.getJSONArray("changelog")
        for (j in 0 until changelogArray.length()) {
          val sectionObj = changelogArray.getJSONObject(j)
          val title = sectionObj.getString("title")
          val itemsArray = sectionObj.getJSONArray("items")
          val itemsList = mutableListOf<String>()
          for (k in 0 until itemsArray.length()) {
            itemsList.add(itemsArray.getString(k))
          }
          changelogList.add(ChangelogSection(title, itemsList))
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        var body = release.optString("body", "")
        val imageRegex = Regex("!\\[(.*?)\\]\\((.*?)\\)")
        imageRegex.find(body)?.let { match -> body = body.replace(match.value, "").trim() }
        val (parsedDesc, parsedSections) = parseMarkdownToSections(body)
        description = parsedDesc ?: body.takeIf { parsedSections.isEmpty() }
        changelogList.addAll(parsedSections)
      }

      if (changelogList.isEmpty() && description.isNullOrBlank()) return@withContext null
      WhatsNewInfo(changelogList, description)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e("WhatsNew", "Failed to fetch changelog for version $currentVersion: ${e.message}", e)
      null
    }
  }

@Composable
fun WhatsNewDialog(
  version: String,
  info: WhatsNewInfo,
  onDismiss: () -> Unit,
) {
  DefaultDialog(
    onDismiss = onDismiss,
    title = { Text(stringResource(R.string.whats_new_title, version)) },
    buttons = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } }
  ) {
    val (effectiveDescription, effectiveSections) =
      remember(info) {
        if (info.changelog.isNotEmpty()) {
          Pair(info.description?.takeIf { it.isNotBlank() }, info.changelog)
        } else if (!info.description.isNullOrBlank()) {
          parseMarkdownToSections(info.description)
        } else {
          Pair(null, emptyList())
        }
      }

    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
      effectiveDescription?.let { description ->
        item {
          Text(
            text = parseSimpleMarkdown(description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp)
          )
        }
      }
      effectiveSections.forEach { section ->
        if (section.title.isNotBlank()) {
          item {
            Text(
              text = section.title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
            )
          }
        }
        itemsIndexed(section.items) { index, changelogItem ->
          val shape =
            when {
              section.items.size == 1 -> detachedItemShape()
              index == 0 -> leadingItemShape()
              index == section.items.size - 1 -> endItemShape()
              else -> middleItemShape()
            }
          ChangelogItem(text = changelogItem, shape = shape)
          if (index != section.items.size - 1) {
            Spacer(modifier = Modifier.height(2.dp))
          }
        }
      }
    }
  }
}

fun String.extractUrls(): List<Pair<IntRange, String>> {
  val urlPattern =
    Pattern.compile("(?:^|[\\s])((https?://|www\\.|pic\\.)[\\w-]+(\\.[\\w-]+)+([/?].*)?)")
  val matcher = urlPattern.matcher(this)
  val urlList = mutableListOf<Pair<IntRange, String>>()

  while (matcher.find()) {
    val url = matcher.group(1)?.trim() ?: continue
    val range = IntRange(matcher.start(1), matcher.end(1) - 1)

    val fullUrl = if (url.startsWith("http")) url else "https://$url"
    urlList.add(range to fullUrl)
  }

  return urlList
}
