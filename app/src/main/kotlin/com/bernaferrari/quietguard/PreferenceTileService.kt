package com.bernaferrari.quietguard

import android.service.quicksettings.TileService
import android.util.Log
import com.bernaferrari.quietguard.data.preferences
import com.bernaferrari.quietguard.platform.ProtectionStateReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick-settings tile that reacts to [com.bernaferrari.quietguard.data.PreferencesRepository.changes].
 */
abstract class PreferenceTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watchJob: Job? = null

    protected abstract val logTag: String
    protected abstract val watchedKeys: Set<String>

    protected abstract fun updateTileState()

    override fun onStartListening() {
        Log.i(logTag, "Start listening")
        watchJob =
            scope.launch {
                launch {
                    applicationContext.preferences().changes.collect { changed ->
                        if (changed.any { it in watchedKeys }) {
                            updateTileState()
                        }
                    }
                }
                launch {
                    ProtectionStateReporter.state.collect { updateTileState() }
                }
            }
        updateTileState()
    }

    override fun onStopListening() {
        Log.i(logTag, "Stop listening")
        watchJob?.cancel()
        watchJob = null
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}