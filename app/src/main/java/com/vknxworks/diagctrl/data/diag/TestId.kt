package com.vknxworks.diagctrl.data.diag

import androidx.annotation.StringRes
import com.vknxworks.diagctrl.R
import kotlinx.serialization.Serializable

/** The groups the tests are listed in. */
enum class Category(@StringRes val title: Int) {
    SCREEN(R.string.cat_screen),
    AUDIO(R.string.cat_audio),
    CAMERA(R.string.cat_camera),
    SENSORS(R.string.cat_sensors),
    CONTROLS(R.string.cat_controls),
    WIRELESS(R.string.cat_wireless),
    POWER(R.string.cat_power),
    STORAGE(R.string.cat_storage),
}

/**
 * Every test DiagCtrl has, in the order the full test runs them. Saved reports refer to these by name, so
 * never rename or remove one; add new ones anywhere.
 *
 * [automatic] tests need nobody to touch the phone: the quick check runs them one after the other.
 */
@Serializable
enum class TestId(
    val category: Category,
    @StringRes val title: Int,
    @StringRes val summary: Int,
    val automatic: Boolean,
) {
    DISPLAY(Category.SCREEN, R.string.t_display, R.string.t_display_sum, false),
    TOUCH(Category.SCREEN, R.string.t_touch, R.string.t_touch_sum, false),
    MULTITOUCH(Category.SCREEN, R.string.t_multitouch, R.string.t_multitouch_sum, false),
    SPEAKER(Category.AUDIO, R.string.t_speaker, R.string.t_speaker_sum, true),
    EARPIECE(Category.AUDIO, R.string.t_earpiece, R.string.t_earpiece_sum, true),
    MICROPHONES(Category.AUDIO, R.string.t_mics, R.string.t_mics_sum, true),
    CAMERAS(Category.CAMERA, R.string.t_cameras, R.string.t_cameras_sum, true),
    FLASH(Category.CAMERA, R.string.t_flash, R.string.t_flash_sum, false),
    MOTION(Category.SENSORS, R.string.t_motion, R.string.t_motion_sum, true),
    PROXIMITY(Category.SENSORS, R.string.t_proximity, R.string.t_proximity_sum, false),
    BIOMETRICS(Category.SENSORS, R.string.t_biometrics, R.string.t_biometrics_sum, false),
    BUTTONS(Category.CONTROLS, R.string.t_buttons, R.string.t_buttons_sum, false),
    VIBRATION(Category.CONTROLS, R.string.t_vibration, R.string.t_vibration_sum, true),
    WIFI(Category.WIRELESS, R.string.t_wifi, R.string.t_wifi_sum, true),
    BLUETOOTH(Category.WIRELESS, R.string.t_bluetooth, R.string.t_bluetooth_sum, true),
    NFC(Category.WIRELESS, R.string.t_nfc, R.string.t_nfc_sum, true),
    GPS(Category.WIRELESS, R.string.t_gps, R.string.t_gps_sum, true),
    CELLULAR(Category.WIRELESS, R.string.t_cellular, R.string.t_cellular_sum, true),
    BATTERY(Category.POWER, R.string.t_battery, R.string.t_battery_sum, true),
    CHARGING(Category.POWER, R.string.t_charging, R.string.t_charging_sum, false),
    PORTS(Category.POWER, R.string.t_ports, R.string.t_ports_sum, false),
    STORAGE(Category.STORAGE, R.string.t_storage, R.string.t_storage_sum, true),
    MEMORY(Category.STORAGE, R.string.t_memory, R.string.t_memory_sum, true),
}
