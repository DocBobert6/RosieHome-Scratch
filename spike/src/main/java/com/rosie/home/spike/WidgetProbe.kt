package com.rosie.home.spike

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * S0 SPIKE — P4 widget-host probe.
 *
 * Real system widget via AndroidView + AppWidgetHostView:
 * allocate → bindAppWidgetIdIfAllowed() → system bind UI.
 * Then resize, rotationY, restore after process death, and a
 * collection-widget scroll check (manual verdict buttons — whether a
 * provider is a collection widget cannot be known pre-bind, so the
 * verdict is recorded honestly by the tester, never faked).
 *
 * Host ID 1024 is persistent; the bound widget id is stored in
 * SharedPreferences so a relaunch after process death can restore it.
 */
@Composable
fun WidgetProbeScreen(activity: Activity) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("spike", Context.MODE_PRIVATE) }
    val appWidgetManager = remember { AppWidgetManager.getInstance(context) }
    val host = remember { AppWidgetHost(context, 1024) }

    var providers by remember { mutableStateOf<List<AppWidgetProviderInfo>>(emptyList()) }
    var selected by remember { mutableStateOf<AppWidgetProviderInfo?>(null) }
    var widgetId by remember { mutableStateOf(prefs.getInt("spike_widget_id", -1).takeIf { it >= 0 }) }
    var rotationDeg by remember { mutableStateOf(0f) }
    var sizePreset by remember { mutableStateOf(0) } // 0 = default, 1 = wide, 2 = tall
    var status by remember { mutableStateOf("idle") }

    // Host must be listening for createView / updates to work.
    DisposableEffect(host) {
        host.startListening()
        SpikeLog.log("WIDGET host.startListening() hostId=1024")
        onDispose { host.stopListening() }
    }

    // Restore after process death: a saved id is re-created on launch.
    LaunchedEffect(Unit) {
        providers = try {
            appWidgetManager.installedProviders
        } catch (e: Exception) {
            SpikeLog.log("WIDGET list providers ERR ${e.javaClass.simpleName}")
            emptyList()
        }
        SpikeLog.log("WIDGET installed providers=${providers.size}")
        if (selected == null) selected = providers.firstOrNull()
        val saved = prefs.getInt("spike_widget_id", -1)
        if (saved >= 0) {
            val info = try {
                appWidgetManager.getAppWidgetInfo(saved)
            } catch (e: Exception) {
                null
            }
            if (info != null) {
                widgetId = saved
                status = "restored id=$saved provider=${info.provider.className}"
                SpikeState.widgetStatus = status
                SpikeLog.log("WIDGET RESTORED after relaunch id=$saved provider=${info.provider.className} (process-death restore: PASS if this line appears after a kill + relaunch)")
            } else {
                SpikeLog.log("WIDGET saved id=$saved is stale (provider gone) — cleared")
                prefs.edit().remove("spike_widget_id").apply()
            }
        } else {
            SpikeLog.log("WIDGET no saved id — nothing to restore (bind one first)")
        }
    }

    val bindLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && widgetId != null) {
            status = "bound id=$widgetId (system bind UI OK)"
            SpikeState.widgetStatus = status
            SpikeLog.log("WIDGET bind OK via system UI id=$widgetId")
        } else {
            status = "bind DENIED/cancelled result=${result.resultCode}"
            SpikeLog.log("WIDGET bind DENIED or cancelled result=${result.resultCode} (user declined in system UI — not a code failure)")
        }
    }

    fun bindSelected() {
        val provider = selected ?: run {
            SpikeLog.log("WIDGET bind: no provider selected (no widgets installed?)")
            return
        }
        val id = host.allocateAppWidgetId()
        // NOTE: bindAppWidgetIdIfAllowed is on AppWidgetManager, not
        // AppWidgetHost (allocate is the host's method). The plan's
        // "allocate → bindAppWidgetIdIfAllowed()" spans both classes.
        val allowed = try {
            appWidgetManager.bindAppWidgetIdIfAllowed(id, provider.provider, null)
        } catch (e: Exception) {
            SpikeLog.log("WIDGET bindAppWidgetIdIfAllowed ERR ${e.javaClass.simpleName}: ${e.message}")
            false
        }
        if (allowed) {
            prefs.edit().putInt("spike_widget_id", id).apply()
            widgetId = id
            status = "bound id=$id provider=${provider.provider.className}"
            SpikeState.widgetStatus = status
            SpikeLog.log("WIDGET bound WITHOUT system UI id=$id provider=${provider.provider.className}")
        } else {
            widgetId = id
            // System bind UI (ACTION_APPWIDGET_BIND) — the launcher must
            // show this; BIND_APPWIDGET is signature-only and cannot be held.
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, Bundle())
            }
            SpikeLog.log("WIDGET bind needs system UI — launching ACTION_APPWIDGET_BIND id=$id")
            bindLauncher.launch(intent)
        }
    }

    fun resize() {
        val id = widgetId ?: run {
            SpikeLog.log("WIDGET resize: nothing bound")
            return
        }
        sizePreset = (sizePreset + 1) % 3
        val opts = Bundle()
        when (sizePreset) {
            1 -> {
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 400)
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 600)
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120)
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200)
            }
            2 -> {
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 200)
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 300)
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 400)
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 600)
            }
            else -> {
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 200)
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 400)
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120)
                opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 300)
            }
        }
        try {
            appWidgetManager.updateAppWidgetOptions(id, opts)
            SpikeLog.log("WIDGET resize preset=$sizePreset id=$id options updated (check the widget re-lays out)")
        } catch (e: Exception) {
            SpikeLog.log("WIDGET resize ERR ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
    ) {
        Text(
            "P4 — WIDGET HOST: one real system widget via AndroidView + AppWidgetHostView. " +
                "Bind it, resize it, rotate it, kill the app and relaunch to test restore.",
            color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(8.dp))
        Text("STATUS: $status", color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        Text(
            "Providers installed: ${providers.size} (tap one to select)",
            color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
        ) {
            for (p in providers.take(8)) {
                SpikeChip(
                    (if (p == selected) "● " else "") + p.provider.className.substringAfterLast(".").take(18),
                ) {
                    selected = p
                    SpikeLog.log("WIDGET selected provider=${p.provider.flattenToString()}")
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            SpikeChip("BIND WIDGET") { bindSelected() }
            SpikeChip("RESIZE") { resize() }
            SpikeChip("ROTATE +15°") {
                rotationDeg = (rotationDeg + 15f) % 360f
                SpikeLog.log("WIDGET rotationY=$rotationDeg (check the widget tilts with the page)")
            }
            SpikeChip("COLLECTION SCROLLS: YES") {
                SpikeLog.log("WIDGET collection scroll: YES (tester verdict — widget scrolled inside the page)")
            }
            SpikeChip("COLLECTION SCROLLS: NO") {
                SpikeLog.log("WIDGET collection scroll: NO (tester verdict — did not scroll inside the page)")
            }
            SpikeChip("CLEAR SAVED ID") {
                prefs.edit().remove("spike_widget_id").apply()
                widgetId = null
                SpikeLog.log("WIDGET saved id cleared")
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Restore test: bind a widget, then kill the app (swipe it away) and relaunch. " +
                "A 'WIDGET RESTORED' line in the log = process-death restore PASS.",
            color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp,
        )
        Spacer(Modifier.height(12.dp))
        // The hosted widget itself.
        val id = widgetId
        if (id != null) {
            androidx.compose.runtime.key(id) {
                BoxHostView(
                    host = host,
                    widgetId = id,
                    manager = appWidgetManager,
                    rotationDeg = rotationDeg,
                )
            }
        } else {
            Text(
                "No widget bound yet.",
                color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun BoxHostView(
    host: AppWidgetHost,
    widgetId: Int,
    manager: AppWidgetManager,
    rotationDeg: Float,
) {
    AndroidView(
        factory = { ctx ->
            val info = manager.getAppWidgetInfo(widgetId)
            host.createView(ctx, widgetId, info)
        },
        update = { view ->
            // rotationY on the host view itself: the widget tilts with the
            // page (the probe is about the View property, not a Compose layer).
            view.rotationY = rotationDeg
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(Color.White.copy(alpha = 0.08f)),
    )
}
