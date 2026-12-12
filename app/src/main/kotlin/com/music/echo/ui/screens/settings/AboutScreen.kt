// Modified for the RajTune rebrand on 2026-11-20; upstream GPL-3.0 notices and attribution retained.
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package echo.music.iad1tya.ui.screens.settings

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import echo.music.iad1tya.BuildConfig
import echo.music.iad1tya.LocalPlayerAwareWindowInsets
import echo.music.iad1tya.R
import echo.music.iad1tya.ui.component.IconButton
import echo.music.iad1tya.ui.component.Material3SettingsGroup
import echo.music.iad1tya.ui.component.Material3SettingsItem
import echo.music.iad1tya.ui.utils.backToMain
import echo.music.iad1tya.ui.utils.openUpiPayment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
  navController: NavController,
  scrollBehavior: TopAppBarScrollBehavior,
  onBack: (() -> Unit)? = null,
  highlightKey: String? = null
) {
  val uriHandler = LocalUriHandler.current

  data class Contributor(val login: String, val avatarUrl: String, val htmlUrl: String)
  var contributors by remember { mutableStateOf<List<Contributor>>(emptyList()) }

  LaunchedEffect(Unit) {
    withContext(Dispatchers.IO) {
      try {
        val url = java.net.URL("https://api.github.com/repos/himangshurajg-bit/himangshu-music/contributors")
        val json = url.openStream().bufferedReader().use { it.readText() }
        val array = JSONArray(json)
        val list = mutableListOf<Contributor>()
        for (i in 0 until array.length()) {
          val obj = array.getJSONObject(i)
          list.add(
            Contributor(
              obj.getString("login"),
              obj.getString("avatar_url"),
              obj.getString("html_url")
            )
          )
        }
        contributors = list
      } catch (e: Exception) {
        e.printStackTrace()
      }
    }
  }
  val context = LocalContext.current

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.surface,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.about),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = { onBack?.invoke() ?: navController.navigateUp() },
            onLongClick = navController::backToMain,
          ) {
            Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
          }
        },
        windowInsets = TopAppBarDefaults.windowInsets,
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
          ),
        scrollBehavior = scrollBehavior,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(
            LocalPlayerAwareWindowInsets.current.only(
              WindowInsetsSides.Horizontal,
            ),
          ),
      contentPadding =
        PaddingValues(
          start = 16.dp,
          top = innerPadding.calculateTopPadding() + 8.dp,
          end = 16.dp,
          bottom =
            androidx.compose.foundation.layout.WindowInsets.systemBars
              .asPaddingValues()
              .calculateBottomPadding() + 32.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item { AboutAppCard() }

      if (contributors.isNotEmpty()) {
        item {
          Column(modifier = Modifier.fillMaxWidth()) {
            echo.music.iad1tya.ui.component.PreferenceGroupTitle(title = "RajTune contributors")
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              contributors.forEach { contributor ->
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.width(64.dp)
                ) {
                  coil3.compose.AsyncImage(
                    model = contributor.avatarUrl,
                    contentDescription = contributor.login,
                    modifier =
                      Modifier.size(48.dp).clip(CircleShape).clickable {
                        uriHandler.openUri(contributor.htmlUrl)
                      },
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                  )
                  Text(
                    text = contributor.login,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      item {
        Material3SettingsGroup(
          title = "Developer",
          items =
            listOf(
              Material3SettingsItem(
                icon = painterResource(R.drawable.website),
                title = { Text("Himangshu Raj Gogoi") },
                description = { Text("Maintainer · himangshurajg-bit.github.io/personal-portfolio") },
                onClick = { uriHandler.openUri("https://himangshurajg-bit.github.io/personal-portfolio/") }
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.telegram),
                title = { Text("Telegram @Himangshurajg") },
                description = { Text("Message the maintainer on Telegram") },
                onClick = { uriHandler.openUri("https://t.me/Himangshurajg") }
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.chat_msg),
                title = { Text("After payment: WhatsApp me") },
                description = { Text("Tell me what you need and include the UPI transaction reference") },
                onClick = { uriHandler.openUri("https://wa.me/qr/PNJOZ7CIUGU6N1") }
              )
            )
        )
      }

      item {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Scan to pay",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Image(
            painter = painterResource(R.drawable.ic_upi_qr),
            contentDescription = "UPI QR code for Himangshu Raj Gogoi",
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 24.dp)
                .aspectRatio(0.72f)
                .clip(RoundedCornerShape(16.dp)),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
          )
          Text(
            text = "Scan to pay with any UPI app",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "UPI ID: himangshurajg@okicici",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      item {
        Material3SettingsGroup(
          title = "Support RajTune",
          items =
            listOf(
              Material3SettingsItem(
                icon = painterResource(R.drawable.upi_new),
                title = { Text("Support via UPI") },
                description = { Text("himangshurajg@okicici") },
                onClick = {
                  context.openUpiPayment(
                    "upi://pay?pa=himangshurajg%40okicici&pn=Himangshu%20Raj%20Gogoi&tn=Support%20RajTune"
                  )
                }
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.buymeacoffee),
                title = { Text("Buy Me a Coffee") },
                description = { Text("buymeacoffee.com/Himangshuraj") },
                onClick = { uriHandler.openUri("https://www.buymeacoffee.com/Himangshuraj") }
              )
            )
        )
      }

      item {
        Material3SettingsGroup(
          title = "Custom work",
          items =
            listOf(
              Material3SettingsItem(
                icon = painterResource(R.drawable.upi_new),
                title = { Text("Icon change or addition · ₹50") },
                description = { Text("Pay via UPI for a custom icon request") },
                onClick = {
                  context.openUpiPayment(
                    "upi://pay?pa=himangshurajg%40okicici&pn=Himangshu%20Raj%20Gogoi&am=50.00&cu=INR&tn=RajTune%20icon%20request"
                  )
                }
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.upi_new),
                title = { Text("UI theme or small change · ₹100") },
                description = { Text("Pay via UPI for a theme or small change") },
                onClick = {
                  context.openUpiPayment(
                    "upi://pay?pa=himangshurajg%40okicici&pn=Himangshu%20Raj%20Gogoi&am=100.00&cu=INR&tn=RajTune%20UI%20change"
                  )
                }
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.upi_new),
                title = { Text("New feature · ₹150") },
                description = { Text("Pay via UPI for a new feature request") },
                onClick = {
                  context.openUpiPayment(
                    "upi://pay?pa=himangshurajg%40okicici&pn=Himangshu%20Raj%20Gogoi&am=150.00&cu=INR&tn=RajTune%20feature%20request"
                  )
                }
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.upi_new),
                title = { Text("Advanced feature or customization · ₹300") },
                description = { Text("Pay via UPI for advanced custom work") },
                onClick = {
                  context.openUpiPayment(
                    "upi://pay?pa=himangshurajg%40okicici&pn=Himangshu%20Raj%20Gogoi&am=300.00&cu=INR&tn=RajTune%20advanced%20request"
                  )
                }
              )
            )
        )
      }

      item {
        Material3SettingsGroup(
          title = "Open source",
          items =
            listOf(
              Material3SettingsItem(
                icon = painterResource(R.drawable.github),
                title = { Text("RajTune on GitHub") },
                description = { Text("Source code and releases") },
                onClick = { uriHandler.openUri("https://github.com/himangshurajg-bit/himangshu-music") }
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.github),
                title = { Text("Original project source") },
                description = { Text("GPL-3.0 source and attribution") },
                onClick = { uriHandler.openUri("https://github.com/EchoMusicApp/Echo-Music") }
              )
            )
        )
      }

    }
  }
}

@Composable
private fun AboutAppCard() {
  Column(
    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    var isEasterEggActive by remember { mutableStateOf(false) }
    val rotation by
      animateFloatAsState(
        targetValue = if (isEasterEggActive) 180f else 0f,
        animationSpec =
          spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "flip"
      )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by
      animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1f,
        animationSpec =
          spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
          ),
        label = "scale"
      )

    Box(
      modifier =
        Modifier.size(100.dp)
          .graphicsLayer {
            rotationY = rotation
            scaleX = scale
            scaleY = scale
            cameraDistance = 12f * density
          }
          .clip(CircleShape)
          .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = { isEasterEggActive = !isEasterEggActive }
          ),
      contentAlignment = Alignment.Center
    ) {
      if (rotation <= 90f) {
        Image(
          painter = painterResource(R.drawable.ic_launcher_nobg),
          contentDescription = null,
          colorFilter = ColorFilter.tint(if (isDark) Color.White else Color(0xFFEA3829)),
          modifier = Modifier.fillMaxSize()
        )
      } else {
        coil3.compose.AsyncImage(
          model = R.drawable.ic_launcher_nobg,
          contentDescription = null,
          modifier =
            Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }, // Un-flip the backside image
          contentScale = androidx.compose.ui.layout.ContentScale.Crop
        )
      }
    }

    Spacer(Modifier.height(4.dp))

    Text(
      text = "Himangshu Raj Gogoi",
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
      ) {
        Text(
          text = BuildConfig.VERSION_NAME,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Medium,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
      if (BuildConfig.DEBUG) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
        ) {
          Text(
            text = "DEBUG",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      } else {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f),
        ) {
          Text(
            text = BuildConfig.ARCHITECTURE.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }
    }
  }
}
