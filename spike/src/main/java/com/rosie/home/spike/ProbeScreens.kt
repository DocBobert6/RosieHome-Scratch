package com.rosie.home.spike

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * S0 SPIKE — P6 (Stage 2.3 failure mechanism) and P7 (token table screen).
 *
 * P6 is an analysis, not a widget: the full text lives in
 * S0_DECISION_RECORD.md (Results table) and S0_BUILD_LOG.md. This screen
 * carries the same conclusion so the device run can screenshot it.
 */
@Composable
fun P6Screen() {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
    ) {
        P6Text("P6 — STAGE 2.3 FAILURE MECHANISM")
        P6Text("")
        P6Text("PROVEN (code + APK, from BUILD_LOG / plan §0):")
        P6Text("• 2.3's six fixes were real in the diff and APK-verified where checked: WRAP_CONTENT slots, pocket open during drags, starter-set XMLs rewritten (apktool decode of compiled default_workspace_4x5), capsule rim brightened, 'Drag apps here', Home-role prompt.")
        P6Text("• Device verdict (Robert, 2026-11-28): 'dock still not curved, same things still didn't work'. No video, no frames, no measurements exist. That is the whole record.")
        P6Text("")
        P6Text("UNKNOWN:")
        P6Text("• Whether the installed APK on his phone was actually #10 (version never confirmed from the device).")
        P6Text("• Whether the brightened capsule rim drawable in the APK is the one the device loads (the 2.3 check decoded the starter XMLs, NOT the dock drawable).")
        P6Text("• Whether the arc renders but reads as flat at his density/theme (no frame to judge).")
        P6Text("")
        P6Text("NAMED MECHANISM (leading hypothesis, evidence-cited):")
        P6Text("M2 — SHADOWED-RESOURCE / WRONG-COPY visual layer (the proven F2 pattern from 2.1). In 2.1 the F2 edit landed in the shadowed copy of default_workspace_*.xml while the device loaded the untouched overlay — the diff was real, the device never saw it. 2.3's visual fixes (rim, slots) were diff-proven but never APK-resource-proven for the dock drawable itself, and the one symptom a stale DB cannot explain (the curve is code, not DB) is exactly the visual-layer symptom.")
        P6Text("")
        P6Text("ALTERNATIVE (cheap to rule out): M4 — wrong APK on device (installed #9 instead of #10).")
        P6Text("")
        P6Text("DISCRIMINATING TEST (decides M2 vs M4 vs 'new mechanism'):")
        P6Text("1. apktool-decode APK #10's dock background drawable; compare its pixels against the 2.3 diff. If the APK drawable is the OLD one, M2 is proven.")
        P6Text("2. Robert confirms the installed versionCode on his phone (Settings > Apps > Rosie). If it is not #10, M4 is proven.")
        P6Text("3. One spike frame (P1, log panel visible): the spike dock is self-measured (custom Layout, no external sizing, no shadowed resources, single module, no overlays) and CHECK SLOTS prints the measured rects on screen — so 'still not curved' can never again be an unmeasured claim.")
        P6Text("")
        P6Text("HOW THE SPIKE DESIGN ADDRESSES IT:")
        P6Text("• No shadowed resources: single module, no Lawnchair overlays, no duplicate res/ copies.")
        P6Text("• Geometry is self-measured AND logged on-screen (CHECK SLOTS prints measured slot rects + bar height; the arc is drawn from the same radius/sagitta constants the log prints).")
        P6Text("• No DB-driven layout at all (pocket is an in-memory ordered list; first-run content is seeded in code).")
        P6Text("• The device run is specified to the frame (screenshot naming + tools/analyze_blur.py), so a visual verdict always carries a measurement.")
        P6Text("")
        P6Text("P6 VERDICT: mechanism NAMED (M2, hypothesis with cited evidence) + discriminating test specified. Definitive proof awaits the APK #10 decode + the spike frame — labelled as such in the decision record, not claimed as proven.")
    }
}

@Composable
private fun P6Text(text: String) {
    Text(text, color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
}

@Composable
fun P7Screen() {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
    ) {
        Text(
            "P7 — HAZE TOKEN→STYLE MAPPING + S0 TOKEN TABLE (PROPOSED, not locked)",
            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Lab px ≈ dp at 10a density (lab px × 3 web-scale ÷ 2.625 density ≈ ×1.14). Blur 20dp is PROVEN by the experiment sweep, not arithmetic. Rim/specular % have NO arithmetic conversion to Haze floats — picks are by side-by-side frame. Open variances are PROPOSED picks; Robert has not decided them.",
            color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(12.dp))
        Text("— HAZE MAPPING (resolves §3.2 mismatches) —", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        for (row in TokenTable.hazeRows) {
            Spacer(Modifier.height(8.dp))
            Text("SURFACE: ${row.surface}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Text("style: ${row.glassStyle}", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text("optics: ${row.optics}", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text("tint: ${row.tint}", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text("pointer: ${row.pointerResponse}", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        Spacer(Modifier.height(12.dp))
        Text("— S0 TOKEN TABLE —", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        for (row in TokenTable.rows) {
            Spacer(Modifier.height(8.dp))
            Text("TOKEN: ${row.token}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Text("lab: ${row.labValue}", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text("proposed: ${row.proposedDp ?: "—"} / alpha ${row.proposedAlpha ?: "—"}", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text("conversion: ${row.conversion}", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Full table also in S0_DECISION_RECORD.md (§P7). Frames prove it: P3 screenshots at offsets 0 / 0.5 + rest-vs-pressed dock frames.",
            color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontFamily = FontFamily.Monospace,
        )
    }
}
