package ai.rusttv.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Bundle

/** Real private components so ordering, hiding and remote launch use RustTV's normal app model. */
internal object SourceTiles {
    // Keep the system packages available for input routing and updates.
    fun hidden(context: Context, pkg: String) =
        context.packageName == "ai.rusttv.launcher.trial" && pkg in hiddenPackages

    private val hiddenPackages = setOf(
        "com.mitv.tvhome.mitvplus", "com.xiaomi.mitv.tvmanager",
        "com.xiaomi.mitv.smartshare", "com.netflix.ninja", "com.mitv.tvhome.atv",
        "com.google.android.play.games", "com.android.vending", "com.iqiyi.i18n.tv",
        "com.mitv.livetv", "com.tcl.browser"
    )

    private val sources = listOf(HdmiActivity::class.java to "HDMI", AirPlayActivity::class.java to "AirPlay")

    fun entries(context: Context) = sources.map { (type, label) ->
        "${ComponentName(context, type).flattenToShortString()}\n$label\n-1"
    }

    fun art(context: Context, component: ComponentName): BitmapDrawable? {
        val label = sources.firstOrNull { ComponentName(context, it.first) == component }?.second ?: return null
        val bitmap = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG)
        val hdmi = label == "HDMI"
        ink.shader = LinearGradient(0f, 0f, 480f, 270f,
            if (hdmi) 0xff007970.toInt() else 0xff346bd9.toInt(),
            if (hdmi) 0xff073438.toInt() else 0xff242457.toInt(), Shader.TileMode.CLAMP)
        canvas.drawPaint(ink)
        ink.shader = null
        ink.color = Color.WHITE
        ink.strokeJoin = Paint.Join.ROUND
        ink.strokeWidth = 7f
        ink.style = Paint.Style.STROKE
        if (hdmi) {
            canvas.drawPath(Path().apply {
                moveTo(182f, 73f); lineTo(298f, 73f); lineTo(298f, 104f)
                lineTo(280f, 126f); lineTo(200f, 126f); lineTo(182f, 104f); close()
            }, ink)
            canvas.drawLine(208f, 97f, 272f, 97f, ink)
        } else {
            canvas.drawPath(Path().apply {
                moveTo(194f, 124f); lineTo(181f, 124f); lineTo(181f, 54f)
                lineTo(299f, 54f); lineTo(299f, 124f); lineTo(286f, 124f)
            }, ink)
            ink.style = Paint.Style.FILL
            canvas.drawPath(Path().apply {
                moveTo(240f, 96f); lineTo(277f, 140f); lineTo(203f, 140f); close()
            }, ink)
        }
        ink.style = Paint.Style.FILL
        ink.textAlign = Paint.Align.CENTER
        ink.textSize = 48f
        ink.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        canvas.drawText(label, 240f, 209f, ink)
        return BitmapDrawable(context.resources, bitmap)
    }
}

abstract class SourceActivity : Activity() {
    protected val river get() = android.os.Build.MODEL == "MiTV-MZTU0"

    // This firmware resolves an untyped passthrough URI to a web browser.
    protected fun tune(id: String): Boolean {
        val uri = TvContract.buildChannelUriForPassthroughInput(id)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, TvContract.Channels.CONTENT_ITEM_TYPE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (river) intent.setPackage("com.mitv.livetv")
        return try {
            startActivity(intent)
            finish()
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    private var dialog: AlertDialog? = null
    protected fun prompt(title: String) = AlertDialog.Builder(this).setTitle(title)
        .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
        .setOnCancelListener { finish() }

    protected fun showPrompt(builder: AlertDialog.Builder) {
        dialog?.dismiss()
        dialog = builder.show()
    }

    override fun onDestroy() {
        dialog?.dismiss()
        super.onDestroy()
    }
}

class HdmiActivity : SourceActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val inputs = if (river) {
            // Physical ports as reported by this board's TV Input Manager.
            (1..3).map { "HDMI $it" to "com.mediatek.tis/.HdmiInputService/HW${it + 1}" }
        } else try {
            getSystemService(TvInputManager::class.java)?.tvInputList.orEmpty()
                .filter { it.type == TvInputInfo.TYPE_HDMI && it.isPassthroughInput && it.parentId == null }
                .map { (it.loadLabel(this)?.toString()?.ifBlank { "HDMI" } ?: "HDMI") to it.id }
                .sortedBy { it.first }
        } catch (_: RuntimeException) {
            emptyList()
        }
        if (inputs.isEmpty()) return fallback()
        val labels = inputs.mapIndexed { index, (label, _) ->
            if (inputs.count { it.first == label } > 1) "$label (entry ${index + 1})" else label
        }
        showPrompt(prompt("HDMI inputs").setItems(labels.toTypedArray()) { _, i ->
            if (!tune(inputs[i].second)) fallback()
        })
    }

    private fun fallback() = showPrompt(prompt("HDMI").setMessage(
        "This TV did not expose a usable HDMI shortcut. Press Input or Source on your TV remote to select a port."))
}

class AirPlayActivity : SourceActivity() {
    private val prefs by lazy { getSharedPreferences("sources", MODE_PRIVATE) }
    private data class Entry(val label: String, val component: ComponentName, val category: String)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (river && tune("com.mediatek.AirplayAPK/.AirPlayTvInputService")) return
        val apps = listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
            .flatMap { category ->
                packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)
                    .map { it.activityInfo }
                    .filter { !SourceTiles.hidden(this, it.packageName) && it.exported && it.packageName != packageName && it.permission.isNullOrEmpty() }
                    .map { Entry(it.loadLabel(packageManager).toString(), ComponentName(it.packageName, it.name), category) }
            }.distinctBy { it.component }.sortedBy { it.label.lowercase() }
        val saved = apps.find { it.component.flattenToString() == prefs.getString("receiver", null) }
        if (saved == null) return choose(apps)
        showPrompt(prompt("AirPlay").setMessage(saved.label + "\n" + saved.component.packageName)
            .setPositiveButton("Open") { _, _ -> open(saved) }
            .setNeutralButton("Change app") { _, _ -> choose(apps) })
    }

    private fun choose(apps: List<Entry>) {
        val labels = apps.map { "${it.label}  ·  ${it.component.packageName}" }.toTypedArray()
        showPrompt(prompt("Choose an installed AirPlay receiver").setItems(labels) { _, index ->
            val app = apps[index]
            showPrompt(prompt("Use ${app.label}?").setMessage(
                "${app.component.packageName}\n\nThis shortcut opens an app. The selected app must support AirPlay.")
                .setPositiveButton("Save and open") { _, _ -> open(app) })
        }.setNeutralButton("No receiver?") { _, _ ->
            showPrompt(prompt("AirPlay").setMessage(
                "Use the TV’s built-in AirPlay menu if available, or install a trusted receiver separately. RustTV does not receive streams itself."))
        })
    }

    private fun open(app: Entry) {
        try {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(app.category).setComponent(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
            prefs.edit().putString("receiver", app.component.flattenToString()).apply()
            finish()
        } catch (_: RuntimeException) {
            prefs.edit().remove("receiver").apply()
            showPrompt(prompt("AirPlay").setMessage("Could not open this app. Choose another receiver next time."))
        }
    }
}
