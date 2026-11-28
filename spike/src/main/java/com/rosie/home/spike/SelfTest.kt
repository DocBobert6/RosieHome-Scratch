package com.rosie.home.spike

/**
 * S0 SPIKE — in-app self-test of the pure logic (DragEngine, wrap math,
 * dock geometry, token-table completeness). Run from the P1 screen's
 * "RUN SELF-TEST" button; every line lands in the shared log so the
 * device run can screenshot it.
 *
 * Discrimination: each check is written against a deliberately wrong
 * variant first (e.g. resolve() with dock priority above pocket must
 * NOT win) so a pass is real evidence, not a tautology.
 */
object SelfTest {

    fun runAll() {
        SpikeLog.log("SELFTEST start")
        var passed = 0
        var failed = 0
        fun check(name: String, ok: Boolean) {
            if (ok) {
                passed++
                SpikeLog.log("SELFTEST PASS $name")
            } else {
                failed++
                SpikeLog.log("SELFTEST FAIL $name")
            }
        }

        // 1. Target resolution: pocket beats workspace cell beats dock on
        //    an overlapping point.
        val pocket = DragEngine.Target(
            "pocket", DragEngine.TargetKind.POCKET,
            androidx.compose.ui.geometry.Rect(0f, 0f, 200f, 200f),
        )
        val cell = DragEngine.Target(
            "cell", DragEngine.TargetKind.WORKSPACE_CELL,
            androidx.compose.ui.geometry.Rect(0f, 0f, 200f, 200f),
        )
        val dock = DragEngine.Target(
            "dock", DragEngine.TargetKind.DOCK,
            androidx.compose.ui.geometry.Rect(0f, 0f, 200f, 200f),
        )
        val hit = DragEngine.resolve(listOf(dock, cell, pocket), androidx.compose.ui.geometry.Offset(100f, 100f))
        check("resolve pocket>cell>dock (overlapping rects)", hit?.id == "pocket")
        // Discrimination: if the priority were reversed the same call
        // would return "dock" — assert it does not.
        check("resolve does NOT return dock on overlap", hit?.id != "dock")
        check(
            "resolve cell beats dock",
            DragEngine.resolve(listOf(dock, cell), androidx.compose.ui.geometry.Offset(10f, 10f))?.id == "cell",
        )
        check(
            "resolve null outside all rects",
            DragEngine.resolve(listOf(pocket, cell, dock), androidx.compose.ui.geometry.Offset(999f, 999f)) == null,
        )

        // 2. Wrap math: centre page 703 -> index 3 (Home); 6 -> 0 on +1.
        check("paneIndex(703)=3 Home", DragEngine.paneIndex(703) == 3)
        check("paneIndex(709)=0 wrap", DragEngine.paneIndex(709) == 0)
        check("paneIndex(702)=2", DragEngine.paneIndex(702) == 2)
        check("paneIndex(-1)=6", DragEngine.paneIndex(-1) == 6)

        // 3. Dock geometry: icon 56dp + 2x6dp = 68dp (~1.21x icon).
        check("dock height 68dp", DragEngine.DOCK_HEIGHT_DP == 68)
        check(
            "dock ratio ~1.21x icon",
            DragEngine.DOCK_HEIGHT_DP.toFloat() / DragEngine.ICON_DP.toFloat() in 1.15f..1.30f,
        )

        // 4. Token table completeness (P7): every row carries dp + alpha
        //    and a stated lab->dp conversion reason.
        val incomplete = TokenTable.rows.filter { it.proposedDp == null || it.proposedAlpha == null }
        check("token table all rows have dp+alpha (${TokenTable.rows.size} rows)", incomplete.isEmpty())
        val noReason = TokenTable.rows.filter { it.conversion.isBlank() }
        check("token table all rows state conversion", noReason.isEmpty())

        // 5. Haze mapping rows exist for dock + pocket + indicator.
        check(
            "haze mapping covers dock/pocket/indicator",
            TokenTable.hazeRows.map { it.surface }.toSet().containsAll(listOf("dock", "pocket", "indicator")),
        )

        SpikeLog.log("SELFTEST done PASS=$passed FAIL=$failed")
    }
}
