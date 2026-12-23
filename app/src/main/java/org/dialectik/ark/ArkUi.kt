package org.dialectik.ark

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.ViewCompat
import kotlin.math.roundToInt

/**
 * ARK visual system: a restrained field-desk palette with one emergency
 * colour, a clear type hierarchy and flat tactile surfaces. Colour is
 * reserved for state (emergency, ready, working, blocked); chrome stays
 * quiet so content state carries the meaning.
 */
internal class ArkUi(private val context: Context) {
 enum class TextRole { TITLE, LEAD, SECTION, BODY, MUTED, EYEBROW }

 enum class ChipKind { READY, WORKING, BLOCKED, NEUTRAL, EMERGENCY }

 val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
 val background = colour("#F3F5F1", "#0E1411")
 val surface = colour("#FFFFFF", "#18211C")
 private val text = colour("#16211C", "#EAF2EC")
 private val secondary = colour("#4A5D53", "#A9BFB2")
 private val outline = colour("#D8E0D9", "#33473C")
 private val accent = colour("#14532D", "#9BD8B4")
 private val onAccent = colour("#FFFFFF", "#0C2417")
 private val selected = colour("#E2EFE6", "#1E3A2B")
 val emergency = colour("#B42318", "#FF8A7A")
 val onEmergency = colour("#FFFFFF", "#2A0E0A")
 private val emergencyTint = colour("#FDECEA", "#3A1D18")
 private val readyFg = colour("#146B3A", "#8FE0A8")
 private val readyBg = colour("#E3F4E9", "#173325")
 private val workingFg = colour("#7A4A00", "#FFCF7A")
 private val workingBg = colour("#FBF0D9", "#3A2C10")
 private val blockedFg = colour("#9B2A20", "#FFA08F")
 private val blockedBg = colour("#FDECEA", "#3A1D18")
 private val ripple = ColorStateList.valueOf(colour("#2614532D", "#369BD8B4"))

 private fun colour(light: String, night: String) = Color.parseColor(if (dark) night else light)

 fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()

 fun label(value: String, role: TextRole = TextRole.BODY): TextView = TextView(context).apply {
  text = value
  textSize = when (role) {
   TextRole.TITLE -> 27f
   TextRole.LEAD -> 21f
   TextRole.SECTION -> 17f
   TextRole.BODY -> 16f
   TextRole.MUTED -> 14f
   TextRole.EYEBROW -> 12f
  }
  setLineSpacing(0f, if (role == TextRole.BODY || role == TextRole.LEAD) 1.18f else 1f)
  setTextColor(if (role == TextRole.MUTED || role == TextRole.EYEBROW) secondary else this@ArkUi.text)
  if (role in setOf(TextRole.TITLE, TextRole.LEAD, TextRole.SECTION)) {
   typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
  }
  if (role == TextRole.EYEBROW) {
   typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
   @Suppress("DEPRECATION") letterSpacing = 0.12f
  }
  setPadding(0, dp(3), 0, dp(7))
 }

 fun button(value: String, primary: Boolean = false, onClick: () -> Unit): Button = Button(context).apply {
  text = value
  isAllCaps = false
  textSize = 15f
  gravity = Gravity.CENTER
  minimumHeight = dp(50)
  minimumWidth = 0
  setPadding(dp(14), dp(10), dp(14), dp(10))
  setTextColor(if (primary) onAccent else accent)
  backgroundTintList = null
  background = pressedShape(if (primary) accent else surface, if (primary) null else outline)
  layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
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
  background = pressedShape(emergency, null)
  layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
  setOnClickListener { onClick() }
 }

 fun tab(value: String, onClick: () -> Unit): TextView = Button(context).apply {
  text = value
  isAllCaps = false
  textSize = 13f
  gravity = Gravity.CENTER
  minimumHeight = dp(56)
  minimumWidth = 0
  minWidth = 0
  setPadding(dp(2), dp(8), dp(2), dp(8))
  backgroundTintList = null
  setOnClickListener { onClick() }
 }

 fun selectTab(view: TextView, active: Boolean) {
  view.isSelected = active
  view.typeface = Typeface.create(if (active) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
  view.setTextColor(if (active) accent else secondary)
  view.background = if (active) pressedShape(selected) else shape(Color.TRANSPARENT)
 }

 fun field(placeholder: String, value: String = ""): EditText = EditText(context).apply {
  hint = placeholder
  setText(value)
  setSingleLine(true)
  textSize = 16f
  minimumHeight = dp(54)
  setTextColor(this@ArkUi.text)
  setHintTextColor(secondary)
  setPadding(dp(14), dp(10), dp(14), dp(10))
  backgroundTintList = null
  background = shape(surface, outline)
 }

 fun card(parent: LinearLayout, title: String, description: String? = null): LinearLayout {
  val card = LinearLayout(context).apply {
   orientation = LinearLayout.VERTICAL
   setPadding(dp(16), dp(14), dp(16), dp(16))
   background = shape(surface, outline)
  }
  card.addView(label(title, TextRole.SECTION).also { ViewCompat.setAccessibilityHeading(it, true) })
  description?.let { card.addView(label(it)) }
  parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
  return card
 }

 fun answerBlock(parent: LinearLayout, value: String): LinearLayout {
  val block = LinearLayout(context).apply {
   orientation = LinearLayout.VERTICAL
   background = shape(this@ArkUi.background)
   setPadding(dp(12), dp(8), dp(12), dp(12))
   addView(label(value).apply { setTextIsSelectable(true) })
  }
  parent.addView(block, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
  return block
 }

 /** Small state pill. Colour encodes state only; the text always says it in words. */
 fun chip(value: String, kind: ChipKind): TextView = TextView(context).apply {
  text = value
  textSize = 12.5f
  typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
  setPadding(dp(10), dp(4), dp(10), dp(5))
  val (fg, bg) = when (kind) {
   ChipKind.READY -> readyFg to readyBg
   ChipKind.WORKING -> workingFg to workingBg
   ChipKind.BLOCKED -> blockedFg to blockedBg
   ChipKind.NEUTRAL -> secondary to selected
   ChipKind.EMERGENCY -> emergency to emergencyTint
  }
  setTextColor(fg)
  background = shape(bg).apply { cornerRadius = dp(999).toFloat() }
  layoutParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4) }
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
   minimumHeight = dp(56)
   setPadding(dp(4), dp(10), dp(4), dp(10))
   background = pressedShape(Color.TRANSPARENT)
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
  parent.addView(rule, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(10); bottomMargin = dp(6) })
 }

 fun progressBar(parent: LinearLayout): ProgressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
  isIndeterminate = true
  layoutParams = LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(8); bottomMargin = dp(4) }
  parent.addView(this)
 }

 /** Left-accented treatment for the emergency card: emergency colour bar, quiet surface. */
 fun emergencyCard(parent: LinearLayout, title: String, description: String? = null): LinearLayout {
  val card = LinearLayout(context).apply {
   orientation = LinearLayout.HORIZONTAL
   background = shape(surface, outline)
   parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
  }
  val bar = View(context).apply { setBackgroundColor(emergency) }
  card.addView(bar, LinearLayout.LayoutParams(dp(5), -1))
  val inner = LinearLayout(context).apply {
   orientation = LinearLayout.VERTICAL
   setPadding(dp(16), dp(14), dp(16), dp(16))
  }
  inner.addView(label(title, TextRole.SECTION).also { ViewCompat.setAccessibilityHeading(it, true) })
  description?.let { inner.addView(label(it)) }
  card.addView(inner, LinearLayout.LayoutParams(0, -2, 1f))
  return inner
 }

 /** Always-available emergency strip background: tinted fill, emergency outline. */
 fun shapeForStrip() = shape(emergencyTint, emergency)

 private fun shape(fill: Int, border: Int? = null) = GradientDrawable().apply {
  cornerRadius = dp(12).toFloat()
  setColor(fill)
  border?.let { setStroke(dp(1), it) }
 }

 private fun pressedShape(fill: Int, border: Int? = null) =
  RippleDrawable(ripple, shape(fill, border), shape(Color.WHITE))
}
