package echo.music.iad1tya.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import echo.music.iad1tya.BuildConfig
import echo.music.iad1tya.LocalPlayerAwareWindowInsets
import echo.music.iad1tya.R
import echo.music.iad1tya.echomusic.component.UpdateInfoDialog
import echo.music.iad1tya.echomusic.updater.autoClearOldApks
import echo.music.iad1tya.echomusic.updater.cancelOtaChecks
import echo.music.iad1tya.echomusic.updater.clearSkippedVersion
import echo.music.iad1tya.echomusic.updater.fetchTextCached
import echo.music.iad1tya.echomusic.updater.getAutoUpdateCheckSetting
import echo.music.iad1tya.echomusic.updater.getBetaUpdatesSetting
import echo.music.iad1tya.echomusic.updater.getDownloadedApkCount
import echo.music.iad1tya.echomusic.updater.getSkippedVersionCode
import echo.music.iad1tya.echomusic.updater.getSkippedVersionTag
import echo.music.iad1tya.echomusic.updater.getUpdateAvailableState
import echo.music.iad1tya.echomusic.updater.getUpdateNotificationsSetting
import echo.music.iad1tya.echomusic.updater.saveAutoUpdateCheckSetting
import echo.music.iad1tya.echomusic.updater.saveBetaUpdatesSetting
import echo.music.iad1tya.echomusic.updater.saveUpdateNotificationsSetting
import echo.music.iad1tya.echomusic.updater.scheduleOtaChecks
import echo.music.iad1tya.ui.component.IconButton
import echo.music.iad1tya.ui.component.Material3SettingsGroup
import echo.music.iad1tya.ui.component.Material3SettingsItem
import echo.music.iad1tya.ui.utils.backToMain
import echo.music.iad1tya.ui.utils.parseMarkdownToSections
import echo.music.iad1tya.ui.utils.parseSimpleMarkdown
import org.json.JSONObject

/**
 * Settings screen for managing app updates, checking for new releases, and displaying the latest
 * release notes ("What's New").
 *
 * @param navController Navigation controller for screen transitions.
 * @param scrollBehavior Top app bar scroll behavior.
 * @param highlightKey Optional key to highlight a specific settings item.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSettings(
  navController: NavController,
  scrollBehavior: TopAppBarScrollBehavior,
  highlightKey: String? = null
) {
  val scrollState = androidx.compose.foundation.rememberScrollState()

  val context = LocalContext.current
  var autoUpdateEnabled by remember { mutableStateOf(getAutoUpdateCheckSetting(context)) }
  var updateNotificationsEnabled by remember {
    mutableStateOf(getUpdateNotificationsSetting(context))
  }
  var betaUpdatesEnabled by remember { mutableStateOf(getBetaUpdatesSetting(context)) }
  val isUpdateAvailable = getUpdateAvailableState(context) && autoUpdateEnabled
  var apkCount by remember { mutableStateOf(getDownloadedApkCount(context)) }
  var showInfoDialog by remember { mutableStateOf(false) }
  var releaseNotes by remember { mutableStateOf<String?>(null) }
  var skippedVersionTag by remember { mutableStateOf(getSkippedVersionTag(context)) }
  var skippedVersionCode by remember { mutableStateOf(getSkippedVersionCode(context)) }

  LaunchedEffect(betaUpdatesEnabled) {
    autoClearOldApks(context)
    apkCount = getDownloadedApkCount(context)

    // Timed, redirect-following, ETag-cached fetch (15s connect/read timeouts
    // inside fetchTextCached) instead of an unbounded URL.openStream() that
    // would hang this screen on a slow network. Beta users see the newest
    // listed release, mirroring checkForUpdate's channel choice.
    val notes =
      kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
          if (betaUpdatesEnabled) {
            val listJson =
              fetchTextCached(
                context,
                "releases_list",
                "https://api.github.com/repos/himangshurajg-bit/himangshu-music/releases?per_page=10",
              )
            val releases = org.json.JSONArray(listJson ?: "[]")
            var body: String? = null
            for (i in 0 until releases.length()) {
              val candidate = releases.optJSONObject(i) ?: continue
              if (candidate.optBoolean("draft", false)) continue
              body = candidate.optString("body", "").takeIf { it.isNotBlank() }
              if (body != null) break
            }
            body
          } else {
            val json =
              fetchTextCached(
                context,
                "releases_latest",
                "https://api.github.com/repos/himangshurajg-bit/himangshu-music/releases/latest",
              )
            json?.let { JSONObject(it).optString("body", "").takeIf { b -> b.isNotBlank() } }
          }
        } catch (e: kotlinx.coroutines.CancellationException) {
          throw e
        } catch (e: Exception) {
          null
        }
      }
    releaseNotes = notes
  }

  if (showInfoDialog) {
    UpdateInfoDialog(onDismiss = { showInfoDialog = false })
  }

  Column(
    Modifier.windowInsetsPadding(
        LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)
      )
      .verticalScroll(scrollState)
      .padding(horizontal = 16.dp),
  ) {
    Spacer(
      Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top))
    )

    Spacer(modifier = Modifier.height(16.dp))

    Material3SettingsGroup(
      scrollState = scrollState,
      title = stringResource(R.string.app_updates_title),
      items =
        listOf(
          Material3SettingsItem(
            isHighlighted = (highlightKey == stringResource(R.string.system_update)),
            icon = painterResource(R.drawable.update),
            title = { Text(stringResource(R.string.system_update)) },
            description = {
              if (isUpdateAvailable) {
                Text(
                  text = "New update is available",
                  color = androidx.compose.ui.graphics.Color.Red
                )
              } else {
                Text(stringResource(R.string.version, BuildConfig.VERSION_NAME))
              }
            },
            onClick = { navController.navigate("update") }
          )
        )
    )

    Text(
      text = "Check for updates, download the APK, and open Android’s installer here.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
    )

    Material3SettingsGroup(
      scrollState = scrollState,
      title = stringResource(R.string.app_updates_title),
      items =
        listOf(
          Material3SettingsItem(
            icon = painterResource(R.drawable.refresh),
            title = { Text(stringResource(R.string.auto_update_check)) },
            description = { Text(stringResource(R.string.auto_update_check_subtitle)) },
            trailingContent = {
              Switch(
                checked = autoUpdateEnabled,
                onCheckedChange = { enabled ->
                  autoUpdateEnabled = enabled
                  saveAutoUpdateCheckSetting(context, enabled)
                  if (enabled) {
                    scheduleOtaChecks(context)
                  } else {
                    cancelOtaChecks(context)
                  }
                },
              )
            },
            onClick = {
              val next = !autoUpdateEnabled
              autoUpdateEnabled = next
              saveAutoUpdateCheckSetting(context, next)
              if (next) {
                scheduleOtaChecks(context)
              } else {
                cancelOtaChecks(context)
              }
            },
          ),
          Material3SettingsItem(
            icon = painterResource(R.drawable.notification),
            title = { Text(stringResource(R.string.update_notifications)) },
            description = { Text(stringResource(R.string.update_notifications_subtitle)) },
            trailingContent = {
              Switch(
                checked = updateNotificationsEnabled,
                onCheckedChange = { enabled ->
                  updateNotificationsEnabled = enabled
                  saveUpdateNotificationsSetting(context, enabled)
                },
              )
            },
            onClick = {
              val next = !updateNotificationsEnabled
              updateNotificationsEnabled = next
              saveUpdateNotificationsSetting(context, next)
            },
          ),
          Material3SettingsItem(
            icon = painterResource(R.drawable.deployed_app_update),
            title = { Text(stringResource(R.string.beta_updates)) },
            description = { Text(stringResource(R.string.beta_updates_subtitle)) },
            trailingContent = {
              Switch(
                checked = betaUpdatesEnabled,
                onCheckedChange = { enabled ->
                  betaUpdatesEnabled = enabled
                  saveBetaUpdatesSetting(context, enabled)
                },
              )
            },
            onClick = {
              val next = !betaUpdatesEnabled
              betaUpdatesEnabled = next
              saveBetaUpdatesSetting(context, next)
            },
          ),
        ),
    )

    Spacer(modifier = Modifier.height(16.dp))

    if (skippedVersionTag.isNotBlank() || skippedVersionCode > 0L) {
      Material3SettingsGroup(
        scrollState = scrollState,
        title = stringResource(R.string.skipped_version_title),
        items =
          listOf(
            Material3SettingsItem(
              icon = painterResource(R.drawable.visibility_off),
              title = { Text(stringResource(R.string.skipped_version_title)) },
              description = {
                Text(
                  stringResource(
                    R.string.skipped_version,
                    skippedVersionTag.ifBlank { skippedVersionCode.toString() },
                  )
                )
              },
              trailingContent = {
                TextButton(
                  onClick = {
                    clearSkippedVersion(context)
                    skippedVersionTag = ""
                    skippedVersionCode = 0L
                  }
                ) {
                  Text(stringResource(R.string.ota_clear))
                }
              },
              onClick = {
                clearSkippedVersion(context)
                skippedVersionTag = ""
                skippedVersionCode = 0L
              },
            )
          ),
      )

      Spacer(modifier = Modifier.height(16.dp))
    }

    // Manual door for a split set he already has; the in-app update path is unchanged.
    ManualSplitInstallCard()
    Spacer(modifier = Modifier.height(16.dp))

    releaseNotes?.let { notes ->
      echo.music.iad1tya.ui.component.PreferenceGroupTitle(title = "What's New")
      androidx.compose.material3.Card(
        modifier = Modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        colors =
          androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
          ),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 0.dp)
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
          val (effectiveDescription, effectiveSections) =
            remember(notes) { parseMarkdownToSections(notes) }

          if (!effectiveDescription.isNullOrBlank()) {
            Text(
              text = parseSimpleMarkdown(effectiveDescription, MaterialTheme.colorScheme.primary),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(bottom = 8.dp)
            )
          }

          if (effectiveSections.isNotEmpty()) {
            effectiveSections.forEachIndexed { sectionIndex, section ->
              if (section.title.isNotBlank()) {
                Text(
                  text = parseSimpleMarkdown(section.title, MaterialTheme.colorScheme.primary),
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                  modifier =
                    Modifier.padding(
                      top =
                        if (sectionIndex == 0 && effectiveDescription.isNullOrBlank()) 0.dp
                        else 10.dp,
                      bottom = 4.dp
                    )
                )
              }
              section.items.forEach { item ->
                if (item.isNotBlank()) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Text(
                      text = "•",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.primary,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = parseSimpleMarkdown(item.trim(), MaterialTheme.colorScheme.primary),
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.weight(1f)
                    )
                  }
                }
              }
            }
          } else if (effectiveDescription.isNullOrBlank()) {
            Text(
              text = parseSimpleMarkdown(notes, MaterialTheme.colorScheme.primary),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }

    Spacer(modifier = Modifier.height(16.dp))

    Spacer(
      Modifier.windowInsetsPadding(
        LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)
      )
    )
  }

  TopAppBar(
    title = { Text(stringResource(R.string.update_settings_title)) },
    navigationIcon = {
      IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
      }
    }
  )
}
