package org.dialectik.ark

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import kotlin.math.roundToInt

internal class ArkUi(private val context: Context) {
 enum class TextRole { TITLE, LEAD, SECTION, BODY, MUTED }

 val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
 val background = colour("#F7F9F8", "#0D1512")
 val surface = colour("#FFFFFF", "#17211D")
 private val text = colour("#172721", "#E9F2ED")
 private val secondary = colour("#465D54", "#B0C5BB")
 private val outline = colour("#DCE5E1", "#344A41")
 private val accent = colour("#146049", "#ADDDC7")
 private val onAccent = colour("#FFFFFF", "#132B22")
 private val selected = colour("#E1F3EB", "#203D32")
 private val ripple = ColorStateList.valueOf(colour("#25146049", "#36ADDDC7"))

 private fun colour(light: String, night: String) = Color.parseColor(if (dark) night else light)

 fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()

 fun label(value: String, role: TextRole = TextRole.BODY): TextView = TextView(context).apply {
  text = value
  textSize = when (role) {
   TextRole.TITLE -> 30f
   TextRole.LEAD -> 24f
   TextRole.SECTION -> 18f
   TextRole.BODY -> 16f
   TextRole.MUTED -> 14f
  }
  setTextColor(if (role == TextRole.MUTED) secondary else this@ArkUi.text)
  if (role in setOf(TextRole.TITLE, TextRole.LEAD, TextRole.SECTION)) {
   typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
  }
  setPadding(0, dp(4), 0, dp(8))
 }

 fun button(value: String, primary: Boolean = false, onClick: () -> Unit): Button = Button(context).apply {
  text = value
  isAllCaps = false
  textSize = 15f
  gravity = Gravity.CENTER
  minimumHeight = dp(48)
  minimumWidth = 0
  setPadding(dp(12), dp(8), dp(12), dp(8))
  setTextColor(if (primary) onAccent else accent)
  backgroundTintList = null
  background = pressedShape(if (primary) accent else surface, if (primary) null else outline)
  layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
  setOnClickListener { onClick() }
 }

 fun tab(value: String, onClick: () -> Unit): TextView = Button(context).apply {
  text = value
  isAllCaps = false
  textSize = 12f
  gravity = Gravity.CENTER
  minimumHeight = dp(52)
  minimumWidth = 0
  minWidth = 0
  setPadding(dp(2), dp(6), dp(2), dp(6))
  backgroundTintList = null
  setOnClickListener { onClick() }
 }

 fun selectTab(view: TextView, active: Boolean) {
  view.isSelected = active
  view.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
  view.setTextColor(if (active) text else secondary)
  view.background = pressedShape(if (active) selected else surface)
 }

 fun field(placeholder: String, value: String = ""): EditText = EditText(context).apply {
  hint = placeholder
  setText(value)
  setSingleLine(true)
  minimumHeight = dp(52)
  setTextColor(this@ArkUi.text)
  setHintTextColor(secondary)
  setPadding(dp(14), dp(8), dp(14), dp(8))
  backgroundTintList = null
  background = shape(surface, outline)
 }

 fun card(parent: LinearLayout, title: String, description: String? = null): LinearLayout {
  val card = LinearLayout(context).apply {
   orientation = LinearLayout.VERTICAL
   setPadding(dp(18), dp(16), dp(18), dp(18))
   background = shape(surface, outline)
  }
  card.addView(label(title, TextRole.SECTION).also { ViewCompat.setAccessibilityHeading(it, true) })
  description?.let { card.addView(label(it)) }
  parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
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

 private fun shape(fill: Int, border: Int? = null) = GradientDrawable().apply {
  cornerRadius = dp(20).toFloat()
  setColor(fill)
  border?.let { setStroke(dp(1), it) }
 }

 private fun pressedShape(fill: Int, border: Int? = null) =
  RippleDrawable(ripple, shape(fill, border), shape(Color.WHITE))
}
