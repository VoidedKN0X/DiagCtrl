package com.vknxworks.diagctrl.data.diag

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.vknxworks.diagctrl.R
import kotlin.math.abs

/** One look at the battery and the charger. */
data class PowerState(
    /** 0..1, or null when unknown. */
    val level: Double?,
    val health: Int,
    val tempC: Double?,
    val volts: Double?,
    val plugged: Int,
    val status: Int,
    /** Current flowing in or out, in mA (always positive; [charging] says which way). */
    val currentMa: Double?,
    val chargeCounterMah: Double?,
    /** Charge cycles, or null when the phone doesn't report them (see [PowerProbe.reportedCycles]). */
    val cycles: Int?,
    val technology: String?,
) {
    val charging: Boolean get() = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    val pluggedIn: Boolean get() = plugged != 0
    val watts: Double? get() = if (volts != null && currentMa != null) volts * currentMa / 1000.0 else null
}

object PowerProbe {
    fun read(context: Context): PowerState? {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val bm = context.getSystemService(BatteryManager::class.java)
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val mv = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val cycles = i.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)
        // Microamperes, as Android documents it. The sign differs between phones, so only the size is used.
        val now = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)?.takeIf { it != Int.MIN_VALUE && it != 0 }
        val counter = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)?.takeIf { it > 0 && it != Int.MIN_VALUE }
        val ma = now?.let { abs(it.toDouble()) / 1000.0 }
        return PowerState(
            level = if (level >= 0 && scale > 0) level.toDouble() / scale else null,
            health = i.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN),
            tempC = if (temp != Int.MIN_VALUE) temp / 10.0 else null,
            volts = if (mv > 0) (if (mv > 100) mv / 1000.0 else mv.toDouble()) else null,
            plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0),
            status = i.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN),
            currentMa = ma,
            chargeCounterMah = counter?.let { it / 1000.0 },
            cycles = reportedCycles(cycles),
            technology = i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * The charge cycle count Android hands out, or null when it isn't a real reading. Android (14+) fills this in
     * from the battery driver and puts 0 there when the driver has no cycle counter, and older versions leave it
     * out altogether; a battery that has really seen no cycle yet can't be told apart from that. So 0 isn't shown as
     * a count ("0 charge cycles" on a years-old phone): the row says the figure isn't available instead.
     */
    fun reportedCycles(raw: Int): Int? = raw.takeIf { it > 0 }

    /** The charge cycles row: the count, or "Not available". */
    fun cyclesDetail(context: Context, p: PowerState): Detail =
        Detail(context.getString(R.string.v_cycles), p.cycles?.let { Fmt.int(it) } ?: context.getString(R.string.v_not_available))

    fun healthLabel(context: Context, health: Int): String = context.getString(
        when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> R.string.bh_good
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> R.string.bh_overheat
            BatteryManager.BATTERY_HEALTH_DEAD -> R.string.bh_dead
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> R.string.bh_over_voltage
            BatteryManager.BATTERY_HEALTH_COLD -> R.string.bh_cold
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> R.string.bh_failure
            else -> R.string.bh_unknown
        },
    )

    fun sourceLabel(context: Context, plugged: Int): String = context.getString(
        when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> R.string.src_ac
            BatteryManager.BATTERY_PLUGGED_USB -> R.string.src_usb
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> R.string.src_wireless
            BatteryManager.BATTERY_PLUGGED_DOCK -> R.string.src_dock
            0 -> R.string.src_none
            else -> R.string.src_other
        },
    )

    /**
     * Battery health from what Android shares with apps: the battery's own health flag, temperature, voltage,
     * charge cycles (Android 14+, where the phone reports them) and an estimate of the full capacity from the
     * charge counter. Phones don't tell apps the design capacity, so the estimate isn't compared with it.
     */
    fun battery(context: Context): TestResult {
        val p = read(context) ?: return TestResult(TestId.BATTERY, Outcome.SKIPPED)
        val s = { id: Int -> context.getString(id) }
        val d = mutableListOf<Detail>()
        p.level?.let { d += Detail(s(R.string.v_level), Fmt.percent(it)) }
        d += Detail(s(R.string.v_health), healthLabel(context, p.health))
        p.tempC?.let { d += Detail(s(R.string.v_temperature), Fmt.celsius(it)) }
        p.volts?.let { d += Detail(s(R.string.v_voltage), Fmt.volts(it)) }
        d += cyclesDetail(context, p)
        val level = p.level
        val counter = p.chargeCounterMah
        // Only from a reasonably full battery: near empty, small errors in either figure blow up the estimate.
        if (level != null && counter != null && level >= 0.25) {
            val full = counter / level
            if (full in 500.0..30_000.0) d += Detail(s(R.string.v_capacity_est), Fmt.mah(full))
        }
        p.technology?.let { d += Detail(s(R.string.v_technology), it) }
        d += Detail(s(R.string.v_source), sourceLabel(context, p.plugged))
        val bad = p.health in listOf(
            BatteryManager.BATTERY_HEALTH_DEAD,
            BatteryManager.BATTERY_HEALTH_OVERHEAT,
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE,
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE,
        ) || (p.tempC ?: 0.0) >= 50.0
        return TestResult(TestId.BATTERY, if (bad) Outcome.FAIL else Outcome.PASS, d)
    }

    /** The charging result from a few seconds of readings while plugged in. */
    fun chargingResult(context: Context, samples: List<PowerState>): TestResult {
        val last = samples.lastOrNull() ?: return TestResult(TestId.CHARGING, Outcome.SKIPPED)
        val s = { id: Int -> context.getString(id) }
        val d = mutableListOf<Detail>()
        d += Detail(s(R.string.v_source), sourceLabel(context, last.plugged))
        val charging = samples.filter { it.charging }
        val ma = charging.mapNotNull { it.currentMa }.map { it }.mean().takeIf { it > 0 }
        val w = charging.mapNotNull { it.watts }.mean().takeIf { it > 0 }
        ma?.let { d += Detail(s(R.string.v_current), Fmt.milliamps(it)) }
        w?.let { d += Detail(s(R.string.v_power), Fmt.watts(it)) }
        last.level?.let { d += Detail(s(R.string.v_level), Fmt.percent(it)) }
        val full = last.status == BatteryManager.BATTERY_STATUS_FULL
        if (full) d += Detail(s(R.string.v_status), s(R.string.v_full))
        val ok = last.pluggedIn && (full || (charging.isNotEmpty() && (ma ?: 0.0) >= 50.0))
        return TestResult(TestId.CHARGING, if (ok) Outcome.PASS else Outcome.FAIL, d)
    }
}
