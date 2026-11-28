package com.rosie.home.spike

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * S0 SPIKE — shared log + shared spike state.
 *
 * One log list is shown on EVERY probe screen (top panel) so every
 * screenshot carries the mode, SDK, counters and results. Lines are
 * also written to logcat under tag "RosieSpike".
 */
object SpikeLog {
    const val TAG = "RosieSpike"
    val lines = mutableStateListOf<String>()

    fun log(line: String) {
        Log.i(TAG, line)
        lines.add(line)
        // Keep the panel bounded; oldest lines scroll off the top.
        while (lines.size > 220) lines.removeAt(0)
    }

    fun clear() {
        lines.clear()
    }
}

/**
 * Shared mutable spike state (singletons, not production architecture).
 * The pocket order is an ordered LIST (never a Set — the 2.0 order
 * scrambling bug must not return in a new costume; plan §4).
 */
object SpikeState {
    // Pocket contents, ordered. Empty by default (D10).
    val pocketApps = mutableStateListOf<String>()

    // Drag counters — drawer→pocket and workspace→pocket are SEPARATE
    // probes (P1 threshold: 5/5 each).
    var drawerAttempts by mutableStateOf(0)
    var drawerLands by mutableStateOf(0)
    var workspaceAttempts by mutableStateOf(0)
    var workspaceLands by mutableStateOf(0)
    var rejectedDrops by mutableStateOf(0)

    // P2 wrap counters.
    var wrapSwipes by mutableStateOf(0)
    var wrapCorrect by mutableStateOf(0)

    // P5 results, filled by the SystemProbes screen.
    var coldStartMs by mutableStateOf<Long?>(null)
    var homeRoleHeld by mutableStateOf<Boolean?>(null)
    var frameP95Ms by mutableStateOf<Double?>(null)
    var workProfileStatus by mutableStateOf<String?>(null)
    var backupStatus by mutableStateOf<String?>(null)

    // P4 widget status.
    var widgetStatus by mutableStateOf("not bound")
}
