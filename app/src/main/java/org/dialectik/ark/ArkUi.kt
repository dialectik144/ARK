package org.dialectik.ark

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import kotlin.math.roundToInt

/**
 * ARK visual system: a calm field-desk palette with one emergency colour,
 * a clear type hierarchy, tactile cards and state chips. Colour is reserved
 * for state (emergency, ready, working, blocked); chrome stays quiet so
 * content state carries the meaning.
 */
internal class ArkUi(private val context: Context) {
 enum class TextRole { TITLE, LEAD, SECTION, BODY, SUPPORTING, MUTED, EYEBROW }

 enum class ChipKind { READY, WORKING, BLOCKED, NEUTRAL, EMERGENCY }

 data class QuickAction(
  val iconRes: Int,
  val title: String,
  val subtitle: String,
  val onClick: () -> Unit
 )

 val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
 val background = colour("#F3F5F1", "#0E1411")
 val surface = colour("#FFFFFF", "#18211C")
 val surfaceVariant = colour("#EAF0EB", "#1E2C24")
 val onSurface = colour("#16211C", "#EAF2EC")
 private val text = onSurface
 private val secondary = colour("#4A5D53", "#A9BFB2")
 private val outline = colour("#D8E0D9", "#33473C")
 private val accent = colour("#14532D", "#9BD8B4")
 private val onAccent = colour("#FFFFFF", "#0C2417")
 private val accentSoft = colour("#DDEDE2", "#1C3829")
 private val selected = colour("#E2EFE6", "#1E3A2B")
 val emergency = colour("#B42318", "#FF8A7A")
 val onEmergency = colour("#FFFFFF", "#2A0E0A")
 private val emergencyTint = colour("#FDECEA", "#3A1D18")
 private val emergencyStroke = colour("#E7B7B1", "#6B3A33")
 private val readyFg = colour("#146B3A", "#8FE0A8")
 private val readyBg = colour("#E3F4E9", "#173325")
 private val workingFg = colour("#7A4A00", "#FFCF7A")
 private val workingBg = colour("#FBF0D9", "#3A2C10")
 private val blockedFg = colour("#9B2A20", "#FFA08F")
 private val blockedBg = colour("#FDECEA", "#3A1D18")
 private val ripple = ColorStateList.valueOf(colour("#2614532D", "#369BD8B4"))

 private fun colour(light: String, night: String) = Color.parseColor(if (dark) night else light)

 fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()

 fun tintedIcon(res: Int, color: Int = accent, sizeDp: Int = 22): ImageView = ImageView(context).apply {
  setImageResource(res)
  setColorFilter(color)
  layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
 }

 private fun tintedDrawable(res: Int, color: Int, sizeDp: Int = 23): Drawable? =
  ContextCompat.getDrawable(context, res)?.mutate()?.apply {
   setTint(color)
   setBounds(0, 0, dp(sizeDp), dp(sizeDp))
  }

 fun label(value: String, role: TextRole = TextRole.BODY): TextView = TextView(context).apply {
  text = value
  textSize = when (role) {
   TextRole.TITLE -> 28f
   TextRole.LEAD -> 21f
   TextRole.SECTION -> 17f
   TextRole.BODY -> 15.5f
   TextRole.SUPPORTING -> 14f
   TextRole.MUTED -> 13.5f
   TextRole.EYEBROW -> 11.5f
  }
  setLineSpacing(0f, when (role) {
   TextRole.BODY, TextRole.LEAD, TextRole.SUPPORTING -> 1.22f
   else -> 1.08f
  })
  setTextColor(if (role in setOf(TextRole.SUPPORTING, TextRole.MUTED, TextRole.EYEBROW)) secondary else this@ArkUi.text)
  if (role in setOf(TextRole.TITLE, TextRole.LEAD, TextRole.SECTION)) {
   typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
  }
  if (role == TextRole.EYEBROW) {
   typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
   @Suppress("DEPRECATION")
   letterSpacing = 0.12f
  }
  setPadding(0, dp(3), 0, dp(6))
 }

 fun button(value: String, primary: Boolean = false, onClick: () -> Unit): Button = Button(context).apply {
  text = value
  isAllCaps = false
  textSize = 15f
  typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
  gravity = Gravity.CENTER
  minimumHeight = dp(50)
  minimumWidth = 0
  minHeight = dp(50)
  setPadding(dp(14), dp(10), dp(14), dp(10))
  setTextColor(if (primary) onAccent else accent)
  backgroundTintList = null
  background = pressedShape(if (primary) accent else surface, if (primary) null else outline, 14)
  layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
  setOnClickListener { onClick() }
 }

 /** The single emergency treatment in the app: filled emergency colour. */
 fun dangerButton(value: String, onClick: () -> Unit): Button = Button(context).apply {
  text = value
  isAllCaps = false
  textSize = 16f
  typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
  gravity = Gravity.CENTER
  minimumHeight = dp(56)
  minimumWidth = 0
  setPadding(dp(14), dp(12), dp(14), dp(12))
  setTextColor(onEmergency)
  backgroundTintList = null
  background = pressedShape(emergency, null, 14)
  layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
  setOnClickListener { onClick() }
 }

 /** Compact tactile control for toolbars (Reader, dialogs). */
 fun toolbarButton(value: String, description: String? = null, onClick: () -> Unit): Button = Button(context).apply {
  text = value
  isAllCaps = false
  textSize = 14f
  typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
  gravity = Gravity.CENTER
  minimumWidth = 0
  minWidth = 0
  minimumHeight = dp(46)
  setPadding(dp(10), dp(8), dp(10), dp(8))
  setTextColor(accent)
  backgroundTintList = null
  background = pressedShape(surfaceVariant, null, 12)
  contentDescription = description ?: value
  setOnClickListener { onClick() }
 }

 fun tab(value: String, iconRes: Int? = null, onClick: () -> Unit): TextView = TextView(context).apply {
  text = value
  textSize = 11.5f
  gravity = Gravity.CENTER
  maxLines = 1
  ellipsize = TextUtils.TruncateAt.END
  includeFontPadding = false
  minimumHeight = dp(60)
  minimumWidth = 0
  minWidth = 0
  setPadding(dp(2), dp(6), dp(2), dp(6))
  setCompoundDrawablePadding(dp(3))
  iconRes?.let { res -> setCompoundDrawables(null, tintedDrawable(res, secondary), null, null) }
  backgroundTintList = null
  setOnClickListener { onClick() }
 }

 fun selectTab(view: TextView, active: Boolean) {
  view.isSelected = active
  val tint = if (active) accent else secondary
  view.typeface = Typeface.create(if (active) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
  view.setTextColor(tint)
  view.compoundDrawables.getOrNull(1)?.setTint(tint)
  view.background = if (active) pressedShape(selected, null, 16) else pressedShape(Color.TRANSPARENT, null, 16)
 }

 fun field(placeholder: String, value: String = ""): EditText = EditText(context).apply {
  hint = placeholder
  contentDescription = placeholder
  setText(value)
  setSingleLine(true)
  textSize = 15.5f
  minimumHeight = dp(54)
  setTextColor(this@ArkUi.text)
  setHintTextColor(secondary)
  setPadding(dp(14), dp(10), dp(14), dp(10))
  backgroundTintList = null
  background = shape(surface, outline, 14)
 }

 fun multilineField(placeholder: String, value: String = "", minLines: Int = 3): EditText = EditText(context).apply {
  hint = placeholder
  contentDescription = placeholder
  setText(value)
  setSingleLine(false)
  minLines.let { this.minLines = it }
  gravity = Gravity.TOP or Gravity.START
  inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
   android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
  textSize = 15.5f
  setTextColor(this@ArkUi.text)
  setHintTextColor(secondary)
  setPadding(dp(14), dp(12), dp(14), dp(12))
  backgroundTintList = null
  background = shape(surface, outline, 14)
 }

 fun card(parent: LinearLayout, title: String, description: String? = null): LinearLayout {
  val card = LinearLayout(context).apply {
   orientation = LinearLayout.VERTICAL
   setPadding(dp(16), dp(14), dp(16), dp(16))
   background = shape(surface, outline, 18)
   elevation = dp(1).toFloat()
  }
  card.addView(label(title, TextRole.SECTION).also {
   ViewCompat.setAccessibilityHeading(it, true)
   it.setPadding(0, 0, 0, if (description == null) dp(2) else dp(4))
  })
  description?.let { card.addView(label(it, TextRole.SUPPORTING).apply { setPadding(0, 0, 0, dp(4)) }) }
  parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
  return card
 }

 /** Tinted lead surface for the primary state of a screen (Home desk, Emergency). */
 fun heroCard(parent: LinearLayout, eyebrow: String, title: String, description: String? = null): LinearLayout {
  val card = LinearLayout(context).apply {
   orientation = LinearLayout.VERTICAL
   setPadding(dp(18), dp(16), dp(18), dp(18))
   background = gradientShape(accentSoft, surface, outline, 20)
   elevation = dp(2).toFloat()
  }
  card.addView(label(eyebrow, TextRole.EYEBROW).apply {
   setTextColor(accent)
   setPadding(0, 0, 0, dp(4))
   ViewCompat.setAccessibilityHeading(this, true)
  })
  card.addView(label(title, TextRole.LEAD).apply { setPadding(0, 0, 0, dp(4)) })
  description?.let { card.addView(label(it, TextRole.SUPPORTING)) }
  parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
  return card
 }

 fun sectionHeader(parent: LinearLayout, title: String, detail: String? = null) {
  parent.addView(label(title, TextRole.SECTION).apply {
   setPadding(0, dp(16), 0, dp(2))
   ViewCompat.setAccessibilityHeading(this, true)
  })
  detail?.let { parent.addView(label(it, TextRole.MUTED).apply { setPadding(0, 0, 0, dp(4)) }) }
 }

 /** A two-column grid of tappable action tiles for the Home desk. */
 fun quickGrid(parent: LinearLayout, actions: List<QuickAction>) {
  actions.chunked(2).forEach { rowActions ->
   val row = LinearLayout(context).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.TOP
   }
   rowActions.forEachIndexed { index, action ->
    val tile = quickTile(row, action)
    (tile.layoutParams as LinearLayout.LayoutParams).apply {
     if (index == 0) rightMargin = dp(5) else leftMargin = dp(5)
    }
   }
   if (rowActions.size == 1) {
    row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f).apply { leftMargin = dp(5) })
   }
   parent.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
  }
 }

 private fun quickTile(parent: LinearLayout, action: QuickAction): LinearLayout {
  val tile = LinearLayout(context).apply {
   orientation = LinearLayout.VERTICAL
   setPadding(dp(14), dp(13), dp(14), dp(14))
   minimumHeight = dp(108)
   background = pressedShape(surface, outline, 16)
   elevation = dp(1).toFloat()
   isFocusable = true
   contentDescription = action.title + ". " + action.subtitle
   setOnClickListener { action.onClick() }
  }
  val badge = LinearLayout(context).apply {
   orientation = LinearLayout.HORIZONTAL
   gravity = Gravity.CENTER
   background = shape(accentSoft, null, 12)
   addView(tintedIcon(action.iconRes, accent, 22))
  }
  tile.addView(badge, LinearLayout.LayoutParams(dp(40), dp(40)))
  tile.addView(label(action.title, TextRole.BODY).apply {
   typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
   setPadding(0, dp(9), 0, 0)
   maxLines = 1
   ellipsize = TextUtils.TruncateAt.END
  })
  tile.addView(label(action.subtitle, TextRole.MUTED).apply {
   textSize = 12.5f
   setPadding(0, dp(1), 0, 0)
   maxLines = 2
   ellipsize = TextUtils.TruncateAt.END
  })
  parent.addView(tile, LinearLayout.LayoutParams(0, -2, 1f))
  return tile
 }

 fun answerBlock(parent: LinearLayout, value: String): LinearLayout {
  val block = LinearLayout(context).apply {
   orientation = LinearLayout.VERTICAL
   background = shape(surfaceVariant, outline, 14)
   setPadding(dp(14), dp(10), dp(14), dp(12))
   addView(label(value).apply { setTextIsSelectable(true) })
  }
  parent.addView(block, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
  return block
 }

 /** Small state pill. Colour encodes state only; the text always says it in words. */
 fun chip(value: String, kind: ChipKind): TextView = TextView(context).apply {
  text = value
  textSize = 12f
  typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
  setPadding(dp(10), dp(5), dp(10), dp(6))
  val (fg, bg) = when (kind) {
   ChipKind.READY -> readyFg to readyBg
   ChipKind.WORKING -> workingFg to workingBg
   ChipKind.BLOCKED -> blockedFg to blockedBg
   ChipKind.NEUTRAL -> secondary to selected
   ChipKind.EMERGENCY -> emergency to emergencyTint
  }
  setTextColor(fg)
  background = shape(bg, null, 999)
  layoutParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4) }
 }

 /** Tappable filter pill used for library domain filtering. */
 fun filterChip(value: String, active: Boolean, onClick: () -> Unit): TextView = chip(value, if (active) ChipKind.READY else ChipKind.NEUTRAL).apply {
  textSize = 13f
  gravity = Gravity.CENTER
  minimumHeight = dp(42)
  setPadding(dp(14), dp(8), dp(14), dp(9))
  isClickable = true
  isFocusable = true
  isSelected = active
  layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
   topMargin = dp(4)
   bottomMargin = dp(4)
   rightMargin = dp(8)
  }
  setOnClickListener { onClick() }
 }

 fun chipKindFor(state: SourceStateKind): ChipKind = when (state) {
  SourceStateKind.VERIFIED_READY, SourceStateKind.READY -> ChipKind.READY
  SourceStateKind.DOWNLOADING, SourceStateKind.READY_TO_VERIFY -> ChipKind.WORKING
  SourceStateKind.BLOCKED, SourceStateKind.NEEDS_RECONNECT, SourceStateKind.NEEDS_REBIND -> ChipKind.BLOCKED
  SourceStateKind.AVAILABLE_ONLINE -> ChipKind.NEUTRAL
  SourceStateKind.UNAVAILABLE -> ChipKind.NEUTRAL
 }

 /** Full-width tappable list row: title, optional subtitle and a chevron affordance. */
 fun row(parent: LinearLayout, title: String, subtitle: String? = null, onClick: () -> Unit): LinearLayout {
  val row = LinearLayout(context).apply {
   orientation = LinearLayout.HORIZONTAL
   gravity = Gravity.CENTER_VERTICAL
   minimumHeight = dp(58)
   setPadding(dp(4), dp(11), dp(4), dp(11))
   background = pressedShape(Color.TRANSPARENT, null, 12)
   isFocusable = true
   setOnClickListener { onClick() }
  }
  val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
  texts.addView(label(title, TextRole.BODY).apply { setPadding(0, 0, 0, 0) })
  subtitle?.let { texts.addView(label(it, TextRole.MUTED).apply { setPadding(0, dp(2), 0, 0) }) }
  row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
  row.addView(label("›", TextRole.SECTION).apply {
   setPadding(dp(8), 0, 0, 0)
   setTextColor(secondary)
   contentDescription = null
  })
  parent.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
  val rule = View(context).apply { setBackgroundColor(outline) }
  parent.addView(rule, LinearLayout.LayoutParams(-1, dp(1)))
  return row
 }

 fun divider(parent: LinearLayout) {
  val rule = View(context).apply { setBackgroundColor(outline) }
  parent.addView(rule, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(12); bottomMargin = dp(8) })
 }

 fun progressBar(parent: LinearLayout, percent: Int? = null): ProgressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
  if (percent != null) {
   isIndeterminate = false
   max = 100
   progress = percent.coerceIn(0, 100)
  } else isIndeterminate = true
  progressTintList = ColorStateList.valueOf(accent)
  progressBackgroundTintList = ColorStateList.valueOf(outline)
  layoutParams = LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(10); bottomMargin = dp(4) }
  parent.addView(this)
 }

 /** Left-accented treatment for the emergency card: emergency colour bar, quiet surface. */
 fun emergencyCard(parent: LinearLayout, title: String, description: String? = null): LinearLayout {
  val card = LinearLayout(context).apply {
   orientation = LinearLayout.HORIZONTAL
   background = shape(surface, emergencyStroke, 18)
   elevation = dp(1).toFloat()
   parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
  }
  val bar = View(context).apply { setBackgroundColor(emergency) }
  card.addView(bar, LinearLayout.LayoutParams(dp(5), -1))
  val inner = LinearLayout(context).apply {
   orientation = LinearLayout.VERTICAL
   setPadding(dp(16), dp(14), dp(16), dp(16))
  }
  inner.addView(label(title, TextRole.SECTION).also { ViewCompat.setAccessibilityHeading(it, true) })
  description?.let { inner.addView(label(it, TextRole.SUPPORTING)) }
  card.addView(inner, LinearLayout.LayoutParams(0, -2, 1f))
  return inner
 }

 /** Always-available emergency strip background: tinted fill, emergency outline. */
 fun shapeForStrip() = shape(emergencyTint, emergency, 16)

 fun shape(fill: Int, border: Int? = null, radiusDp: Int = 16) = GradientDrawable().apply {
  cornerRadius = dp(radiusDp).toFloat()
  setColor(fill)
  border?.let { setStroke(dp(1), it) }
 }

 private fun gradientShape(start: Int, end: Int, border: Int?, radiusDp: Int) =
  GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
   cornerRadius = dp(radiusDp).toFloat()
   border?.let { setStroke(dp(1), it) }
  }

 private fun pressedShape(fill: Int, border: Int? = null, radiusDp: Int = 14) =
  RippleDrawable(ripple, shape(fill, border, radiusDp), shape(Color.WHITE, null, radiusDp))
}

