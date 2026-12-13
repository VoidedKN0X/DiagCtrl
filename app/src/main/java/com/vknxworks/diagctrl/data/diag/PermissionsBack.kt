package com.vknxworks.diagctrl.data.diag

/**
 * "Give permissions back": after testing a customer's phone, DiagCtrl hands back the access its tests needed
 * (camera, microphone, location, nearby devices), so it doesn't keep that access on the phone until it's uninstalled.
 * Android takes them back as soon as DiagCtrl is no longer on screen (`Context.revokeSelfPermissionsOnKill`), and
 * the next test asks for them again. Pure, so it's unit tested.
 */
object PermissionsBack {
    /** The test permissions that are granted now, in [all]'s order: what "Give permissions back" returns. */
    fun toGiveBack(all: List<String>, granted: (String) -> Boolean): List<String> = all.filter(granted)
}
