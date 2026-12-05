package com.xt.music.ui.utils



import com.xt.music.ui.utils.*
import echo.music.iad1tya.ui.utils.*
import androidx.navigation.NavController
import com.xt.music.ui.screens.Screens

fun NavController.backToMain() {
  val mainRoutes = Screens.MainScreens.map { it.route }

  while (
    previousBackStackEntry != null && currentBackStackEntry?.destination?.route !in mainRoutes
  ) {
    popBackStack()
  }
}
