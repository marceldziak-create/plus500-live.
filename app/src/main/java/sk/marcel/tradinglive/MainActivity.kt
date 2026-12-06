package sk.marcel.tradinglive

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var password: EditText
    private lateinit var status: TextView
    private lateinit var viewers: TextView
    private lateinit var start: Button
    private lateinit var stop: Button
    private var preparing = false
    private var pendingSession: Session? = null

    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val session = pendingSession
        pendingSession = null
        preparing = false
        if (result.resultCode == Activity.RESULT_OK && result.data != null && session != null) {
            BroadcastController.start(applicationContext, session, result.data!!)
        } else { status.setText(R.string.permission_cancelled); renderButtons() }
    }
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { prepareCapture() }

    override fun attachBaseContext(newBase: Context) {
        val code = newBase.getSharedPreferences("settings", MODE_PRIVATE).getString("language", "sk") ?: "sk"
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(Locale.forLanguageTag(code))
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(28), dp(22), dp(28)); setBackgroundColor(Color.rgb(11, 15, 22)) }
        layout.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(dp(22), dp(20) + insets.systemWindowInsetTop, dp(22), dp(20) + insets.systemWindowInsetBottom)
            insets
        }
        val scroll = ScrollView(this).apply { addView(layout) };setContentView(scroll)
        fun text(value: String, size: Float = 16f): TextView = TextView(this).apply { text = value; textSize = size; setTextColor(Color.rgb(220, 232, 247)); setPadding(0, dp(8), 0, dp(8)); layout.addView(this) }
        text("MARCEL TRADING LIVE", 27f).setTextColor(Color.rgb(119, 183, 255))
        val languages = listOf("sk", "de", "es", "en")
        val picker = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("🇸🇰 Slovenčina", "🇩🇪 Deutsch", "🇪🇸 Español", "🇬🇧 English")) }
        layout.addView(picker)
        val selected = getSharedPreferences("settings", MODE_PRIVATE).getString("language", "sk") ?: "sk"
        picker.setSelection(languages.indexOf(selected).coerceAtLeast(0))
        picker.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (languages[position] != selected) { getSharedPreferences("settings", MODE_PRIVATE).edit().putString("language", languages[position]).apply();recreate() }
            }
        }
        text(getString(R.string.intro))
        text(getString(R.string.password_label))
        password = EditText(this).apply {
            hint = getString(R.string.password_hint);setTextColor(Color.WHITE);setHintTextColor(Color.LTGRAY)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true;isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            layout.addView(this)
        }
        status = text(getString(R.string.ready), 18f)
        viewers = text(getString(R.string.viewers, 0), 15f)
        fun button(label: Int, action: () -> Unit): Button = Button(this).apply {
            setText(label);textSize = 16f;minHeight = dp(54);setTextColor(Color.rgb(10, 25, 43));setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(119, 183, 255)))
            layout.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) });setOnClickListener { action() }
        }
        start = button(R.string.start) {
            if (password.text.isNullOrBlank()) { password.error = getString(R.string.password_required);return@button }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            else prepareCapture()
        }
        stop = button(R.string.stop) { pendingSession = null;preparing = false;BroadcastController.stop() }
        button(R.string.open_plus500) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://app.plus500.com/"))) }
        button(R.string.open_web) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.SITE_URL))) }
        button(R.string.share_link) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain";putExtra(Intent.EXTRA_TEXT, BuildConfig.SITE_URL) }, getString(R.string.share_link)))
        }
        text(getString(R.string.instructions))
        text(getString(R.string.privacy), 14f)
        text(getString(R.string.no_audio), 14f)
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) {
            BroadcastController.state.collect { state ->
                if (!preparing) status.setText(state.text)
                viewers.text = getString(R.string.viewers, state.viewers)
                password.visibility = if (state.live) View.GONE else View.VISIBLE
                renderButtons()
            }
        } }
    }

    private fun renderButtons() {
        val state = BroadcastController.state.value
        start.isEnabled = !preparing && !state.busy && !state.live
        stop.isEnabled = preparing || state.busy || state.live
    }

    private fun prepareCapture() {
        if (preparing || BroadcastController.state.value.busy || BroadcastController.state.value.live) return
        val key = password.text.toString()
        if (key.isBlank()) return
        preparing = true;status.setText(R.string.authenticating);renderButtons()
        lifecycleScope.launch {
            try {
                val session = withContext(Dispatchers.IO) { TokenApi.request(key) }
                if (!preparing) return@launch
                password.text.clear();pendingSession = session;status.setText(R.string.select_screen)
                val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                capture.launch(manager.createScreenCaptureIntent())
            } catch (_: HostAuthenticationException) {
                preparing = false;status.setText(R.string.wrong_password);renderButtons()
            } catch (_: Exception) {
                preparing = false;status.setText(R.string.connection_failed);renderButtons()
            }
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
