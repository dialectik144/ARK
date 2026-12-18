package org.dialectik.ark
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat

class MainActivity : AppCompatActivity() {
 private val picker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
  if (uri != null) {
   val status = findViewById<TextView>(R.id.archive_status)
   status.text = "Checking archive header…"
   Thread {
    val result = try {
     contentResolver.openInputStream(uri)?.use { input ->
      val header = ByteArray(80)
      var offset = 0
      while (offset < header.size) {
       val count = input.read(header, offset, header.size - offset)
       if (count <= 0) break
       offset += count
      }
      if (offset != 80) "Archive header is incomplete."
      else {
       val b = java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN)
       if (b.getInt(0) != 0x044d495a) "Not a recognised ZIM header."
       else "ZIM header detected. Format: ${b.getShort(4).toInt() and 65535}.${b.getShort(6).toInt() and 65535}. Entries: ${b.getInt(24).toLong() and 0xffffffffL}. Full integrity and article reading not yet supported."
      }
     } ?: "Unable to open archive."
    } catch (e: Exception) { "Unable to read archive header." }
    runOnUiThread { if (!isDestroyed) status.text = result }
   }.start()
  }
 }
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
  findViewById<TextView>(R.id.build_info).text = BuildConfig.VERSION_NAME
  findViewById<android.widget.Button>(R.id.open_archive).setOnClickListener { picker.launch(arrayOf("*/*")) }
 }
}
