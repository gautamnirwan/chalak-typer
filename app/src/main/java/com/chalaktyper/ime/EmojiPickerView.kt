package com.chalaktyper.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.chalaktyper.R
import com.chalaktyper.data.AppSettings

class EmojiPickerView(
    context: Context,
    private val onEmojiSelected: (String) -> Unit,
    private val onBackspace: () -> Boolean,
    private val onBackToKeyboard: () -> Unit
) : LinearLayout(context) {

    private enum class Category(val icon: String, val emojis: List<String>) {
        RECENT("🕒", emptyList()),
        SMILEYS(
            "😀",
            listOf(
                "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂",
                "🙂", "🙃", "😉", "😊", "😇", "🥰", "😍", "🤩",
                "😘", "😗", "😚", "😋", "😛", "😜", "🤪", "😝",
                "🤑", "🤗", "🤭", "🤫", "🤔", "🤐", "🤨", "😐",
                "😑", "😶", "😏", "😒", "🙄", "😬", "😌", "😔",
                "😪", "😴", "😷", "🤒", "🤯", "🥳", "😎", "🤓",
                "😕", "😟", "😮", "😲", "😳", "🥺", "😭", "😤"
            )
        ),
        GESTURES(
            "👋",
            listOf(
                "👋", "🤚", "🖐️", "✋", "🖖", "👌", "🤌", "🤏",
                "✌️", "🤞", "🤟", "🤘", "🤙", "👈", "👉", "👆",
                "👇", "☝️", "👍", "👎", "✊", "👊", "🤛", "🤜",
                "👏", "🙌", "🫶", "👐", "🤲", "🤝", "🙏", "💪"
            )
        ),
        HEARTS(
            "❤️",
            listOf(
                "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
                "🤎", "💔", "❤️‍🔥", "💕", "💞", "💓", "💗", "💖",
                "💘", "💝", "✨", "⭐", "🌟", "💫", "🔥", "💯"
            )
        ),
        OBJECTS(
            "🚀",
            listOf(
                "🚀", "💻", "📱", "⌚", "🎧", "📷", "🎥", "💡",
                "📌", "📍", "📝", "📅", "📊", "📈", "💼", "☕",
                "🍕", "🍔", "🎉", "🎊", "🏆", "🎯", "⚡", "🌍"
            )
        ),
        SYMBOLS(
            "☑️",
            listOf(
                "✅", "❌", "⚠️", "❓", "❗", "💬", "💭", "🔄",
                "➡️", "⬅️", "⬆️", "⬇️", "↗️", "🔔", "🔒", "🔓",
                "➕", "➖", "✖️", "➗", "♾️", "©️", "®️", "™️"
            )
        )
    }

    private val density = context.resources.displayMetrics.density
    private var selectedCategory: Category = Category.SMILEYS
    private var recentEmojis: List<String> = emptyList()
    private var palette: ImePalette = ImePalette.resolve(context, AppSettings())
    private val categoryButtons = mutableMapOf<Category, TextView>()
    private val abcButton: TextView
    private val backspaceButton: ImageButton
    private val gridAdapter = EmojiAdapter()
    private val gridView: GridView
    private val repeatHandler = Handler(Looper.getMainLooper())
    private val repeatBackspace = object : Runnable {
        override fun run() {
            if (onBackspace()) {
                repeatHandler.postDelayed(this, 65L)
            }
        }
    }

    init {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.TRANSPARENT)

        val categoryBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
        }

        abcButton = TextView(context).apply {
            text = "ABC"
            gravity = Gravity.CENTER
            setTextColor(palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LayoutParams((52 * density).toInt(), (34 * density).toInt()).apply {
                marginEnd = (6 * density).toInt()
            }
            setOnClickListener { onBackToKeyboard() }
        }
        categoryBar.addView(abcButton)

        Category.entries.forEach { cat ->
            val tab = TextView(context).apply {
                text = cat.icon
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                layoutParams = LayoutParams(0, (34 * density).toInt(), 1f).apply {
                    marginEnd = (2 * density).toInt()
                }
                setOnClickListener {
                    selectedCategory = cat
                    refreshTabsAndGrid()
                }
            }
            categoryButtons[cat] = tab
            categoryBar.addView(tab)
        }

        backspaceButton = createBackspaceButton()
        categoryBar.addView(backspaceButton)

        gridView = GridView(context).apply {
            numColumns = 8
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            verticalSpacing = (4 * density).toInt()
            horizontalSpacing = (2 * density).toInt()
            setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (6 * density).toInt())
            adapter = gridAdapter
            setOnItemClickListener { _, _, position, _ ->
                val emoji = gridAdapter.items.getOrNull(position) ?: return@setOnItemClickListener
                onEmojiSelected(emoji)
            }
        }

        addView(categoryBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(gridView, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        refreshTabsAndGrid()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBackspaceButton(): ImageButton {
        return ImageButton(context).apply {
            setImageResource(R.drawable.ic_backspace)
            layoutParams = LayoutParams((46 * density).toInt(), (34 * density).toInt()).apply {
                marginStart = (6 * density).toInt()
            }
            setOnClickListener { onBackspace() }
            setOnLongClickListener {
                repeatHandler.post(repeatBackspace)
                true
            }
            @Suppress("ClickableViewAccessibility")
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_UP ||
                    event.actionMasked == MotionEvent.ACTION_CANCEL
                ) {
                    repeatHandler.removeCallbacks(repeatBackspace)
                }
                false
            }
        }
    }

    fun updateState(recent: List<String>, palette: ImePalette, targetHeightPx: Int) {
        this.recentEmojis = recent
        this.palette = palette
        setBackgroundColor(Color.TRANSPARENT)

        abcButton.setTextColor(palette.onSurface)
        abcButton.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f * density
            setColor(palette.keyFuncFill)
            setStroke((1 * density).toInt(), palette.keyBorder)
        }

        backspaceButton.setColorFilter(palette.onSurfaceVariant)
        backspaceButton.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f * density
            setColor(palette.keyFuncFill)
            setStroke((1 * density).toInt(), palette.keyBorder)
        }

        val lp = layoutParams
        if (lp != null && lp.height != targetHeightPx) {
            lp.height = targetHeightPx
            layoutParams = lp
        }
        refreshTabsAndGrid()
    }

    private fun refreshTabsAndGrid() {
        categoryButtons.forEach { (cat, view) ->
            val selected = cat == selectedCategory
            view.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8f * density
                setColor(if (selected) palette.surfaceHigh else Color.TRANSPARENT)
                if (selected) {
                    setStroke((1 * density).toInt(), palette.primary)
                }
            }
        }
        val items = if (selectedCategory == Category.RECENT) {
            recentEmojis.ifEmpty { Category.SMILEYS.emojis.take(16) }
        } else {
            selectedCategory.emojis
        }
        gridAdapter.submit(items)
    }

    fun cancelInteractions() {
        repeatHandler.removeCallbacks(repeatBackspace)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE) {
            cancelInteractions()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cancelInteractions()
    }

    private inner class EmojiAdapter : BaseAdapter() {
        var items: List<String> = emptyList()
            private set

        fun submit(newItems: List<String>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getCount(): Int = items.size
        override fun getItem(position: Int): String = items[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val tv = (convertView as? TextView) ?: TextView(context).apply {
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (40 * density).toInt()
                )
            }
            tv.text = items[position]
            return tv
        }
    }
}
