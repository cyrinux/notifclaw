package dev.cyrinux.notifclaw

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var access: TextView
    private lateinit var status: TextView
    private lateinit var enabled: Switch
    private lateinit var url: EditText
    private lateinit var token: EditText
    private lateinit var agent: EditText
    private lateinit var prefix: EditText
    private lateinit var optIn: RadioButton
    private lateinit var appsBox: LinearLayout
    private var rows: List<Pair<AppEntry, View>> = emptyList()

    private val fg = Color.parseColor("#E8EAED")
    private val muted = Color.parseColor("#8A93A3")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        setContentView(buildUi())
        fill(store.config())
        loadApps()
        Watchdog.schedule(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        // A fresh process may get bound a moment after launch; if not, ask and look again.
        if (Watchdog.health(this).needsRebind) {
            Watchdog.requestRebind(this)
            access.postDelayed({ refreshStatus() }, RECHECK_MS)
        }
    }

    override fun onPause() {
        super.onPause()
        store.save(formConfig())
    }

    private fun buildUi(): View {
        val root = column().apply { setPadding(dp(16), dp(24), dp(16), dp(24)) }
        root.addView(text("NotifClaw", 24f, fg))
        root.addView(text("Forwards chosen notifications to ZeroClaw /webhook.", 13f, muted))
        access = text("", 14f, fg).also(root::addView)
        root.addView(button("Notification access…") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        root.addView(button("Autostart…") { openAutostart() })
        enabled = Switch(this).apply { text = "Forward notifications"; setTextColor(fg) }.also(root::addView)
        url = field("ZeroClaw URL (https://zeroclaw.example)", InputType.TYPE_TEXT_VARIATION_URI).also(root::addView)
        token = field("Bearer token", InputType.TYPE_TEXT_VARIATION_PASSWORD).also(root::addView)
        agent = field("Agent (default)", InputType.TYPE_CLASS_TEXT).also(root::addView)
        prefix = field("Instruction sent before each notification", InputType.TYPE_TEXT_FLAG_MULTI_LINE)
            .apply { minLines = 2 }.also(root::addView)
        root.addView(row(button("Save") { save() }, button("Send test") { sendTest() }))
        status = text("", 12f, muted).also(root::addView)
        root.addView(modePicker())
        root.addView(search())
        appsBox = column().also(root::addView)
        return ScrollView(this).apply { addView(root) }
    }

    private fun modePicker(): View {
        val group = RadioGroup(this)
        optIn = RadioButton(this).apply { id = View.generateViewId(); text = "Opt-in: forward only checked apps" }
        val optOut = RadioButton(this).apply { id = View.generateViewId(); text = "Opt-out: forward all except checked apps" }
        listOf(optIn, optOut).forEach { it.setTextColor(fg); group.addView(it) }
        group.setOnCheckedChangeListener { _, _ -> save() }
        return group
    }

    private fun search(): EditText = field("Search apps", InputType.TYPE_CLASS_TEXT).apply {
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable?) = filterApps(s?.toString().orEmpty())
        })
    }

    private fun fill(c: Config) {
        enabled.isChecked = c.enabled
        url.setText(c.url)
        token.setText(c.token)
        agent.setText(c.agent)
        prefix.setText(c.prefix)
        if (c.mode == Mode.OPT_IN) optIn.isChecked = true
        else (optIn.parent as RadioGroup).getChildAt(1).let { (it as RadioButton).isChecked = true }
        enabled.setOnCheckedChangeListener { _, _ -> save() }
    }

    /** Current form state; the app selection comes from the checkboxes. */
    private fun formConfig(): Config {
        val selected = rows.filter { (_, v) -> (v.tag as CheckBox).isChecked }.map { it.first.pkg }.toSet()
        val stored = store.config()
        return stored.copy(
            enabled = enabled.isChecked,
            url = url.text.toString(),
            token = token.text.toString(),
            agent = agent.text.toString(),
            prefix = prefix.text.toString(),
            mode = if (optIn.isChecked) Mode.OPT_IN else Mode.OPT_OUT,
            selected = if (rows.isEmpty()) stored.selected else selected,
        )
    }

    private fun save() {
        store.save(formConfig())
        refreshStatus()
    }

    private fun sendTest() {
        val c = formConfig()
        store.save(c)
        if (c.url.isBlank() || c.token.isBlank()) {
            status.text = "Set the URL and token first."
            return
        }
        val n = Notif(Rules.SELF, "NotifClaw", "Test", "Test notification from NotifClaw.", System.currentTimeMillis())
        Forwarder.send(store, c, Rules.sessionId(Rules.SELF), Rules.message(c, n, Forwarder.now()))
        status.text = "Test sent… (result shows here when ZeroClaw answers; reopen to refresh)"
    }

    private fun refreshStatus() {
        val (msg, ok) = when (Watchdog.health(this)) {
            Health.OK -> "✓ Listening for notifications" to true
            Health.NO_ACCESS ->
                "✗ Notification access missing. If it is greyed out: App info → ⋮ → Allow restricted settings." to false
            Health.UNBOUND ->
                "✗ Access granted but Android has not started the listener. Turn on Autostart for NotifClaw." to false
        }
        access.text = msg
        access.setTextColor(if (ok) fg else Color.parseColor("#E5533D"))
        status.text = store.lastStatus().ifBlank { "Nothing sent yet." }
    }

    private fun openAutostart() {
        val opened = Watchdog.autostartIntents(this).any { intent ->
            runCatching { startActivity(intent) }.isSuccess
        }
        if (!opened) status.text = "Could not open the Autostart settings; use App info → Autostart."
    }

    private fun loadApps() {
        Thread {
            val apps = AppList.load(this, store)
            runOnUiThread { showApps(apps) }
        }.start()
    }

    private fun showApps(apps: List<AppEntry>) {
        val selected = store.config().selected
        rows = apps.map { it to appRow(it, it.pkg in selected) }
        appsBox.removeAllViews()
        rows.forEach { (_, v) -> appsBox.addView(v) }
    }

    private fun appRow(app: AppEntry, checked: Boolean): View {
        val box = CheckBox(this).apply { isChecked = checked; setOnCheckedChangeListener { _, _ -> save() } }
        val icon = ImageView(this).apply {
            setImageDrawable(app.icon)
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(12) }
        }
        val labels = column().apply {
            addView(text(app.label, 15f, fg))
            addView(text(app.pkg, 11f, muted))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
            addView(icon); addView(labels); addView(box)
            tag = box
            setOnClickListener { box.toggle() }
        }
    }

    private fun filterApps(q: String) {
        val needle = q.trim().lowercase()
        rows.forEach { (app, v) ->
            val hit = needle.isEmpty() || needle in app.label.lowercase() || needle in app.pkg.lowercase()
            v.visibility = if (hit) View.VISIBLE else View.GONE
        }
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun row(vararg views: View) = LinearLayout(this).apply { views.forEach(::addView) }

    private fun text(s: String, size: Float, color: Int) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); setPadding(0, dp(4), 0, dp(4))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; setOnClickListener { onClick() }
    }

    private fun field(hint: String, type: Int) = EditText(this).apply {
        this.hint = hint
        setHintTextColor(muted)
        setTextColor(fg)
        inputType = if (type == InputType.TYPE_CLASS_TEXT) type else InputType.TYPE_CLASS_TEXT or type
    }

    private companion object {
        const val RECHECK_MS = 2_000L
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
