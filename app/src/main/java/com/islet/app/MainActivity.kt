package com.islet.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import com.islet.app.data.K
import com.islet.app.data.Prefs
import com.islet.app.ui.screens.AppColorsScreen
import com.islet.app.ui.screens.AppDetailScreen
import com.islet.app.ui.screens.AppearanceScreen
import com.islet.app.ui.screens.AppsScreen
import com.islet.app.ui.screens.BehaviorScreen
import com.islet.app.ui.screens.CallsScreen
import com.islet.app.ui.screens.EventsScreen
import com.islet.app.ui.screens.HelpScreen
import com.islet.app.ui.screens.HomeScreen
import com.islet.app.ui.screens.LockscreenScreen
import com.islet.app.ui.screens.NotificationsScreen
import com.islet.app.ui.screens.OnboardingScreen
import com.islet.app.ui.screens.PositionScreen
import com.islet.app.ui.screens.PauseAppsScreen
import com.islet.app.ui.screens.QuickAppsScreen
import com.islet.app.ui.screens.Route
import com.islet.app.ui.theme.IsletTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IsletTheme {
                val stack = remember { mutableStateListOf<Route>(if (Prefs[K.onboarded]) Route.Home else Route.Onboarding) }
                val go: (Route) -> Unit = { stack.add(it) }
                val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) else finish() }
                BackHandler(stack.size > 1) { back() }

                AnimatedContent(
                    targetState = stack.toList(),
                    transitionSpec = {
                        val forward = targetState.size >= initialState.size
                        val enter = slideInHorizontally(tween(280)) { if (forward) it else -it / 3 } + fadeIn(tween(200))
                        val exit = slideOutHorizontally(tween(280)) { if (forward) -it / 3 else it } + fadeOut(tween(200))
                        enter togetherWith exit
                    },
                    contentKey = { it.size to it.last() },
                    label = "nav",
                ) { s ->
                    when (val r = s.last()) {
                        Route.Onboarding -> OnboardingScreen(onSelectApps = { go(Route.Apps) }, onFinish = { stack.clear(); stack.add(Route.Home) })
                        Route.Home -> HomeScreen(go)
                        Route.Notifications -> NotificationsScreen(back, go)
                        Route.Apps -> AppsScreen(back, go)
                        is Route.AppDetail -> AppDetailScreen(r.pkg, back)
                        Route.Events -> EventsScreen(back)
                        Route.Behavior -> BehaviorScreen(back, go)
                        Route.QuickApps -> QuickAppsScreen(back)
                        Route.PauseApps -> PauseAppsScreen(back)
                        Route.Appearance -> AppearanceScreen(back, go)
                        Route.AppColors -> AppColorsScreen(back, go)
                        Route.Position -> PositionScreen(back)
                        Route.Lockscreen -> LockscreenScreen(back)
                        Route.Calls -> CallsScreen(back)
                        Route.Help -> HelpScreen(back)
                    }
                }
            }
        }
    }
}
