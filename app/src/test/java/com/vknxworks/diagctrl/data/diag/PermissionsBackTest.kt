package com.vknxworks.diagctrl.data.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionsBackTest {
    private val all = listOf("camera", "mic", "fine", "coarse", "bt_scan")

    @Test
    fun onlyGrantedOnesInOrder() {
        val granted = setOf("fine", "camera", "bt_scan")
        assertEquals(listOf("camera", "fine", "bt_scan"), PermissionsBack.toGiveBack(all) { it in granted })
    }

    @Test
    fun nothingGrantedNothingToGiveBack() {
        assertTrue(PermissionsBack.toGiveBack(all) { false }.isEmpty())
    }
}
