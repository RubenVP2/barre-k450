package com.k450.remote

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val vm: RemoteViewModel by viewModels()
    private val openIdSet = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) openIdSet.value = intent?.action == ACTION_IDSET
        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            var tab by rememberSaveable { mutableStateOf(Tab.REMOTE) }
            LaunchedEffect(openIdSet.value) {
                if (openIdSet.value) {
                    tab = Tab.IDSET
                    openIdSet.value = false
                }
            }
            val permission = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { vm.refresh() }
            K450Theme {
                RemoteApp(
                    state = state,
                    tab = tab,
                    onTab = { tab = it },
                    actions = Actions(
                        power = vm::power, mute = vm::mute,
                        volumeUp = vm::volumeUp, volumeDown = vm::volumeDown,
                        nextSource = vm::nextSource, source = vm::source,
                        playPause = vm::playPause, next = vm::next, previous = vm::previous,
                        surround = vm::surround, mode = vm::mode, cycleMode = vm::cycleMode,
                        woofer = vm::woofer, wooferStep = vm::wooferStep,
                        eq = vm::eq, eqReset = vm::eqReset,
                        applyPreset = vm::applyPreset, savePreset = vm::savePreset, deletePreset = vm::deletePreset,
                        startIdSet = vm::startIdSet, cancelIdSet = vm::cancelIdSet,
                        idSetResult = vm::idSetResult, idSetReset = vm::idSetReset,
                        useAudioAdapter = vm::useAudioAdapter,
                        connect = { vm.connect(it) }, disconnect = vm::disconnect,
                        askPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            }
                        },
                        openBluetooth = {
                            try {
                                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            } catch (_: ActivityNotFoundException) {
                                startActivity(Intent(Settings.ACTION_SETTINGS))
                            }
                        },
                        messageShown = vm::messageShown,
                    ),
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ACTION_IDSET) openIdSet.value = true
    }

    override fun onStart() {
        super.onStart()
        vm.refresh()
    }

    private companion object {
        const val ACTION_IDSET = "com.k450.remote.IDSET"
    }
}
