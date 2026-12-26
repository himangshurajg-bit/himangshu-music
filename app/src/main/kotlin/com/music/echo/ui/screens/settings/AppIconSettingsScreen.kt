@file:OptIn(ExperimentalMaterial3Api::class)

package echo.music.iad1tya.ui.screens.settings

import android.app.Activity
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.navigation.NavController
import echo.music.iad1tya.LocalPlayerAwareWindowInsets
import echo.music.iad1tya.R
import echo.music.iad1tya.constants.AppIconTypeKey
import echo.music.iad1tya.constants.CustomShortcutIconPathKey
import echo.music.iad1tya.constants.CustomShortcutNameKey
import echo.music.iad1tya.utils.AppIconType
import echo.music.iad1tya.utils.CustomHomeShortcut
import echo.music.iad1tya.ui.component.glass.animatedAccentGlow
import echo.music.iad1tya.utils.CustomIconShortcut
import echo.music.iad1tya.utils.IconUtils
import echo.music.iad1tya.utils.rememberEnumPreference
import echo.music.iad1tya.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppIconSettingsScreen(
  navController: NavController,
  activity: Activity,
  snackbarHostState: SnackbarHostState,
) {
  val (appIconType, onAppIconTypeChange) =
    rememberEnumPreference(AppIconTypeKey, defaultValue = AppIconType.DEFAULT)
  val coroutineScope = rememberCoroutineScope()

  val context = LocalContext.current
  val (shortcutName, onShortcutNameChange) =
    rememberPreference(CustomShortcutNameKey, "RajTune")
  val (shortcutIconPath, onShortcutIconPathChange) =
    rememberPreference(CustomShortcutIconPathKey, "")

  val iconPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        coroutineScope.launch {
          val result =
            runCatching {
              withContext(Dispatchers.IO) { CustomHomeShortcut.saveIcon(context, uri) }
            }
          result
            .onSuccess { file ->
              onShortcutIconPathChange(file.absolutePath)
              snackbarHostState.showSnackbar("Custom shortcut icon selected")
            }
            .onFailure { error ->
              snackbarHostState.showSnackbar(error.message ?: "Couldn’t use that image")
            }
        }
      }
    }

  fun addCustomShortcut() {
    val customBitmap = CustomHomeShortcut.loadIcon(shortcutIconPath)
    val iconBitmap =
      customBitmap
        ?: ContextCompat.getDrawable(activity, R.mipmap.ic_launcher)?.toBitmap(512, 512)
    if (iconBitmap == null) {
      coroutineScope.launch { snackbarHostState.showSnackbar("Couldn’t load an app icon") }
      return
    }
    val requested = CustomHomeShortcut.requestPin(context, shortcutName, iconBitmap)
    if (customBitmap == null) iconBitmap.recycle()
    if (requested) {
      coroutineScope.launch {
        snackbarHostState.showSnackbar("Shortcut request sent; confirm it on your home screen")
      }
    } else {
      coroutineScope.launch {
        snackbarHostState.showSnackbar("This launcher doesn’t support pinned shortcuts")
      }
    }
  }

  // The picture the user picked for a custom home-screen icon, while they are framing it.
  var customIconSource by remember { mutableStateOf<Bitmap?>(null) }
  val pickCustomIcon =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri == null) return@rememberLauncherForActivityResult
      coroutineScope.launch {
        val bitmap = withContext(Dispatchers.IO) { CustomIconShortcut.decode(activity, uri) }
        if (bitmap != null) {
          customIconSource = bitmap
        } else {
          snackbarHostState.showSnackbar(activity.getString(R.string.custom_icon_failed))
        }
      }
    }

  fun startCustomIcon() {
    if (!CustomIconShortcut.isSupported(activity)) {
      coroutineScope.launch {
        snackbarHostState.showSnackbar(activity.getString(R.string.custom_icon_unsupported))
      }
      return
    }
    pickCustomIcon.launch(
      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
    )
  }

  fun addCustomIcon(source: Bitmap, zoom: Float, panX: Float, panY: Float, label: String) {
    coroutineScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          val icon = CustomIconShortcut.render(source, zoom, panX, panY)
          CustomIconShortcut.pin(activity, icon, label)
        }
      val message =
        when (result) {
          CustomIconShortcut.PinResult.REQUESTED -> R.string.custom_icon_confirm
          CustomIconShortcut.PinResult.UPDATED -> R.string.custom_icon_updated
          CustomIconShortcut.PinResult.FAILED -> R.string.custom_icon_failed
        }
      snackbarHostState.showSnackbar(activity.getString(message))
    }
  }

  customIconSource?.let { source ->
    CustomIconEditorDialog(
      source = source,
      defaultLabel = activity.getString(R.string.app_name),
      onDismiss = { customIconSource = null },
      onConfirm = { zoom, panX, panY, label ->
        customIconSource = null
        addCustomIcon(source, zoom, panX, panY, label)
      },
    )
  }

  fun handleIconChange(iconType: AppIconType) {
    if (appIconType == iconType) return
    onAppIconTypeChange(iconType)
    IconUtils.setIcon(activity, iconType)
    coroutineScope.launch {
      val result =
        snackbarHostState.showSnackbar(
          message = "Icon updated, restart to apply",
          actionLabel = "Restart",
        )
      if (result == SnackbarResult.ActionPerformed) {
        val packageManager = activity.packageManager
        val intent = packageManager.getLaunchIntentForPackage(activity.packageName)
        if (intent != null) {
          val componentName = intent.component
          val mainIntent = android.content.Intent.makeRestartActivityTask(componentName)
          activity.startActivity(mainIntent)
          Runtime.getRuntime().exit(0)
        }
      }
    }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.surface,
    topBar = {
      TopAppBar(
        title = { Text("App Icon", fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = { navController.navigateUp() }) {
            Icon(painter = painterResource(R.drawable.arrow_back), contentDescription = "Back")
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
      )
    },
  ) { innerPadding ->
    val icons =
      listOf(
          AppIconOption(
            AppIconType.CRAFT,
            "Craft",
            "Craft icon by CR3TO_",
            R.mipmap.ic_launcher_craft,
          ),
          AppIconOption(
            AppIconType.CAT,
            "Cat Icon",
            "A Pinkish cat-themed icon",
            R.mipmap.cat_icon,
          ),
          AppIconOption(
            AppIconType.CRAZY_BLUE,
            "Crazy Blue Icon",
            "A vibrant crazy blue icon",
            R.mipmap.crazy_blue_icon,
          ),
          AppIconOption(
            AppIconType.ECHO_CAT,
            "Echo Cat",
            "A playful cat by Alarp_Svc",
            R.mipmap.echo_cat_icon,
          ),
          AppIconOption(
            AppIconType.LEGACY,
            "Legacy Icon",
            "The OG Monochrome Icon",
            R.mipmap.legacy_icon,
          ),
          AppIconOption(
            AppIconType.DEFAULT,
            "Sunset Pearl Clef",
            "Pearlescent treble clef on a coral-to-red gradient",
            R.mipmap.ic_launcher,
          ),
          AppIconOption(
            AppIconType.CLEF_GOLD_BLUE,
            "Gold & Blue Clef",
            "Gold-and-blue treble clef on a vinyl-inspired badge",
            R.mipmap.clef_gold_blue,
          ),
          AppIconOption(
            AppIconType.CLEF_MONOCHROME,
            "Mono Clef",
            "White treble clef on black",
            R.mipmap.clef_monochrome,
          ),
          AppIconOption(
            AppIconType.CLEF_MONOCHROME_ALT,
            "Mono Clef Alt",
            "Alternate white treble-clef design on black",
            R.mipmap.clef_monochrome_alt,
          ),
          AppIconOption(
            AppIconType.USER_CLEF_MONOCHROME,
            "Black & White Clef",
            "Monochrome treble clef supplied by you",
            R.mipmap.user_clef_mono,
          ),
          AppIconOption(
            AppIconType.ITACHI_RED_1,
            "Itachi Red Moon I",
            "Red-moon Itachi artwork supplied by you",
            R.mipmap.itachi_red_1,
          ),
          AppIconOption(
            AppIconType.BEE_YELLOW,
            "Yellow Bee",
            "Yellow bee logo supplied by you",
            R.mipmap.bee_yellow,
          ),
          AppIconOption(
            AppIconType.CLEF_RED_CIRCLE,
            "Red Circle Clef",
            "Red treble clef in a circle supplied by you",
            R.mipmap.clef_red_circle,
          ),
          AppIconOption(
            AppIconType.ITACHI_RED_2,
            "Itachi Red Moon II",
            "Second red-moon Itachi artwork supplied by you",
            R.mipmap.itachi_red_2,
          ),
          AppIconOption(
            AppIconType.ANIME_MUSIC_BLUE,
            "Blue-Purple Anime Music",
            "Blue-purple anime music scene supplied by you",
            R.mipmap.anime_music_blue,
          ),
          AppIconOption(
            AppIconType.HEADPHONES_NEON,
            "Neon Music Headphones",
            "Neon blue-purple headphones and music icon supplied by you",
            R.mipmap.headphones_neon,
          ),
          AppIconOption(
            AppIconType.CLEF_SILVER_BLUE,
            "Clef Silver Blue",
            "Silver, blue and purple treble clef",
            R.mipmap.clef_silver_blue,
          ),
          AppIconOption(
            AppIconType.CLEF_VIOLET_BLUE,
            "Clef Violet Blue",
            "Violet-blue glowing treble clef",
            R.mipmap.clef_violet_blue,
          ),
          AppIconOption(
            AppIconType.CLEF_SILVER,
            "Clef Silver",
            "Polished silver treble clef",
            R.mipmap.clef_silver,
          ),
          AppIconOption(
            AppIconType.CLEF_CRIMSON,
            "Clef Crimson",
            "Bright red treble clef",
            R.mipmap.clef_crimson,
          ),
          AppIconOption(
            AppIconType.CLEF_GOLD,
            "Clef Gold",
            "Golden treble clef",
            R.mipmap.clef_gold,
          ),
          AppIconOption(
            AppIconType.CLEF_ELECTRIC_BLUE,
            "Clef Electric Blue",
            "Bright electric-blue treble clef",
            R.mipmap.clef_electric_blue,
          ),
          AppIconOption(
            AppIconType.CLEF_AMETHYST,
            "Clef Amethyst",
            "Faceted purple-pink treble clef",
            R.mipmap.clef_amethyst,
          ),
          AppIconOption(
            AppIconType.CLEF_MIDNIGHT,
            "Clef Midnight",
            "Dark purple treble clef",
            R.mipmap.clef_midnight,
          ),
          AppIconOption(
            AppIconType.CLEF_OPAL,
            "Clef Opal",
            "Iridescent white treble clef",
            R.mipmap.clef_opal,
          ),
          AppIconOption(
            AppIconType.CLEF_TURQUOISE,
            "Clef Turquoise",
            "Turquoise-cyan treble clef",
            R.mipmap.clef_turquoise,
          ),
          AppIconOption(
            AppIconType.CLEF_ROYAL_BLUE,
            "Clef Royal Blue",
            "Deep blue treble clef",
            R.mipmap.clef_royal_blue,
          ),
          AppIconOption(
            AppIconType.CLEF_ROSE_COPPER,
            "Clef Rose Copper",
            "Rose-copper treble clef",
            R.mipmap.clef_rose_copper,
          ),
          AppIconOption(
            AppIconType.CLEF_MAGENTA_ORANGE,
            "Clef Magenta Orange",
            "Magenta-orange treble clef",
            R.mipmap.clef_magenta_orange,
          ),
          AppIconOption(
            AppIconType.POOKIE,
            "Pookie Icon",
            "A Cute Pink icon",
            R.mipmap.pookie_icon,
          ),
          AppIconOption(
            AppIconType.SKY,
            "Sky Icon",
            "A beautiful sky-themed icon",
            R.mipmap.sky_icon,
          ),
          AppIconOption(
            AppIconType.NEON_GLASS,
            "Neon Glass",
            "A futuristic glowing neon glass icon",
            R.mipmap.ic_launcher_neon_glass,
          ),
          AppIconOption(
            AppIconType.GTA_6,
            "GTA 6",
            "Vice City sunset gradient with palm silhouettes",
            R.mipmap.ic_launcher_gta6,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE,
            "ArchiveTune",
            "ArchiveTune's original launcher icon",
            R.mipmap.archivetune_ic_launcher,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_SAKURA,
            "ArchiveTune Sakura",
            "ArchiveTune community icon by morieeattonkatsu",
            R.mipmap.archivetune_sakura_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_MARIN_KITAGAWA,
            "ArchiveTune Marin Kitagawa",
            "ArchiveTune community icon by raspweed",
            R.mipmap.archivetune_marin_kitagawa_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_FROSTWAVE_JAPANESE_WINTER,
            "ArchiveTune Frostwave - Japanese Winter",
            "ArchiveTune community icon by Animesh",
            R.mipmap.archivetune_frostwave_japanese_winter_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_SUZUME,
            "ArchiveTune Suzume",
            "ArchiveTune community icon by Animesh",
            R.mipmap.archivetune_suzume_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_SAKURA_RETRO,
            "ArchiveTune Sakura Retro",
            "ArchiveTune community icon by morrieeattonkatsu",
            R.mipmap.archivetune_sakura_retro_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_PIXELART,
            "ArchiveTune pixelart",
            "ArchiveTune community icon by BunglonMewing",
            R.mipmap.archivetune_pixelart_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_KANADE_TUNE,
            "ArchiveTune Kanade Tune",
            "ArchiveTune community icon by BunglonMewing",
            R.mipmap.archivetune_kanade_tune_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_HATSUNE_MIKU,
            "ArchiveTune Hatsune Miku",
            "ArchiveTune community icon by ValteMCPE",
            R.mipmap.archivetune_hatsune_miku_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_KAWAII_TUNE,
            "ArchiveTune Kawaiitune",
            "ArchiveTune community icon by cognitiveshadows03",
            R.mipmap.archivetune_kawaiitune_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_DEPTH,
            "ArchiveTune Depth",
            "ArchiveTune community icon by cognitiveshadows03",
            R.mipmap.archivetune_depth_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_NEON_VIBES,
            "ArchiveTune Neon Vibes",
            "ArchiveTune community icon by ValteMCPE",
            R.mipmap.archivetune_neon_vibes_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_AT6,
            "ArchiveTune AT6",
            "ArchiveTune community icon by DougAlvarenga",
            R.mipmap.archivetune_at6_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_MINECRAFT,
            "ArchiveTune Minecraft",
            "ArchiveTune community icon by BunglonMewing",
            R.mipmap.archivetune_minecraft_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_RAMADHAN,
            "ArchiveTune Ramadhan",
            "ArchiveTune community icon by BunglonMewing",
            R.mipmap.archivetune_ramadhan_icon,
          ),
          AppIconOption(
            AppIconType.ARCHIVETUNE_MINECRAFT_SAKURA,
            "ArchiveTune Minecraft Sakura",
            "ArchiveTune community icon by Sucuboy_u",
            R.mipmap.archivetune_minecraft_sakura_icon,
          ),
          AppIconOption(
            AppIconType.ZG_BOLD_WHITE,
            "ZG Bold on White",
            "ZG monogram launcher icon",
            R.mipmap.zg_bold_white,
          ),
          AppIconOption(
            AppIconType.ZG_BOLD_BLACK,
            "ZG Bold on Black",
            "ZG monogram launcher icon",
            R.mipmap.zg_bold_black,
          ),
          AppIconOption(
            AppIconType.ZG_SERIF_WHITE,
            "ZG Serif on White",
            "ZG monogram launcher icon",
            R.mipmap.zg_serif_white,
          ),
          AppIconOption(
            AppIconType.ZG_ITALIC_BLACK,
            "ZG Italic on Black",
            "ZG monogram launcher icon",
            R.mipmap.zg_italic_black,
          ),
          AppIconOption(
            AppIconType.ZG_THIN_WHITE,
            "ZG Thin on White",
            "ZG monogram launcher icon",
            R.mipmap.zg_thin_white,
          ),
          AppIconOption(
            AppIconType.ZG_CIRCLED_BLACK,
            "ZG Circled on Black",
            "ZG monogram launcher icon",
            R.mipmap.zg_circled_black,
          ),
          AppIconOption(
            AppIconType.ZG_EXTRABOLD_WHITE,
            "ZG Extra Bold on White",
            "ZG monogram launcher icon",
            R.mipmap.zg_extrabold_white,
          ),
          AppIconOption(
            AppIconType.ZG_CIRCLE_G_BLACK,
            "ZG Circle G on Black",
            "ZG monogram launcher icon",
            R.mipmap.zg_circle_g_black,
          ),
          AppIconOption(
            AppIconType.ZG_BLOCK_WHITE,
            "ZG Block on White",
            "ZG monogram launcher icon",
            R.mipmap.zg_block_white,
          ),
          AppIconOption(
            AppIconType.ZG_ORBIT_BLACK,
            "ZG Orbit on Black",
            "ZG monogram launcher icon",
            R.mipmap.zg_orbit_black,
          ),
      )
        .sortedBy { it.title.lowercase() }

    Column(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.surface)
          .verticalScroll(rememberScrollState())
          .windowInsetsPadding(
            LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
          )
          .padding(innerPadding)
          .padding(horizontal = 16.dp),
    ) {
      Spacer(modifier = Modifier.height(8.dp))

      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors =
          CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
      ) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable(onClick = ::startCustomIcon)
              .padding(horizontal = 20.dp, vertical = 16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            painter = painterResource(R.drawable.insert_photo),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp),
          )
          Spacer(modifier = Modifier.width(20.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.custom_icon_title),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = stringResource(R.string.custom_icon_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(20.dp))

      Card(
        // Live glowing treatment on the add-to-home-screen entry, matching Home/Settings.
        modifier =
          Modifier.fillMaxWidth()
            .animatedAccentGlow(
              color = MaterialTheme.colorScheme.primary,
              active = true,
              idleAlpha = 0.16f,
              activeAlpha = 0.28f,
            ),
        shape = RoundedCornerShape(24.dp),
        colors =
          CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
          Text(
            text = "Custom home-screen shortcut",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              "Choose a name and image for a home-screen shortcut. Android keeps the app-drawer name fixed; this creates a customizable shortcut.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedTextField(
            value = shortcutName,
            onValueChange = { onShortcutNameChange(it.take(40)) },
            label = { Text("Shortcut name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(12.dp))
          val previewBitmap =
            remember(shortcutIconPath) {
              CustomHomeShortcut.loadIcon(shortcutIconPath)?.asImageBitmap()
                ?: ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
                  ?.toBitmap(192, 192)
                  ?.asImageBitmap()
            }
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (previewBitmap != null) {
              Image(
                bitmap = previewBitmap,
                contentDescription = "Shortcut icon preview",
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)),
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (shortcutIconPath.isBlank()) "Using the app icon"
                  else "Custom image selected",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
              Text(
                text = "Pick a square image for best results",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Spacer(modifier = Modifier.height(12.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                iconPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
              },
            ) {
              Text("Choose image")
            }
            if (shortcutIconPath.isNotBlank()) {
              OutlinedButton(onClick = { onShortcutIconPathChange("") }) {
                Text("Use app icon")
              }
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Button(onClick = ::addCustomShortcut, modifier = Modifier.fillMaxWidth()) {
            Text("Add shortcut to home screen")
          }
        }
      }

      Text(
        text = "Choose your launcher icon",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 12.dp, start = 4.dp),
      )

      Column(modifier = Modifier.fillMaxWidth()) {
        icons.forEachIndexed { index, option ->
          val shape =
            when {
              icons.size == 1 -> RoundedCornerShape(24.dp)
              index == 0 ->
                RoundedCornerShape(
                  topStart = 24.dp,
                  topEnd = 24.dp,
                  bottomStart = 4.dp,
                  bottomEnd = 4.dp,
                )
              index == icons.size - 1 ->
                RoundedCornerShape(
                  topStart = 4.dp,
                  topEnd = 4.dp,
                  bottomStart = 24.dp,
                  bottomEnd = 24.dp,
                )
              else -> RoundedCornerShape(4.dp)
            }

          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = shape,
            colors =
              CardDefaults.cardColors(
                containerColor =
                  if (appIconType == option.type)
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                  else MaterialTheme.colorScheme.surfaceContainerHigh,
              ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          ) {
            AppIconRow(
              option = option,
              isSelected = (appIconType == option.type),
              onClick = { handleIconChange(option.type) },
            )
          }

          if (index < icons.size - 1) {
            Spacer(modifier = Modifier.height(2.dp))
          }
        }
      }

      Spacer(
        modifier =
          Modifier.windowInsetsPadding(
            LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom),
          ),
      )
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

data class AppIconOption(
  val type: AppIconType,
  val title: String,
  val description: String,
  val iconRes: Int,
)

@Composable
fun AppIconRow(option: AppIconOption, isSelected: Boolean, onClick: () -> Unit) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 20.dp, vertical = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val context = LocalContext.current
    val bitmap =
      remember(option.iconRes) {
        val drawable = ContextCompat.getDrawable(context, option.iconRes)
        drawable?.toBitmap(width = 192, height = 192)?.asImageBitmap()
      }

    Box(
      modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)),
      contentAlignment = Alignment.Center,
    ) {
      if (bitmap != null) {
        Image(
          bitmap = bitmap,
          contentDescription = null,
          modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
        )
      }
    }

    Spacer(modifier = Modifier.width(20.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = option.title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = option.description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Spacer(modifier = Modifier.width(8.dp))
    RadioButton(selected = isSelected, onClick = onClick)
  }
}
