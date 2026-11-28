package com.rosie.home.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rosie.home.data.LayoutRepository
import com.rosie.home.model.AppModel
import com.rosie.home.model.RosieApp

/**
 * S1 homescreen shell — plain and functional, on purpose. A 4-column
 * grid of the Room-seeded starter set (launchable on tap), a status
 * card, onboarding, and the backup/restore + crash-export controls.
 *
 * NOT in S1: 7-pane carousel, Rosie dock, Pocket, drawer, material,
 * flip clock. Those are S2–S4 and must not be read into this screen.
 */
@Composable
fun HomeScreen(
    apps: List<RosieApp>,
    homeRoleHeld: Boolean?,
    preferredHome: Boolean?,
    onboardingDone: Boolean,
    seedRan: Boolean,
    statusLine: String,
    eventLog: List<String>,
    seedLog: List<String>,
    privateAppsHidden: Int,
    profilesSeen: Int,
    hasCrash: Boolean,
    repository: LayoutRepository,
    appModel: AppModel,
    onRequestHomeRole: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onFinishOnboarding: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportCrash: () -> Unit,
    onLaunchApp: (RosieApp) -> Unit,
    onLog: (String) -> Unit,
) {
    val layoutItems by repository.items.collectAsState(initial = emptyList())
    val byComponent = remember(apps) { apps.associateBy { it.component.flattenToString() } }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFFF4F7FA))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text(
            "Rosie Home — S1 shell",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1B83C4),
        )
        Text(
            "Launcher core 0.1.0-s1 · carousel, dock, Pocket, drawer and material arrive in S2–S4",
            fontSize = 12.sp,
            color = Color(0xFF44505A),
        )
        Spacer(Modifier.height(12.dp))

        // --- status card -------------------------------------------------
        Box(
            Modifier
                .fillMaxWidth()
                .background(Color.White, RoundedCornerShape(16.dp))
                .padding(14.dp),
        ) {
            Column {
                Text("Home role held: ${homeRoleHeld?.toString() ?: "…"}", fontSize = 14.sp)
                Text("Preferred Home: ${preferredHome?.toString() ?: "…"}", fontSize = 14.sp)
                Text("Apps listed: ${apps.size} (profiles: $profilesSeen, private-space hidden: $privateAppsHidden)", fontSize = 14.sp)
                Text("Starter set seeded this run: $seedRan", fontSize = 14.sp)
                Text(statusLine, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(12.dp))

        // --- onboarding (first run) --------------------------------------
        if (!onboardingDone) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFE8F3FB), RoundedCornerShape(16.dp))
                    .padding(14.dp),
            ) {
                Column {
                    Text("Welcome to Rosie Home", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Tap below to make Rosie your Home app — Android will ask you " +
                            "to confirm. You can change it any time in Settings → Home app.",
                        fontSize = 14.sp,
                    )
                    Text(
                        "Widgets arrive in a later stage: no widget permission is needed yet.",
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            onRequestHomeRole()
                            onFinishOnboarding()
                        }) { Text("Set Rosie as Home") }
                        OutlinedButton(onClick = onFinishOnboarding) { Text("Later") }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // --- starter grid (Room order) ------------------------------------
        Text("Starter apps", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (layoutItems.isEmpty()) {
            Text(
                "No starter apps yet — seeding runs on first launch. " +
                    "If this stays empty, none of Phone / Messages / Camera / Clock resolved on this device.",
                fontSize = 14.sp,
                color = Color(0xFF44505A),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(layoutItems, key = { it.id }) { item ->
                    val app = byComponent[item.componentName]
                    AppTile(
                        label = item.label.ifEmpty { item.componentName.substringAfterLast("/") },
                        componentName = item.componentName,
                        app = app,
                        appModel = appModel,
                        onLaunchApp = onLaunchApp,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        // --- Home role controls ------------------------------------------
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onRequestHomeRole) { Text("Set as Home") }
            OutlinedButton(onClick = onOpenHomeSettings) { Text("Home settings") }
        }
        Spacer(Modifier.height(12.dp))

        // --- backup / restore / crash ------------------------------------
        Text("Backup & crash", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onExportBackup) { Text("Export backup") }
            OutlinedButton(onClick = onImportBackup) { Text("Import backup") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onExportCrash,
                enabled = hasCrash,
            ) { Text(if (hasCrash) "Export last crash" else "No crash saved") }
        }
        Spacer(Modifier.height(12.dp))

        // --- logs ---------------------------------------------------------
        Text("Log", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        for (line in eventLog.take(10)) {
            Text(line, fontSize = 11.sp, color = Color(0xFF44505A))
        }
        if (seedLog.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            for (line in seedLog.takeLast(6)) {
                Text(line, fontSize = 11.sp, color = Color(0xFF44505A))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AppTile(
    label: String,
    componentName: String,
    app: RosieApp?,
    appModel: AppModel,
    onLaunchApp: (RosieApp) -> Unit,
) {
    val context = LocalContext.current
    val densityDpi = context.resources.displayMetrics.densityDpi
    val bitmap = remember(app, densityDpi) {
        val drawable: Drawable? = app?.let { appModel.iconFor(it, densityDpi) }
        drawable?.toBitmap()
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .aspectRatio(0.85f)
            .clickable(enabled = app != null) { app?.let(onLaunchApp) }
            .padding(4.dp),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = label,
                modifier = Modifier.size(56.dp),
            )
        } else {
            Box(
                Modifier
                    .size(56.dp)
                    .background(Color(0xFF1B83C4), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label.take(1),
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (app?.isWorkProfile == true) {
                Text(" (work)", fontSize = 10.sp, color = Color(0xFF8A94A0))
            }
        }
        if (app == null) {
            Text("(not installed)", fontSize = 10.sp, color = Color(0xFF8A94A0))
        }
    }
}

private fun Drawable.toBitmap(): Bitmap {
    val width = intrinsicWidth.takeIf { it > 0 } ?: 96
    val height = intrinsicHeight.takeIf { it > 0 } ?: 96
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    setBounds(0, 0, width, height)
    draw(canvas)
    return bitmap
}
