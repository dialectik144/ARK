package org.dialectik.ark
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat

class MainActivity : AppCompatActivity() {
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  WindowCompat.setDecorFitsSystemWindows(window, false)
  setContentView(R.layout.activity_main)
  val root = findViewById<android.view.View>(R.id.root)
  ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
   val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
   view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
   insets
  }
  ViewCompat.requestApplyInsets(root)
  findViewById<TextView>(R.id.build_info).text = getString(R.string.phase1a_status, BuildConfig.VERSION_NAME)
 }
}
