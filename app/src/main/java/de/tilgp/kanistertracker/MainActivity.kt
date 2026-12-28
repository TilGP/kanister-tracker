package de.tilgp.kanistertracker

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipDrawable
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.DynamicColors
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale
import com.google.android.material.R as M

private const val MIME = "application/vnd.de.tilgp.kanistertracker"

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}

/** A tag to be written once it is held to the phone. [id] is set when refilling: only that tag is accepted. */
private class Pending(val id: String?, val fill: Fill, val label: String)

class MainActivity : AppCompatActivity() {
    private val nfc by lazy { NfcAdapter.getDefaultAdapter(this) }
    @Volatile private var pending: Pending? = null
    private var dialog: AlertDialog? = null

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) Reminders.notifyDue(this) else toast(R.string.no_permission)
    }

    // German UI regardless of the phone language (also for the date and time pickers)
    override fun attachBaseContext(base: Context) {
        Locale.setDefault(Locale.GERMANY)
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.GERMANY) }
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setContentView(R.layout.activity_main)
        // targetSdk 35 draws edge-to-edge: pad the root by the status/nav bar (and cutout) insets
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, w ->
            val i = w.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            WindowInsetsCompat.CONSUMED
        }
        findViewById<MaterialToolbar>(R.id.toolbar).menu.add(R.string.settings).apply {
            setOnMenuItemClickListener { settings(); true }
            setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
        }
        findViewById<View>(R.id.nfcHint).setOnClickListener {
            if (nfc != null) startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
        }
        Reminders.schedule(this)
        askPermission()
        if (s == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        findViewById<TextView>(R.id.nfcHint).apply {
            isVisible = nfc?.isEnabled != true
            setText(if (nfc == null) R.string.nfc_missing else R.string.nfc_off)
        }
        nfc?.enableReaderMode(this, ::onTag, NfcAdapter.FLAG_READER_NFC_A, null)
        Reminders.notifyDue(this)
        render()
    }

    override fun onPause() {
        super.onPause()
        nfc?.disableReaderMode(this)
    }

    private fun askPermission() {
        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_LONG).show()

    private fun render() {
        val list = findViewById<LinearLayout>(R.id.list)
        list.removeAllViews()
        val all = Store.all(this)
        findViewById<View>(R.id.empty).isVisible = all.isEmpty()
        val warnDays = Store.days(this).maxOrNull() ?: 30
        all.forEach { k ->
            val due = Store.due(this, k.fill)
            val left = ChronoUnit.DAYS.between(LocalDate.now(), due)
            val row = layoutInflater.inflate(R.layout.row, list, false)
            row.findViewById<TextView>(R.id.title).text = k.label.ifEmpty { k.fill.fuel.code }
            row.findViewById<TextView>(R.id.sub).apply {
                text = getString(R.string.row, k.fill.date.de(), k.fill.fuel.code, due.de(), relative(due, true))
                setTextColor(getColor(if (left <= 0) R.color.bad else if (left <= warnDays) R.color.warn else R.color.good))
            }
            row.setOnClickListener { edit(k) }
            list.addView(row)
        }
    }

    /** Shows [d] in place of whatever dialog is open. */
    private fun show(d: MaterialAlertDialogBuilder): AlertDialog {
        dialog?.dismiss()
        return d.show().also { dialog = it }
    }

    private fun edit(k: Canister) {
        val input = TextInputEditText(this).apply { setText(k.label); maxLines = 1; isSingleLine = true }
        val box = TextInputLayout(this).apply {
            hint = getString(R.string.label)
            helperText = getString(R.string.edit_hint)
            setPadding(dp(24), dp(12), dp(24), 0)
            addView(input)
        }
        show(MaterialAlertDialogBuilder(this).setTitle(k.label.ifEmpty { k.fill.fuel.code }).setView(box)
            .setPositiveButton(R.string.save) { _, _ -> Store.save(this, k.copy(label = input.text.toString().trim())); render() }
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.delete) { _, _ -> Store.delete(this, k.id); render() })
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // --- NFC ---

    /** A tap that opened the app. */
    private fun handle(i: Intent) {
        // reopening from recents redelivers the old intent: its tag data may be outdated
        if (i.action != NfcAdapter.ACTION_NDEF_DISCOVERED || i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        @Suppress("DEPRECATION")
        val tag = i.getParcelableExtra<Tag>(NfcAdapter.EXTRA_TAG) ?: return
        @Suppress("DEPRECATION")
        val msg = i.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)?.firstOrNull() as NdefMessage?
        read(tag.hex(), msg)
    }

    /** Reader mode callback, runs on a binder thread: tag I/O here, UI on the main thread. */
    private fun onTag(tag: Tag) {
        val id = tag.hex()
        val p = pending
        if (p != null) {
            val result = if (p.id != null && p.id != id) R.string.wrong_tag else write(tag, p.fill)
            runOnUiThread {
                toast(result)
                if (result != R.string.written || pending !== p) return@runOnUiThread
                pending = null
                Store.update(this, id, p.fill, p.label)
                dialog?.dismiss()
                render()
            }
            return
        }
        val ndef = Ndef.get(tag)
        val msg = try {
            ndef?.use { it.connect(); it.ndefMessage }
        } catch (e: Exception) {
            runOnUiThread { toast(R.string.read_failed) }
            return
        }
        if (ndef == null && NdefFormatable.get(tag) == null) runOnUiThread { toast(R.string.read_only) }
        else runOnUiThread { read(id, msg) }
    }

    private fun write(tag: Tag, fill: Fill): Int {
        val msg = NdefMessage(NdefRecord.createMime(MIME, fill.encode().toByteArray()),
            NdefRecord.createApplicationRecord(packageName))
        return try {
            val ndef = Ndef.get(tag)
            if (ndef != null) ndef.use {
                it.connect()
                if (!it.isWritable) return R.string.read_only
                it.writeNdefMessage(msg)
            } else (NdefFormatable.get(tag) ?: return R.string.read_only).use { it.connect(); it.format(msg) }
            R.string.written
        } catch (e: Exception) {
            R.string.write_failed
        }
    }

    private fun Tag.hex() = id.joinToString("") { "%02x".format(it) }

    /** Shows what a tag holds, or offers to set it up. */
    private fun read(id: String, msg: NdefMessage?) {
        val records = msg?.records.orEmpty()
        val fill = records.firstOrNull { it.toMimeType() == MIME }?.let { Fill.parse(String(it.payload)) }
        when {
            fill != null -> {
                Store.update(this, id, fill)
                render()
                info(id, fill)
            }
            records.all { it.tnf == NdefRecord.TNF_EMPTY } -> fillForm(id, false)
            else -> show(MaterialAlertDialogBuilder(this).setTitle(R.string.foreign_title).setMessage(R.string.foreign_text)
                .setPositiveButton(R.string.overwrite) { _, _ -> fillForm(id, false) }
                .setNegativeButton(R.string.cancel, null))
        }
    }

    private fun info(id: String, fill: Fill) {
        val due = Store.due(this, fill)
        val label = Store.get(this, id)?.label.orEmpty()
        show(MaterialAlertDialogBuilder(this).setTitle(label.ifEmpty { fill.fuel.code })
            .setMessage(getString(R.string.info, fill.fuel.code, fill.date.de(), relative(fill.date), due.de(), relative(due, true)))
            .setPositiveButton(R.string.refill) { _, _ -> fillForm(id, true) }
            .setNegativeButton(R.string.close, null))
    }

    /** Asks for fuel, date and label, then waits for the tag. */
    private fun fillForm(id: String, refill: Boolean) {
        val old = Store.get(this, id)
        val v = layoutInflater.inflate(R.layout.dialog_fill, null)
        val fuels = v.findViewById<ChipGroup>(R.id.fuels).apply { isSingleSelection = true; isSelectionRequired = true }
        Fuel.entries.forEach { f ->
            fuels.addView(Chip(this).also {
                it.setChipDrawable(ChipDrawable.createFromAttributes(this, null, 0, M.style.Widget_Material3_Chip_Filter))
                it.id = View.generateViewId()
                it.text = f.code
                it.tag = f
                it.isCheckable = true
            })
        }
        val preset = old?.fill?.fuel ?: Fuel.SUPER
        fuels.check(fuels.children.first { it.tag == preset }.id)

        var date = LocalDate.now()
        val dateButton = v.findViewById<MaterialButton>(R.id.date)
        fun showDate() { dateButton.text = getString(R.string.filled_on, date.de()) }
        showDate()
        dateButton.setOnClickListener {
            val picker = MaterialDatePicker.Builder.datePicker()
                .setSelection(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                .setCalendarConstraints(CalendarConstraints.Builder().setValidator(DateValidatorPointBackward.now()).build())
                .build()
            picker.addOnPositiveButtonClickListener { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate(); showDate() }
            picker.show(supportFragmentManager, null)
        }
        val label = v.findViewById<EditText>(R.id.label).apply { setText(old?.label) }

        show(MaterialAlertDialogBuilder(this).setTitle(if (refill) R.string.refill else R.string.new_canister).setView(v)
            .setPositiveButton(R.string.write) { _, _ ->
                val fuel = v.findViewById<View>(fuels.checkedChipId).tag as Fuel
                waitForTag(Pending(id.takeIf { refill }, Fill(date, fuel), label.text.toString().trim()))
            }
            .setNegativeButton(R.string.cancel, null))
    }

    private fun waitForTag(p: Pending) {
        pending = p
        show(MaterialAlertDialogBuilder(this).setMessage(R.string.hold_tag)
            .setNegativeButton(R.string.cancel, null)
            .setOnDismissListener { if (pending === p) pending = null })
    }

    // --- Settings ---

    private fun settings() {
        val v = layoutInflater.inflate(R.layout.dialog_settings, null) as ViewGroup
        val months = listOf(R.id.m0, R.id.m1, R.id.m2, R.id.m3).map { v.findViewById<EditText>(it) }
        Fuel.entries.zip(months).forEach { (f, e) -> e.setText(Store.months(this, f).toString()) }
        val days = v.findViewById<EditText>(R.id.days).apply { setText(Store.days(this@MainActivity).joinToString(", ")) }
        var time = Store.time(this)
        val timeButton = v.findViewById<MaterialButton>(R.id.time)
        fun showTime() { timeButton.text = getString(R.string.reminder_time, time.toString()) }
        showTime()
        timeButton.setOnClickListener {
            val picker = MaterialTimePicker.Builder().setTimeFormat(TimeFormat.CLOCK_24H)
                .setHour(time.hour).setMinute(time.minute).build()
            picker.addOnPositiveButtonClickListener { time = LocalTime.of(picker.hour, picker.minute); showTime() }
            picker.show(supportFragmentManager, null)
        }
        val d = show(MaterialAlertDialogBuilder(this).setTitle(R.string.settings).setView(v)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null))
        // own listener so invalid input keeps the dialog open
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val m = months.map { it.text.toString().toIntOrNull()?.takeIf { n -> n in 1..120 } }
            val parsed = runCatching { parseDays(days.text.toString()) }.getOrNull()
            if (parsed == null || null in m) return@setOnClickListener toast(R.string.invalid_settings)
            Store.saveSettings(this, Fuel.entries.zip(m.filterNotNull()).toMap(), parsed, time)
            d.dismiss()
            Reminders.schedule(this)
            if (parsed.isNotEmpty()) askPermission()
            Reminders.notifyDue(this)
            render()
        }
    }
}
