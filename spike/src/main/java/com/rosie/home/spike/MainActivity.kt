package com.rosie.home.spike

import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Rosie Home S0 SPIKE — NOT production code. See spike/README.md.
// One APK, all probes, on-screen probe selector + log panel (mode, SDK,
// results) on every screen. Device results stay UNPROVEN until Robert
// runs it on his Pixel 10a and returns screenshots.

enum class Probe(val label: String) {
    P1("P1 DOCK+DRAG"),
    P2("P2 CAROUSEL+LEAP"),
    P3("P3 HAZE+D"),
    P4("P4 WIDGET"),
    P5("P5 SYSTEM"),
    P6("P6 2.3-MECH"),
    P7("P7 TOKENS"),
}

class MainActivity : ComponentActivity() {
    private val createTimeMs = SystemClock.uptimeMillis()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DProbe.result = probeBackdropRenderEffect()
        SpikeLog.log("SPIKE 0.1.0-s0 SDK=${Build.VERSION.SDK_INT} REL=${Build.VERSION.RELEASE} FP=…${Build.FINGERPRINT.takeLast(24)}")
        SpikeLog.log("D-PROBE ${DProbe.result} (FOUND = 37.2 native backdrop testable; MISSING = D not testable)")
        SpikeLog.log("FALLBACK: launcher-drawn wallpaper only; system wallpaper NEVER read for blur")
        setContent { SpikeApp(activity = this, createTimeMs = createTimeMs) }
    }
}

@Composable
private fun SpikeApp(activity: ComponentActivity, createTimeMs: Long) {
    var probe by remember { mutableStateOf(Probe.P1) }
    var logVisible by remember { mutableStateOf(true) }

    // Cold Home-press timing: onCreate -> first composed frame.
    LaunchedEffect(Unit) {
        val firstFrameMs = SystemClock.uptimeMillis() - createTimeMs
        SpikeState.coldStartMs = firstFrameMs
        SpikeLog.log("COLD-START onCreate->first frame ${firstFrameMs}ms (threshold <=3000ms ${if (firstFrameMs <= 3000) "PASS" else "FAIL"})")
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF0A0A0B))) {
        // --- probe selector (every screen) --------------------------------
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            for (p in Probe.entries) {
                Box(
                    Modifier
                        .background(
                            if (p == probe) Color.White else Color.Black.copy(alpha = 0.65f),
                            RoundedCornerShape(50),
                        )
                        .clickable { probe = p }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    Text(
                        p.label,
                        color = if (p == probe) Color.Black else Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (p == probe) FontWeight.Bold else FontWeight.Normal,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }

        // --- log panel (every screen; tap to hide) -------------------------
        if (logVisible) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .background(Color.Black.copy(alpha = 0.78f))
                    .clickable { logVisible = false }
                    .padding(8.dp),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(end = 4.dp),
                ) {
                    // Show the last 14 lines; full log is in logcat (RosieSpike).
                    val tail = SpikeLog.lines.takeLast(14)
                    for (line in tail) {
                        Text(
                            line,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 13.sp,
                        )
                    }
                    Text(
                        "— log ${SpikeLog.lines.size} lines (tap to hide; full log: adb logcat -s RosieSpike) —",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        } else {
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .background(Color.Black.copy(alpha = 0.78f))
                    .clickable { logVisible = true }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("SHOW LOG", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }

        // --- probe screens --------------------------------------------------
        // P1/P2/P3 share the homescreen surface (P3 must be measured on
        // the real pager path); the banner line names the active probe.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (probe) {
                Probe.P1, Probe.P2, Probe.P3 -> {
                    Column(Modifier.fillMaxSize()) {
                        Text(
                            when (probe) {
                                Probe.P1 -> "PROBE P1: dock + drag — long-press an app, drop it in the Pocket. 5 drawer + 5 workspace attempts."
                                Probe.P2 -> "PROBE P2: carousel + Leap — swipe panes (last wraps to first), AUTO-WRAP x10, LEAP for thumbnails. Indicator is flush with the dock top, hidden while Pocket is open."
                                else -> "PROBE P3: Haze over launcher-drawn wallpaper on the pager — OFFSET 0 / 0.5 screenshots, run tools/analyze_blur.py (edge ≥8px, checker ≤40%). D MODE over system wallpaper if D-PROBE FOUND."
                            },
                            color = Color.Yellow,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                        Box(Modifier.weight(1f)) { HomeScreen(activity = activity) }
                    }
                }
                Probe.P4 -> WidgetProbeScreen(activity = activity)
                Probe.P5 -> SystemProbeScreen(activity = activity)
                Probe.P6 -> P6Screen()
                Probe.P7 -> P7Screen()
            }
        }
    }
}
