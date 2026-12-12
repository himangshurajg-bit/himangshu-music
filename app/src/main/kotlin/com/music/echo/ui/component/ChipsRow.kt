package echo.music.iad1tya.ui.component

import android.annotation.SuppressLint
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import echo.music.iad1tya.R
import echo.music.iad1tya.ui.screens.OptionStats
import echo.music.iad1tya.ui.component.glass.glassPressSheen
import echo.music.iad1tya.ui.component.glass.glassRim
import echo.music.iad1tya.ui.component.glass.edgeLight
import echo.music.iad1tya.ui.component.glass.glassSelectionSheen
import echo.music.iad1tya.ui.component.glass.liquidGlide
import echo.music.iad1tya.ui.component.glass.rememberGlassMotion
import echo.music.iad1tya.ui.component.glass.selectionPopScale
import echo.music.iad1tya.ui.theme.rajGlass

@Composable
fun <E> ChipsRow(
  chips: List<Pair<E, String>>,
  currentValue: E,
  onValueUpdate: (E) -> Unit,
  modifier: Modifier = Modifier,
  containerColor: Color = rajGlass().fillTop.copy(alpha = rajGlass().pillAlpha),
  leading: (@Composable () -> Unit)? = null,
) {
  val glass = rajGlass()
  Row(
    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    modifier =
      modifier
        .fillMaxWidth()
        .padding(top = 8.dp, bottom = 4.dp)
        .horizontalScroll(rememberScrollState())
        .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)),
  ) {
    Spacer(Modifier.width(12.dp))

    if (leading != null) {
      leading()
      Spacer(Modifier.width(8.dp))
    }

    chips.forEach { (value, label) ->
      val isSelected = currentValue == value

      val cornerRadius by
        animateDpAsState(
          targetValue = 12.dp,
          animationSpec =
            spring(
              dampingRatio = Spring.DampingRatioMediumBouncy,
              stiffness = Spring.StiffnessMedium,
            ),
          label = "corner_radius",
        )

      val chipInteraction = remember(value) { MutableInteractionSource() }
      val motion = rememberGlassMotion()
      val pressed by chipInteraction.collectIsPressedAsState()
      val pressScale by
        animateFloatAsState(
          targetValue = if (pressed && motion.enabled) 0.94f else 1f,
          animationSpec = if (pressed) motion.press else motion.release,
          label = "chipPressScale",
        )
      val popScale = selectionPopScale(selected = isSelected)
      val chipShape = RoundedCornerShape(cornerRadius)

      Box(
        modifier =
          Modifier.graphicsLayer {
              scaleX = pressScale * popScale
              scaleY = pressScale * popScale
            }
            // The sheen layer below is a plain rectangle drawn at the chip's full size, so the whole
            // group is clipped to the chip shape: without this the band bleeds outside the rounded
            // pill and, at rest, paints a hard-edged rectangle beside every chip.
            .clip(chipShape)
            .then(
              if (pressed) Modifier.glassRim(color = glass.glowPrimary, shape = chipShape, alpha = 0.65f)
              else Modifier
            )
            // The rim light travels along the chip's edge, so a selected or pressed chip reads as
            // lit glass instead of a tinted rectangle.
            .edgeLight(color = glass.borderLight, shape = chipShape, alpha = 0.34f)
      ) {
      FilterChip(
        label = { Text(label) },
        selected = isSelected,
        colors =
          FilterChipDefaults.filterChipColors(
            containerColor = containerColor,
            selectedContainerColor = MaterialTheme.colorScheme.onSurface,
            selectedLabelColor = MaterialTheme.colorScheme.surface,
            selectedLeadingIconColor = MaterialTheme.colorScheme.surface,
          ),
        onClick = { onValueUpdate(value) },
        leadingIcon =
          if (isSelected) {
            {
              Icon(
                imageVector = Icons.Filled.Done,
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize),
              )
            }
          } else {
            null
          },
        shape = chipShape,
        interactionSource = chipInteraction,
        // Glass hairline on the unselected chips; the selected chip stays solid onSurface so it
        // reads as chosen rather than merely lit.
        border =
          if (isSelected) null
          else BorderStroke(1.dp, glass.borderLight.copy(alpha = 0.30f)),
        modifier =
          Modifier.animateContentSize(
              animationSpec =
                spring(
                  dampingRatio = Spring.DampingRatioMediumBouncy,
                  stiffness = Spring.StiffnessMedium,
                ),
            ),
      )

        // The liquid sheen rides above the chip, so it reads as light crossing the surface. It is
        // clipped to the chip shape by both the box above and the sheen's own shape clip.
        Box(
          modifier =
            Modifier.matchParentSize()
              .liquidGlide(color = glass.borderLight, shape = chipShape, alpha = 0.10f)
              .glassPressSheen(
                interactionSource = chipInteraction,
                color = glass.glowPrimary,
                shape = chipShape,
              )
              .glassSelectionSheen(
                selected = isSelected,
                color = glass.glowPrimary,
                shape = chipShape,
              )
        )
      }

      Spacer(Modifier.width(8.dp))
    }
  }
}

@SuppressLint("UnusedContentLambdaTargetStateParameter")
@Composable
fun <Int> ChoiceChipsRow(
  chips: List<Pair<Int, String>>,
  options: List<Pair<OptionStats, String>>,
  selectedOption: OptionStats,
  onSelectionChange: (OptionStats) -> Unit,
  currentValue: Int,
  onValueUpdate: (Int) -> Unit,
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  var expandIconDegree by remember { mutableFloatStateOf(0f) }
  val rotationAnimation by
    animateFloatAsState(
      targetValue = expandIconDegree,
      animationSpec = tween(durationMillis = 400),
      label = "rotation",
    )

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)),
    ) {
      Spacer(Modifier.width(12.dp))
      Box(contentAlignment = Alignment.Center) {
        FilterChip(
          selected = false,
          modifier = Modifier.padding(horizontal = 4.dp).liquidBounceFeedback(),
          onClick = {
            menuExpanded = !menuExpanded
            expandIconDegree -= 180
          },
          label = {
            Text(
              text =
                when (selectedOption) {
                  OptionStats.WEEKS -> stringResource(id = R.string.weeks)
                  OptionStats.MONTHS -> stringResource(id = R.string.months)
                  OptionStats.YEARS -> stringResource(id = R.string.years)
                  OptionStats.CONTINUOUS -> stringResource(id = R.string.continuous)
                },
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.Tune,
              contentDescription = null,
              modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
          },
          trailingIcon = {
            Icon(
              painter = painterResource(R.drawable.expand_more),
              contentDescription = null,
              modifier = Modifier.graphicsLayer(rotationZ = rotationAnimation),
            )
          },
          shape = RoundedCornerShape(16.dp),
          border = null,
          colors =
            FilterChipDefaults.filterChipColors(
              containerColor = containerColor,
              selectedContainerColor = MaterialTheme.colorScheme.onSurface,
              labelColor = MaterialTheme.colorScheme.onSurface,
              selectedLabelColor = MaterialTheme.colorScheme.surface,
            ),
        )

        DropdownMenu(
          expanded = menuExpanded,
          onDismissRequest = {
            menuExpanded = false
            expandIconDegree += 180
          },
        ) {
          options.forEach { option ->
            DropdownMenuItem(
              text = { Text(text = option.second) },
              onClick = {
                onSelectionChange(option.first)
                expandIconDegree += 180
                menuExpanded = false
              },
            )
          }
        }
      }

      Box(
        Modifier.height(FilterChipDefaults.Height)
          .padding(horizontal = 4.dp)
          .align(Alignment.CenterVertically),
      ) {
        VerticalDivider()
      }

      chips.forEach { (value, label) ->
        val isSelected = currentValue == value

        val cornerRadius by
          animateDpAsState(
            targetValue = 12.dp,
            animationSpec =
              spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
              ),
            label = "corner_radius",
          )

        FilterChip(
          label = { Text(label) },
          selected = isSelected,
          colors =
            FilterChipDefaults.filterChipColors(
              containerColor = containerColor,
              selectedContainerColor = MaterialTheme.colorScheme.onSurface,
              selectedLabelColor = MaterialTheme.colorScheme.surface,
              selectedLeadingIconColor = MaterialTheme.colorScheme.surface,
            ),
          onClick = { onValueUpdate(value) },
          leadingIcon =
            if (isSelected) {
              {
                Icon(
                  imageVector = Icons.Filled.Done,
                  contentDescription = null,
                  modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
              }
            } else {
              null
            },
          shape = RoundedCornerShape(cornerRadius),
          border = null,
          modifier =
            Modifier.padding(horizontal = 4.dp)
              .animateContentSize(
                animationSpec =
                  spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                  ),
              )
              .liquidBounceFeedback(),
        )
      }
    }
  }
}
