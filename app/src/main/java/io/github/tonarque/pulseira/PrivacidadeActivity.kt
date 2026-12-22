package io.github.tonarque.pulseira

import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity

class PrivacidadeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val margem = (16 * resources.displayMetrics.density).toInt()
        val texto = TextView(this).apply {
            setText(R.string.privacidade)
            textSize = 18f
            setPadding(margem, margem, margem, margem)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(texto)
        })
    }
}
