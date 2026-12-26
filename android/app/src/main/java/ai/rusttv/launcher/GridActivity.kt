package ai.rusttv.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*

/** A static TV grid. The Rust activity still owns the four tools and their state. */
class GridActivity : Activity() {
    private data class Item(val name: String, val id: String)
    private val prefs by lazy { getSharedPreferences("grid", MODE_PRIVATE) }
    private val unit get() = resources.displayMetrics.widthPixels / 1920f
    private fun px(n: Int) = (unit * n).toInt()
    private var previous = emptyList<Item>()
    private val buttons = mutableListOf<View>()
    private fun label(title: String, size: Int) = TextView(this).apply {
        text = title
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(Color.WHITE)
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px(size).toFloat())
        gravity = Gravity.CENTER
        isSingleLine = true
    }
    private fun panel(selected: Boolean) = GradientDrawable().apply {
        cornerRadius = px(23).toFloat()
        setColor(if (selected) 0xff203b43.toInt() else 0xff18212c.toInt())
        if (selected) setStroke(px(6), 0xff70f1cf.toInt())
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0xff0a1019.toInt()))
    }
    override fun onResume() {
        super.onResume()
        val items = Bridge.listApps(this).map {
            val parts = it.split('\n')
            Item(parts[1],parts[0])
        }.sortedBy {
            when (it.name) {
                "HDMI" -> "0"
                "AirPlay" -> "1"
                "30nama" -> "2"
                "YouTube" -> "3"
                else -> "4" + it.name.lowercase()
            }
        }
        if (previous == items && buttons.isNotEmpty()) return
        previous = items
        buttons.clear()
        val grid = GridLayout(this).apply {
            columnCount = 4
            rowCount = 3
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        val root = FrameLayout(this)
        root.addView(grid, FrameLayout.LayoutParams(-2,-2,Gravity.CENTER))
        val overflow = if (items.size > 10) items.drop(9) else emptyList()
        val shown = if (overflow.isEmpty()) items else items.take(9) + Item("More apps","more")
        for (item in shown + Item("Google TV","google") + Item("Menu","menu")) {
            val tile = FrameLayout(this).apply {
                id = View.generateViewId()
                isFocusable = true
                isClickable = true
                defaultFocusHighlightEnabled = false
                contentDescription = item.name
                background = panel(false)
                setOnFocusChangeListener { _, focused ->
                    background = panel(focused)
                    if (focused) prefs.edit().putString("focus",item.id).apply()
                }
            }
            val component = ComponentName.unflattenFromString(item.id)
            val art = component?.let { c ->
                SourceTiles.art(this, c) ?: runCatching {
                    packageManager.getActivityBanner(c) ?: packageManager.getApplicationBanner(c.packageName)
                }.getOrNull()
            }
            if (art != null) {
                val icon = ImageView(this).apply {
                    setImageDrawable(art)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
                    background = GradientDrawable().apply { cornerRadius = px(14).toFloat() }
                    clipToOutline = true
                }
                tile.addView(icon, FrameLayout.LayoutParams(px(400),px(225),Gravity.CENTER))
            } else {
                val icon = if (component != null) runCatching { packageManager.getActivityIcon(component) }.getOrNull() else null
                val content = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                }
                if (icon != null) content.addView(ImageView(this).apply { setImageDrawable(icon) },px(125),px(125))
                else content.addView(label(when (item.id) { "menu" -> "☰"; "google" -> "G"; else -> "•••" },60))
                content.addView(label(item.name,34))
                tile.addView(content)
            }
            tile.setOnClickListener {
                when (item.id) {
                    "google" -> {
                        val google = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                            .setPackage("com.google.android.apps.tv.launcherx")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        try {
                            startActivity(google)
                        } catch (_: RuntimeException) {
                            Toast.makeText(this, "Google TV is unavailable", Toast.LENGTH_SHORT).show()
                        }
                    }
                    "menu" -> startActivity(Intent(this,LauncherActivity::class.java))
                    "more" -> AlertDialog.Builder(this).setTitle("More apps")
                        .setItems(overflow.map { it.name }.toTypedArray()) { _,i -> launch(overflow[i]) }.show()
                    else -> launch(item)
                }
            }
            grid.addView(tile, GridLayout.LayoutParams().apply {
                width = px(432)
                height = px(257)
                setMargins(px(9),px(10),px(9),px(10))
            })
            buttons.add(tile)
        }
        val last = buttons.lastIndex
        buttons.forEachIndexed { i, button ->
            button.nextFocusLeftId = buttons[if (i % 4 == 0) i else i-1].id
            button.nextFocusRightId = buttons[if (i % 4 == 3 || i == last) i else i+1].id
            button.nextFocusUpId = buttons[if (i >= 4) i-4 else i].id
            button.nextFocusDownId = buttons[if (i / 4 == last / 4) i else minOf(last,i+4)].id
        }
        val saved = prefs.getString("focus",null)
        setContentView(root)
        buttons[if (saved == "menu") last else if (saved == "google") last-1 else shown.indexOfFirst { it.id == saved }.coerceAtLeast(0)].requestFocus()
    }
    private fun launch(item: Item) {
        if (!Bridge.launch(this,item.id)) Toast.makeText(this,"Could not open ${item.name}",Toast.LENGTH_SHORT).show()
    }
}
