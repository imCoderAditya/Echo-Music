package com.it.music.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.it.music.BuildConfig
import com.it.music.R

private data class DrawerOption(
  val route: String,
  val label: String,
  val iconRes: Int,
  val badge: String? = null,
)

@Composable
fun HeaderOptionDrawerContent(
  currentRoute: String?,
  onNavigate: (String) -> Unit,
) {
  val primaryOptions =
    listOf(
      DrawerOption(
        route = "history",
        label = stringResource(R.string.history),
        iconRes = R.drawable.music_history,
      ),
      DrawerOption(
        route = "stats",
        label = stringResource(R.string.stats),
        iconRes = R.drawable.stats,
      ),
      DrawerOption(
        route = "listen_together_from_topbar",
        label = stringResource(R.string.together),
        iconRes = R.drawable.group_outlined,
        badge = "LIVE",
      ),
      DrawerOption(
        route = "wrapped",
        label = "XT Wrapped",
        iconRes = R.drawable.ic_echo_wrapped,
      ),
    )

  val systemOptions =
    listOf(
      DrawerOption(
        route = "settings/update",
        label = "Updates",
        iconRes = R.drawable.update,
      ),
      DrawerOption(
        route = "settings",
        label = stringResource(R.string.settings),
        iconRes = R.drawable.settings,
      ),
      DrawerOption(
        route = "settings/about",
        label = stringResource(R.string.about),
        iconRes = R.drawable.info,
      ),
    )

  ModalDrawerSheet(
    drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.width(304.dp),
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
    ) {
      // Brand Header Card
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
              Brush.linearGradient(
                colors =
                  listOf(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                  ),
              ),
            )
            .padding(20.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Box(
            modifier =
              Modifier.size(52.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
          ) {
            Image(
              painter = painterResource(R.drawable.ic_launcher_nobg),
              contentDescription = "XT Music",
              colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
              modifier = Modifier.size(34.dp),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "XT Music",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            ) {
              Text(
                text = "v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
        }
      }

      Text(
        text = "EXPLORE",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
      )

      primaryOptions.forEach { item ->
        NavigationDrawerItem(
          label = {
            Text(
              text = item.label,
              fontWeight = FontWeight.Medium,
            )
          },
          icon = {
            Icon(
              painter = painterResource(item.iconRes),
              contentDescription = item.label,
              modifier = Modifier.size(22.dp),
            )
          },
          badge =
            item.badge?.let { badgeText ->
              {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = MaterialTheme.colorScheme.primary,
                ) {
                  Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
              }
            },
          selected = currentRoute == item.route,
          onClick = { onNavigate(item.route) },
          modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
      }

      Spacer(Modifier.height(8.dp))
      HorizontalDivider(
        modifier = Modifier.padding(horizontal = 20.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
      )
      Spacer(Modifier.height(8.dp))

      Text(
        text = "APP & SYSTEM",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
      )

      systemOptions.forEach { item ->
        NavigationDrawerItem(
          label = {
            Text(
              text = item.label,
              fontWeight = FontWeight.Medium,
            )
          },
          icon = {
            Icon(
              painter = painterResource(item.iconRes),
              contentDescription = item.label,
              modifier = Modifier.size(22.dp),
            )
          },
          selected = currentRoute == item.route,
          onClick = { onNavigate(item.route) },
          modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
      }
    }
  }
}
