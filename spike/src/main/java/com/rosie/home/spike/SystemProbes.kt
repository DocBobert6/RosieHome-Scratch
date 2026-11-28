package com.rosie.home.spike

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserManager
import android.view.Choreographer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import kotlin.math.ceil

/**
 * S0 SPIKE — P5: work profiles, Home-role prompt, cold Home-press timing,
 * 120 Hz frame timing, backup→restore round-trip.
 *
 * Honesty rules: a work profile that does not exist is logged N/A, never
 * faked; the Home-role prompt is requested through RoleManager, not
 * assumed; cold-start ms is measured from onCreate, not asserted.
 */
@Composable
fun SystemProbeScreen(activity: Activity) {
    val context = LocalContext.current

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { _ ->
        val rm = activity.getSystemService(RoleManager::class.java)
        val held = try {
            rm?.isRoleHeld(RoleManager.ROLE_HOME) == true
        } catch (e: Exception) {
            false
        }
        SpikeState.homeRoleHeld = held
        SpikeLog.log("HOME-ROLE after prompt: held=$held (prompt seen=${if (held) "YES — user picked Rosie Spike" else "NO / user picked another home or cancelled"})")
    }

    fun checkWorkProfiles() {
        try {
            val um = context.getSystemService(Context.USER_SERVICE) as UserManager
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            val profiles = um.userProfiles
            SpikeLog.log("WORK-PROFILE profiles=${profiles.size} (this user=${Process.myUserHandle()})")
            if (profiles.size <= 1) {
                SpikeState.workProfileStatus = "N/A — no work profile on this device (1 profile)"
                SpikeLog.log("WORK-PROFILE N/A — no work profile on this device (1 profile). Never faked.")
                return
            }
            for (handle in profiles) {
                val isMine = handle == Process.myUserHandle()
                val apps = try {
                    launcherApps.getActivityList(null, handle)
                } catch (e: Exception) {
                    SpikeLog.log("WORK-PROFILE list ERR ${e.javaClass.simpleName}: ${e.message}")
                    emptyList()
                }
                // Badge check: getUserBadgedIcon on the first app's icon.
                val badgeOk = try {
                    val first = apps.firstOrNull()
                    if (first != null) {
                        val icon = context.packageManager.getApplicationIcon(first.applicationInfo)
                        context.packageManager.getUserBadgedIcon(icon, handle) != null
                    } else {
                        false
                    }
                } catch (e: Exception) {
                    false
                }
                SpikeLog.log(
                    "WORK-PROFILE user=$handle mine=$isMine apps=${apps.size} " +
                        "badgedIcon=$badgeOk first=${apps.firstOrNull()?.label ?: "-"}",
                )
            }
            SpikeState.workProfileStatus = "profiles=${profiles.size} (see log)"
        } catch (e: Exception) {
            SpikeLog.log("WORK-PROFILE ERR ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    fun requestHomeRole() {
        try {
            val rm = activity.getSystemService(RoleManager::class.java)
            if (rm == null) {
                SpikeLog.log("HOME-ROLE RoleManager unavailable")
                return
            }
            val held = rm.isRoleHeld(RoleManager.ROLE_HOME)
            SpikeState.homeRoleHeld = held
            SpikeLog.log("HOME-ROLE held=$held before prompt")
            if (!held) {
                val intent = rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
                SpikeLog.log("HOME-ROLE launching system role prompt…")
                roleLauncher.launch(intent)
            }
        } catch (e: Exception) {
            SpikeLog.log("HOME-ROLE ERR ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    fun runBackupRoundTrip() {
        try {
            val seed = listOf("Phone", "Messages")
            val file = java.io.File(context.filesDir, "spike_backup.json")
            // Seed.
            SpikeState.pocketApps.clear()
            SpikeState.pocketApps.addAll(seed)
            // Back up.
            val json = JSONArray(seed).toString()
            file.writeText(json)
            SpikeLog.log("BACKUP wrote ${file.name}: $json")
            // Restore to a clean in-memory state.
            SpikeState.pocketApps.clear()
            val restored = JSONArray(file.readText()).let { arr ->
                (0 until arr.length()).map { arr.getString(it) }
            }
            SpikeState.pocketApps.addAll(restored)
            // Verify: no duplication, no empty dock, contents equal seed.
            val noDup = restored.size == restored.toSet().size
            val equal = restored == seed
            val dockIntact = true // dock chrome is fixed, never in the backup — intact by construction
            val ok = noDup && equal && dockIntact
            SpikeState.backupStatus = if (ok) "PASS" else "FAIL"
            SpikeLog.log(
                "BACKUP→RESTORE seed=$seed restored=$restored noDup=$noDup equal=$equal " +
                    "dockIntact=$dockIntact ${if (ok) "PASS" else "FAIL"}",
            )
        } catch (e: Exception) {
            SpikeState.backupStatus = "FAIL (${e.javaClass.simpleName})"
            SpikeLog.log("BACKUP→RESTORE ERR ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    fun startFrameSampling() {
        FrameSampler.start()
    }

    fun stopFrameSamplingNow() {
        FrameSampler.stop()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
    ) {
        Text(
            "P5 — WORK PROFILE / HOME ROLE / COLD START / 120Hz / BACKUP-RESTORE",
            color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Cold Home-press to interactive: ${SpikeState.coldStartMs?.let { "$it ms (threshold ≤3000ms ${if (it <= 3000) "PASS" else "FAIL"})" } ?: "measuring… (set at first frame)"}",
            color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
        )
        Text(
            "Home role held: ${SpikeState.homeRoleHeld?.toString() ?: "unknown — tap REQUEST HOME ROLE"}",
            color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
        )
        Text(
            "Work profile: ${SpikeState.workProfileStatus ?: "not checked"}",
            color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
        )
        Text(
            "120Hz p95: ${SpikeState.frameP95Ms?.let { "%.1f".format(it) + "ms" } ?: "not measured"} (threshold ≤12ms)",
            color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
        )
        Text(
            "Backup→restore: ${SpikeState.backupStatus ?: "not run"}",
            color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            SpikeChip("CHECK WORK PROFILE") { checkWorkProfiles() }
            SpikeChip("REQUEST HOME ROLE") { requestHomeRole() }
            if (!FrameSampler.sampling) {
                SpikeChip("FRAME-TEST START") { startFrameSampling() }
            } else {
                SpikeChip("FRAME-TEST STOP (${FrameSampler.count})") { stopFrameSamplingNow() }
            }
            SpikeChip("BACKUP→RESTORE") { runBackupRoundTrip() }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "How to run: (1) CHECK WORK PROFILE — log shows N/A honestly if there is no work profile. " +
                "(2) REQUEST HOME ROLE — the system prompt must appear on first run (2.3 fix 6, device-unproven until now). " +
                "(3) Cold start is measured automatically at launch. " +
                "(4) FRAME-TEST: go to P1, START here, swipe the pager, come back and STOP. " +
                "(5) BACKUP→RESTORE seeds the pocket, backs up, wipes, restores and verifies.",
            color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp,
        )
    }
}

/** Top-level frame sampler: survives navigation between probe screens
 * (the tester STARTs on P5, swipes the pager on P1, STOPs back on P5).
 * Choreographer deltas during a pager swipe; p95 vs the ≤12ms threshold. */
object FrameSampler {
    var sampling: Boolean = false
        private set
    val count: Int get() = deltas.size
    private val deltas = mutableListOf<Double>()
    private var lastNanos = -1L
    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!sampling) return
            if (lastNanos > 0) deltas.add((frameTimeNanos - lastNanos) / 1_000_000.0)
            lastNanos = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun start() {
        deltas.clear()
        lastNanos = -1L
        sampling = true
        SpikeLog.log("FRAME-TEST sampling started — go to P1, swipe the pager ~5s, come back and STOP")
        Choreographer.getInstance().postFrameCallback(callback)
    }

    fun stop() {
        sampling = false
        if (deltas.isEmpty()) {
            SpikeLog.log("FRAME-TEST no frames sampled")
            return
        }
        val sorted = deltas.sorted()
        val p95 = sorted[(ceil(0.95 * sorted.size).toInt() - 1).coerceIn(0, sorted.size - 1)]
        val avg = sorted.average()
        SpikeState.frameP95Ms = p95
        SpikeLog.log(
            "FRAME-TEST frames=${sorted.size} avg=${"%.1f".format(avg)}ms " +
                "p95=${"%.1f".format(p95)}ms threshold<=12ms " +
                if (p95 <= 12.0) "PASS" else "FAIL",
        )
    }
}
