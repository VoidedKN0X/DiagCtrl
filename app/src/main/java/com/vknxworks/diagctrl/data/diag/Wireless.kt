package com.vknxworks.diagctrl.data.diag

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.SystemClock
import android.telephony.TelephonyManager
import android.telephony.euicc.EuiccManager
import com.vknxworks.diagctrl.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import kotlin.math.roundToInt

object WirelessProbe {
    private fun granted(context: Context, p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun locationOn(context: Context): Boolean = context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true

    private fun note(context: Context, id: Int) = Detail(context.getString(R.string.v_note), context.getString(id))

    // ---------- Wi-Fi ----------

    /**
     * Wi-Fi: is it on, which bands and standards the chip supports, and a scan for networks around. Only the
     * number of networks and the strongest signal are kept, never their names.
     */
    @SuppressLint("MissingPermission")
    suspend fun wifi(context: Context): TestResult {
        val wm = context.applicationContext.getSystemService(WifiManager::class.java)
            ?: return TestResult(TestId.WIFI, Outcome.NOT_PRESENT)
        val s = { id: Int -> context.getString(id) }
        val d = mutableListOf<Detail>()
        val bands = buildList {
            add("2.4 GHz")
            if (wm.is5GHzBandSupported) add("5 GHz")
            if (wm.is6GHzBandSupported) add("6 GHz")
        }
        d += Detail(s(R.string.v_bands), bands.joinToString(" · "))
        val std = listOf(
            android.net.wifi.ScanResult.WIFI_STANDARD_11BE to "Wi-Fi 7",
            android.net.wifi.ScanResult.WIFI_STANDARD_11AX to "Wi-Fi 6",
            android.net.wifi.ScanResult.WIFI_STANDARD_11AC to "Wi-Fi 5",
            android.net.wifi.ScanResult.WIFI_STANDARD_11N to "Wi-Fi 4",
        ).firstOrNull { runCatching { wm.isWifiStandardSupported(it.first) }.getOrDefault(false) }?.second
        std?.let { d += Detail(s(R.string.v_standard), it) }
        if (!wm.isWifiEnabled) {
            d += note(context, R.string.v_turn_on_wifi)
            return TestResult(TestId.WIFI, Outcome.SKIPPED, d)
        }
        @Suppress("DEPRECATION")
        val rssi = runCatching { wm.connectionInfo?.rssi }.getOrNull()?.takeIf { it in -126..-1 }
        rssi?.let { d += Detail(s(R.string.v_connected_signal), "$it dBm") }
        val canScan = granted(context, Manifest.permission.ACCESS_FINE_LOCATION) && granted(context, Manifest.permission.NEARBY_WIFI_DEVICES) && locationOn(context)
        if (!canScan) {
            d += note(context, R.string.v_scan_needs_location)
            return TestResult(TestId.WIFI, if (rssi != null) Outcome.PASS else Outcome.SKIPPED, d)
        }
        val done = CompletableDeferred<Unit>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { done.complete(Unit) }
        }
        context.registerReceiver(receiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION), Context.RECEIVER_NOT_EXPORTED)
        try {
            @Suppress("DEPRECATION")
            val started = runCatching { wm.startScan() }.getOrDefault(false)
            // Android limits how often apps may scan; the last results (seconds old) are then used.
            if (started) withTimeoutOrNull(12_000) { done.await() }
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
        val results = runCatching { wm.scanResults }.getOrNull().orEmpty()
        d += Detail(s(R.string.v_networks), results.size.toString())
        results.maxOfOrNull { it.level }?.let { d += Detail(s(R.string.v_best_signal), "$it dBm") }
        val outcome = when {
            results.isNotEmpty() || rssi != null -> Outcome.PASS
            else -> Outcome.FAIL
        }
        if (outcome == Outcome.FAIL) d += note(context, R.string.v_no_networks)
        return TestResult(TestId.WIFI, outcome, d)
    }

    // ---------- Bluetooth ----------

    @SuppressLint("MissingPermission")
    suspend fun bluetooth(context: Context): TestResult {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return TestResult(TestId.BLUETOOTH, Outcome.NOT_PRESENT)
        val s = { id: Int -> context.getString(id) }
        val d = mutableListOf<Detail>()
        val features = buildList {
            if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) add("LE")
            if (runCatching { adapter.isLe2MPhySupported() }.getOrDefault(false)) add("2M PHY")
            if (runCatching { adapter.isLeCodedPhySupported() }.getOrDefault(false)) add("Coded PHY")
            if (runCatching { adapter.isLeAudioSupported() == android.bluetooth.BluetoothStatusCodes.FEATURE_SUPPORTED }.getOrDefault(false)) add("LE Audio")
        }
        if (features.isNotEmpty()) d += Detail(s(R.string.v_features), features.joinToString(" · "))
        if (!granted(context, Manifest.permission.BLUETOOTH_SCAN) || !granted(context, Manifest.permission.BLUETOOTH_CONNECT)) {
            d += note(context, R.string.v_needs_nearby_permission)
            return TestResult(TestId.BLUETOOTH, Outcome.SKIPPED, d)
        }
        if (!adapter.isEnabled) {
            d += note(context, R.string.v_turn_on_bluetooth)
            return TestResult(TestId.BLUETOOTH, Outcome.SKIPPED, d)
        }
        val scanner = adapter.bluetoothLeScanner ?: run {
            d += note(context, R.string.v_turn_on_bluetooth)
            return TestResult(TestId.BLUETOOTH, Outcome.SKIPPED, d)
        }
        val seen = HashSet<String>()
        var strongest = Int.MIN_VALUE
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                synchronized(seen) {
                    seen += result.device.address
                    if (result.rssi > strongest) strongest = result.rssi
                }
            }
        }
        try {
            scanner.startScan(cb)
            delay(6_000)
        } finally {
            runCatching { scanner.stopScan(cb) }
        }
        val count = synchronized(seen) { seen.size }
        d += Detail(s(R.string.v_devices_seen), count.toString())
        if (count > 0) d += Detail(s(R.string.v_best_signal), "$strongest dBm")
        return if (count > 0) TestResult(TestId.BLUETOOTH, Outcome.PASS, d)
        else TestResult(TestId.BLUETOOTH, Outcome.SKIPPED, d + note(context, R.string.v_no_bt_devices))
    }

    // ---------- NFC ----------

    fun nfc(context: Context, tagRead: Boolean = false): TestResult {
        val adapter = NfcAdapter.getDefaultAdapter(context) ?: return TestResult(TestId.NFC, Outcome.NOT_PRESENT)
        val s = { id: Int -> context.getString(id) }
        val d = mutableListOf<Detail>()
        if (!adapter.isEnabled) {
            d += note(context, R.string.v_turn_on_nfc)
            return TestResult(TestId.NFC, Outcome.SKIPPED, d)
        }
        d += Detail(s(R.string.v_status), s(R.string.v_on))
        d += Detail(s(R.string.v_tag_read), s(if (tagRead) R.string.v_yes else R.string.v_not_tried))
        return TestResult(TestId.NFC, Outcome.PASS, d)
    }

    // ---------- GPS ----------

    /** Live satellite figures for the GPS screen. */
    data class Gnss(
        val inView: Int = 0,
        val used: Int = 0,
        val systems: Set<Int> = emptySet(),
        val bestCn0: Float = 0f,
        val fixSeconds: Double? = null,
    )

    private fun systemName(t: Int) = when (t) {
        GnssStatus.CONSTELLATION_GPS -> "GPS"
        GnssStatus.CONSTELLATION_GLONASS -> "GLONASS"
        GnssStatus.CONSTELLATION_GALILEO -> "Galileo"
        GnssStatus.CONSTELLATION_BEIDOU -> "BeiDou"
        GnssStatus.CONSTELLATION_QZSS -> "QZSS"
        GnssStatus.CONSTELLATION_IRNSS -> "NavIC"
        GnssStatus.CONSTELLATION_SBAS -> "SBAS"
        else -> null
    }

    /**
     * Listens to the satellites for up to [maxMillis], stopping early once the phone knows where it is.
     * The position itself is never shown or kept: only how many satellites and how long the fix took.
     */
    @SuppressLint("MissingPermission")
    suspend fun gps(context: Context, maxMillis: Long = 60_000, onUpdate: (Gnss) -> Unit = {}): TestResult {
        val lm = context.getSystemService(LocationManager::class.java)
        if (lm == null || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)) {
            return TestResult(TestId.GPS, Outcome.NOT_PRESENT)
        }
        if (!granted(context, Manifest.permission.ACCESS_FINE_LOCATION)) {
            return TestResult(TestId.GPS, Outcome.SKIPPED, listOf(note(context, R.string.v_needs_location_permission)))
        }
        if (!lm.isLocationEnabled) {
            return TestResult(TestId.GPS, Outcome.SKIPPED, listOf(note(context, R.string.v_turn_on_location)))
        }
        val main = Executor { it.run() }
        val start = SystemClock.elapsedRealtime()
        var state = Gnss()
        val fixed = CompletableDeferred<Unit>()
        val status = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(st: GnssStatus) {
                var used = 0
                var best = 0f
                val systems = HashSet<Int>()
                for (i in 0 until st.satelliteCount) {
                    if (st.usedInFix(i)) used++
                    if (st.getCn0DbHz(i) > best) best = st.getCn0DbHz(i)
                    if (st.getCn0DbHz(i) > 0) systems += st.getConstellationType(i)
                }
                state = state.copy(inView = maxOf(state.inView, st.satelliteCount), used = maxOf(state.used, used), systems = state.systems + systems, bestCn0 = maxOf(state.bestCn0, best))
                onUpdate(state)
            }
        }
        val listener = LocationListener { _: Location ->
            if (state.fixSeconds == null) {
                state = state.copy(fixSeconds = (SystemClock.elapsedRealtime() - start) / 1000.0)
                onUpdate(state)
            }
            fixed.complete(Unit)
        }
        try {
            lm.registerGnssStatusCallback(main, status)
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, LocationRequest.Builder(1_000).build(), main, listener)
            withTimeoutOrNull(maxMillis) { fixed.await() }
            // A moment more for the satellite count to catch up with the fix.
            delay(1_500)
        } finally {
            runCatching { lm.removeUpdates(listener) }
            runCatching { lm.unregisterGnssStatusCallback(status) }
        }
        val s = { id: Int -> context.getString(id) }
        val d = mutableListOf<Detail>()
        d += Detail(s(R.string.v_sats_in_view), state.inView.toString())
        d += Detail(s(R.string.v_sats_used), state.used.toString())
        val names = state.systems.mapNotNull(::systemName).sorted()
        if (names.isNotEmpty()) d += Detail(s(R.string.v_systems), names.joinToString(" · "))
        if (state.bestCn0 > 0) d += Detail(s(R.string.v_best_signal), "${state.bestCn0.roundToInt()} dB-Hz")
        d += Detail(s(R.string.v_fix_time), state.fixSeconds?.let { Fmt.seconds(it) } ?: s(R.string.v_no_fix))
        return when {
            state.fixSeconds != null || state.inView >= 4 && state.bestCn0 >= 20 -> TestResult(TestId.GPS, Outcome.PASS, d)
            state.inView > 0 -> TestResult(TestId.GPS, Outcome.SKIPPED, d + note(context, R.string.v_weak_gps))
            else -> TestResult(TestId.GPS, Outcome.SKIPPED, d + note(context, R.string.v_no_sats))
        }
    }

    // ---------- Mobile network ----------

    fun cellular(context: Context): TestResult {
        val pm = context.packageManager
        val tm = context.getSystemService(TelephonyManager::class.java)
        if (tm == null || !pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return TestResult(TestId.CELLULAR, Outcome.NOT_PRESENT)
        val s = { id: Int -> context.getString(id) }
        val d = mutableListOf<Detail>()
        d += Detail(s(R.string.v_sim_slots), runCatching { tm.activeModemCount }.getOrDefault(1).toString())
        val esim = runCatching { context.getSystemService(EuiccManager::class.java)?.isEnabled == true }.getOrDefault(false)
        d += Detail(s(R.string.v_esim), s(if (esim) R.string.v_yes else R.string.v_no))
        val sim = tm.simState
        d += Detail(
            s(R.string.v_sim),
            s(
                when (sim) {
                    TelephonyManager.SIM_STATE_READY -> R.string.sim_ready
                    TelephonyManager.SIM_STATE_ABSENT -> R.string.sim_absent
                    TelephonyManager.SIM_STATE_PIN_REQUIRED, TelephonyManager.SIM_STATE_PUK_REQUIRED, TelephonyManager.SIM_STATE_NETWORK_LOCKED -> R.string.sim_locked
                    TelephonyManager.SIM_STATE_CARD_IO_ERROR, TelephonyManager.SIM_STATE_CARD_RESTRICTED -> R.string.sim_error
                    else -> R.string.sim_unknown
                },
            ),
        )
        if (sim != TelephonyManager.SIM_STATE_READY) {
            val outcome = if (sim == TelephonyManager.SIM_STATE_CARD_IO_ERROR) Outcome.FAIL else Outcome.SKIPPED
            if (sim == TelephonyManager.SIM_STATE_ABSENT) d += note(context, R.string.v_insert_sim)
            return TestResult(TestId.CELLULAR, outcome, d)
        }
        val strength = runCatching { tm.signalStrength }.getOrNull()
        val level = strength?.level ?: -1
        if (level >= 0) d += Detail(s(R.string.v_signal_bars), "$level / 4")
        strength?.cellSignalStrengths?.firstOrNull()?.dbm?.takeIf { it in -150..-20 }?.let { d += Detail(s(R.string.v_signal), "$it dBm") }
        return when {
            level >= 1 -> TestResult(TestId.CELLULAR, Outcome.PASS, d)
            level == 0 -> TestResult(TestId.CELLULAR, Outcome.FAIL, d + note(context, R.string.v_no_signal))
            else -> TestResult(TestId.CELLULAR, Outcome.SKIPPED, d)
        }
    }
}
