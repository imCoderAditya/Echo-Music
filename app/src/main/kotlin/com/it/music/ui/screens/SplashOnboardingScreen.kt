package com.it.music.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.it.music.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PREFS_NAME = "echomusic_settings"
private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"

fun isOnboardingCompleted(context: Context): Boolean =
  context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    .getBoolean(KEY_ONBOARDING_COMPLETED, false)

fun setOnboardingCompleted(context: Context) {
  context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    .edit()
    .putBoolean(KEY_ONBOARDING_COMPLETED, true)
    .apply()
}

private data class OnboardingPage(
  val title: String,
  val subtitle: String,
  val badge: String,
  val iconRes: Int,
  val accentColor: Color,
)

@Composable
fun AnimatedSplashOverlay(
  visible: Boolean,
  onSplashFinished: () -> Unit,
) {
  val logoScale = remember { Animatable(0.72f) }
  val logoAlpha = remember { Animatable(0f) }
  val textAlpha = remember { Animatable(0f) }

  LaunchedEffect(Unit) {
    launch {
      logoAlpha.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
    }
    launch {
      logoScale.animateTo(
        1f,
        animationSpec =
          spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
          ),
      )
    }
    delay(240)
    textAlpha.animateTo(1f, animationSpec = tween(450, easing = FastOutSlowInEasing))
    delay(750)
    onSplashFinished()
  }

  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(tween(200)),
    exit = fadeOut(tween(400)),
  ) {
    val bgTop = Color(0xFF0B0B10)
    val bgBottom = Color(0xFF141118)
    val accentRed = Color(0xFFEA3829)

    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Brush.verticalGradient(listOf(bgTop, bgBottom))),
      contentAlignment = Alignment.Center,
    ) {
      // Subtle radial glow behind logo
      Box(
        modifier =
          Modifier.size(280.dp)
            .alpha(logoAlpha.value * 0.45f)
            .background(
              Brush.radialGradient(
                colors = listOf(accentRed.copy(alpha = 0.5f), Color.Transparent),
              ),
            ),
      )

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(horizontal = 32.dp),
      ) {
        Box(
          modifier =
            Modifier.size(116.dp)
              .scale(logoScale.value)
              .alpha(logoAlpha.value)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.05f)),
          contentAlignment = Alignment.Center,
        ) {
          Image(
            painter = painterResource(R.drawable.ic_launcher_nobg),
            contentDescription = "IT Music",
            colorFilter = ColorFilter.tint(Color.White),
            modifier = Modifier.size(84.dp),
          )
        }

        Spacer(Modifier.height(24.dp))

        Text(
          text = "IT Music",
          style = MaterialTheme.typography.headlineLarge,
          fontWeight = FontWeight.Bold,
          color = Color.White,
          letterSpacing = 0.5.sp,
          modifier = Modifier.alpha(textAlpha.value),
        )

        Spacer(Modifier.height(6.dp))

        Text(
          text = "Pure Sound. Zero Limits.",
          style = MaterialTheme.typography.bodyMedium,
          color = Color.White.copy(alpha = 0.68f),
          letterSpacing = 0.4.sp,
          modifier = Modifier.alpha(textAlpha.value),
        )
      }
    }
  }
}

@Composable
fun OnboardingScreen(
  onComplete: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val pages =
    remember {
      listOf(
        OnboardingPage(
          title = "Stream Without Limits",
          subtitle =
            "Enjoy ad-free, crystal-clear music streaming with real-time synced lyrics and smart recommendations.",
          badge = "HI-RES AUDIO",
          iconRes = R.drawable.music_note,
          accentColor = Color(0xFFEA3829),
        ),
        OnboardingPage(
          title = "Listen Together",
          subtitle =
            "Create or join a live room and listen in perfect sync with friends anywhere in real time.",
          badge = "LIVE SYNC",
          iconRes = R.drawable.group_filled,
          accentColor = Color(0xFF6C63FF),
        ),
        OnboardingPage(
          title = "Offline & Always Fresh",
          subtitle =
            "Download your favorite tracks for offline playback and receive seamless in-app updates.",
          badge = "OFFLINE READY",
          iconRes = R.drawable.download,
          accentColor = Color(0xFF00BFA6),
        ),
      )
    }

  val pagerState = rememberPagerState(pageCount = { pages.size })
  val currentPage = pages[pagerState.currentPage]
  val isLastPage = pagerState.currentPage == pages.lastIndex

  val bgDark = Color(0xFF0A0A0F)
  val bgCard = Color(0xFF14141C)

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(bgDark)
        .systemBarsPadding(),
  ) {
    // Dynamic ambient top glow matching current slide accent
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(420.dp)
          .background(
            Brush.radialGradient(
              colors =
                listOf(
                  currentPage.accentColor.copy(alpha = 0.24f),
                  Color.Transparent,
                ),
            ),
          ),
    )

    Column(
      modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
      // Top bar with brand & Skip button
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Image(
            painter = painterResource(R.drawable.ic_launcher_nobg),
            contentDescription = null,
            colorFilter = ColorFilter.tint(Color.White),
            modifier = Modifier.size(28.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = "IT Music",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
          )
        }

        if (!isLastPage) {
          TextButton(
            onClick = {
              setOnboardingCompleted(context)
              onComplete()
            },
          ) {
            Text(
              text = "Skip",
              color = Color.White.copy(alpha = 0.72f),
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }

      // Pager content
      HorizontalPager(
        state = pagerState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      ) { index ->
        val page = pages[index]
        val iconScale by
          animateFloatAsState(
            targetValue = if (pagerState.currentPage == index) 1f else 0.85f,
            animationSpec =
              spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow,
              ),
            label = "iconScale",
          )

        Column(
          modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Surface(
            shape = RoundedCornerShape(36.dp),
            color = bgCard,
            tonalElevation = 4.dp,
            modifier = Modifier.size(164.dp).scale(iconScale),
          ) {
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .background(
                    Brush.linearGradient(
                      colors =
                        listOf(
                          page.accentColor.copy(alpha = 0.22f),
                          page.accentColor.copy(alpha = 0.05f),
                        ),
                    ),
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                painter = painterResource(page.iconRes),
                contentDescription = page.title,
                tint = Color.White,
                modifier = Modifier.size(68.dp),
              )
            }
          }

          Spacer(Modifier.height(36.dp))

          Surface(
            shape = RoundedCornerShape(50),
            color = page.accentColor.copy(alpha = 0.16f),
          ) {
            Text(
              text = page.badge,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = page.accentColor,
              letterSpacing = 1.2.sp,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
          }

          Spacer(Modifier.height(16.dp))

          Text(
            text = page.title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
          )

          Spacer(Modifier.height(12.dp))

          Text(
            text = page.subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
            lineHeight = 24.sp,
            modifier = Modifier.padding(horizontal = 8.dp),
          )
        }
      }

      // Bottom indicators + Next / Get Started button
      Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          repeat(pages.size) { idx ->
            val selected = pagerState.currentPage == idx
            val width by
              animateDpAsState(
                targetValue = if (selected) 28.dp else 8.dp,
                animationSpec = tween(250),
                label = "dotWidth",
              )
            Box(
              modifier =
                Modifier.height(8.dp)
                  .width(width)
                  .clip(CircleShape)
                  .background(
                    if (selected) currentPage.accentColor else Color.White.copy(alpha = 0.25f),
                  ),
            )
          }
        }

        Spacer(Modifier.height(28.dp))

        Button(
          onClick = {
            if (isLastPage) {
              setOnboardingCompleted(context)
              onComplete()
            } else {
              scope.launch {
                pagerState.animateScrollToPage(pagerState.currentPage + 1)
              }
            }
          },
          shape = RoundedCornerShape(18.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = currentPage.accentColor,
              contentColor = Color.White,
            ),
          modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
          Text(
            text = if (isLastPage) "Get Started" else "Continue",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Spacer(Modifier.width(8.dp))
          Icon(
            painter = painterResource(R.drawable.arrow_forward),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}
