package com.app.pullerrr

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import com.app.pullerrr.engine.AppBlueprint
import com.app.pullerrr.engine.AutomationEngine
import com.app.pullerrr.engine.GlobalAppLockGate
import com.app.pullerrr.engine.InsightsTracker
import com.app.pullerrr.engine.MaintenanceLockScreen
import com.app.pullerrr.engine.RemoteCloudSync
import com.app.pullerrr.engine.UserContentRepository
import com.app.pullerrr.ui.components.LocalAppStrings
import com.app.pullerrr.ui.components.OnboardingGate
import com.app.pullerrr.ui.components.WelcomePromoPopup
import com.app.pullerrr.ui.components.layoutDirectionForLanguage
import com.app.pullerrr.ui.components.localizedStrings
import com.app.pullerrr.ui.navigation.AppNavigation
import com.app.pullerrr.ui.theme.AppTheme
import com.app.pullerrr.updater.AppUpdateManager
import com.app.pullerrr.updater.AutoUpdateDialog
import com.app.pullerrr.utils.CrashHandler
import com.app.pullerrr.utils.NotificationInbox
import com.app.pullerrr.utils.ProfileManager
import com.app.pullerrr.utils.ThemeManager

class MainActivity : ComponentActivity() {

    private val enableUpdater: Boolean = "true".trim().equals("true", ignoreCase = true)

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashHandler.install(this)
        ThemeManager.init(this)
        ProfileManager.init(this)
        NotificationInbox.init(this)
        AppBlueprint.init(this)
        UserContentRepository.init(this)
        InsightsTracker.init(this)
        RemoteCloudSync.init(this)
        if (savedInstanceState == null) {
            InsightsTracker.recordAppOpen()
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (enableUpdater) {
            AppUpdateManager.checkForUpdatesOnLaunch(this)
        }

        setContent {
            val blueprint by AppBlueprint.stateFlow.collectAsState()
            val syncState by RemoteCloudSync.stateFlow.collectAsState()
            val updateState by AppUpdateManager.state.collectAsState()
            val syncScope = rememberCoroutineScope()

            val langCode = blueprint.extraString("app_language", "EN")
            val keepScreenAwake = blueprint.extraBool("keep_screen_awake", false)

            LaunchedEffect(Unit) {
                RemoteCloudSync.syncFromCloud(this@MainActivity)
            }

            LaunchedEffect(blueprint.modeExtrasJson) {
                AutomationEngine.evaluateAutoNightMode(this@MainActivity, blueprint)
            }

            DisposableEffect(keepScreenAwake) {
                if (keepScreenAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides layoutDirectionForLanguage(langCode),
                LocalAppStrings provides localizedStrings(langCode)
            ) {
                AppTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        if (syncState.maintenanceMode) {
                            MaintenanceLockScreen(
                                message = syncState.maintenanceMessage,
                                onRetry = {
                                    syncScope.launch {
                                        RemoteCloudSync.syncFromCloud(this@MainActivity)
                                    }
                                }
                            )
                        } else {
                            OnboardingGate {
                                GlobalAppLockGate {
                                    AppNavigation()
                                    WelcomePromoPopup()

                                    if (enableUpdater && updateState.shouldShowAutoUpdateDialog) {
                                        AutoUpdateDialog(
                                            state = updateState,
                                            onDismiss = { AppUpdateManager.dismissAutoUpdateDialog() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
