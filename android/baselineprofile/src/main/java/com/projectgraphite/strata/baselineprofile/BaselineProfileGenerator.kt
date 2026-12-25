package com.projectgraphite.strata.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val APP = "app.projectgraphite.strata"
private const val PATIENCE = 10_000L

class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startup() = rule.collect(packageName = APP, includeInStartupProfile = true) { open() }

    @Test
    fun everyday() = rule.collect(packageName = APP) {
        open()
        val tabs = listOf("Plan", "Spending", "Library").map { device.findObject(tab(it)).visibleCenter }
        val add = device.findObject(By.desc("Add something")).visibleCenter
        scroll()
        tabs.forEach {
            device.click(it.x, it.y)
            device.waitForIdle()
            scroll()
        }
        device.click(add.x, add.y)
        device.wait(Until.hasObject(By.text("Add another")), PATIENCE)
        device.pressBack()
        device.waitForIdle()
    }

    private fun tab(name: String) = By.clickable(true).hasChild(By.text(name))

    private fun MacrobenchmarkScope.open() {
        pressHome()
        startActivityAndWait()
        assertTrue("Sign in to Strata on this device before collecting a profile", device.wait(Until.hasObject(tab("Library")), PATIENCE))
        device.waitForIdle()
    }

    private fun MacrobenchmarkScope.scroll() {
        val (low, high) = device.displayHeight * 3 / 4 to device.displayHeight / 3
        listOf(low to high, high to low).forEach { (from, to) ->
            device.swipe(device.displayWidth / 2, from, device.displayWidth / 2, to, 8)
            device.waitForIdle()
        }
    }
}
