package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.overlay.ProtonOverlayService
import com.example.ui.ProtonApp
import com.example.ui.ProtonViewModel

class MainActivity : ComponentActivity() {
    private var openAssistantFlag by mutableStateOf(false)
    private var startVoiceFlag by mutableStateOf(false)
    private var lastKeyDownTime = -1L
    private var lastKeyEventTime = -1L
    private var lastKeyCode = -1
    private var lastKeyAction = -1
    private var lastKeyDeviceId = -1

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.repeatCount == 0 &&
            event.action == lastKeyAction &&
            event.keyCode == lastKeyCode &&
            event.deviceId == lastKeyDeviceId &&
            event.downTime == lastKeyDownTime &&
            event.eventTime == lastKeyEventTime
        ) {
            return true
        }
        lastKeyAction = event.action
        lastKeyCode = event.keyCode
        lastKeyDeviceId = event.deviceId
        lastKeyDownTime = event.downTime
        lastKeyEventTime = event.eventTime
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        window.setBackgroundDrawableResource(R.color.proton_bg)
        openAssistantFlag = intent?.getBooleanExtra(ProtonOverlayService.EXTRA_OPEN_ASSISTANT, false) == true
        startVoiceFlag = intent?.getBooleanExtra(ProtonOverlayService.EXTRA_START_VOICE, false) == true
        setContent {
            val protonViewModel: ProtonViewModel = viewModel()
            ProtonApp(
                viewModel = protonViewModel,
                openAssistantOnLaunch = openAssistantFlag,
                startVoiceOnLaunch = startVoiceFlag,
                onAssistantLaunchHandled = {
                    openAssistantFlag = false
                    startVoiceFlag = false
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(ProtonOverlayService.EXTRA_OPEN_ASSISTANT, false)) {
            openAssistantFlag = true
        }
        if (intent.getBooleanExtra(ProtonOverlayService.EXTRA_START_VOICE, false)) {
            openAssistantFlag = true
            startVoiceFlag = true
        }
    }
}
