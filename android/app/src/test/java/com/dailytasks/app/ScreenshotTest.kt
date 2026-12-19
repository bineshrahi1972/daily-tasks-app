package com.dailytasks.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.dailytasks.app.data.PriceInfo
import com.dailytasks.app.data.PriceOffer
import com.dailytasks.app.data.PriceStatus
import com.dailytasks.app.ui.AppTheme
import com.dailytasks.app.ui.BoardScreen
import com.dailytasks.app.ui.MainViewModel
import com.dailytasks.app.ui.SettingsScreen
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun vmWithPrices(): MainViewModel {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        val shop = vm.data.lists[0]
        vm.addItems(shop.id, "Onion")
        vm.addItems(shop.id, "Petrol")
        vm.addItems(shop.id, "Jelly")
        val items = vm.data.lists[0].items
        vm.updateItem(items[0].id) {
            it.copy(price = PriceInfo(PriceStatus.OK, PriceOffer("Aldi", "Bakers Life White Bread 650g", 1.89),
                listOf(PriceOffer("Aldi", "Bakers Life White Bread 650g", 1.89), PriceOffer("Coles", "Coles White Bread 650g", 2.20))))
        }
        vm.updateItem(items[1].id) { it.copy(price = PriceInfo(PriceStatus.OK, PriceOffer("Woolworths", "Woolworths Olive Oil 750ml", 8.50))) }
        vm.updateItem(items[2].id) { it.copy(price = PriceInfo(PriceStatus.OK, PriceOffer("Big W", "Omo 2kg", 16.00))) }
        vm.updateItem(items[3].id) { it.copy(price = PriceInfo(PriceStatus.LOADING)) }
        vm.toggleDone(vm.data.lists[0].items.first { it.text == "Jelly" }.id)
        return vm
    }

    @Test fun board() {
        val vm = vmWithPrices()
        compose.setContent { AppTheme { BoardScreen(vm) {} } }
        compose.onRoot().captureRoboImage("../../screens/board.png")
    }

    @Test fun tasksPage() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        vm.setPage(1)
        compose.setContent { AppTheme { BoardScreen(vm) {} } }
        compose.onRoot().captureRoboImage("../../screens/tasks.png")
    }

    @Test fun editSheet() {
        val vm = vmWithPrices()
        compose.setContent { AppTheme { BoardScreen(vm) {} } }
        compose.onNodeWithText("Bread").performClick()
        compose.waitForIdle()
        captureScreenRoboImage("../../screens/edit.png")
    }

    private fun fakeInk(): com.dailytasks.app.data.InkData {
        // a wavy "handwritten" scribble plus a dot, in dp
        val wave = FloatArray(120) { i -> if (i % 2 == 0) (i / 2) * 2.2f else 20f + 9f * kotlin.math.sin((i / 2) * 0.45f) }
        val loop = FloatArray(40) { i -> val a = (i / 2) * 0.33f; if (i % 2 == 0) 150f + 8f * kotlin.math.cos(a) else 20f + 10f * kotlin.math.sin(a) }
        return com.dailytasks.app.data.InkData(listOf(wave, loop, floatArrayOf(175f, 8f)))
    }

    @Test fun nightWithHandwriting() {
        val vm = vmWithPrices()
        vm.updateSettings { it.copy(darkMode = true) }
        vm.addInkItem(vm.data.lists[0].id, fakeInk(), "milk")
        compose.setContent { AppTheme(dark = true) { BoardScreen(vm) {} } }
        compose.onRoot().captureRoboImage("../../screens/night.png")
    }

    @Test fun handwritingPad() {
        compose.setContent {
            AppTheme {
                com.dailytasks.app.ui.HandwritingSheet("Write in Shop", {}, { _, _ -> }, {})
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("../../screens/pen.png")
    }

    @Test fun scanReview() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        vm.showScanForTest(com.dailytasks.app.ui.ScanState.Ready(listOf(
            com.dailytasks.app.ui.ScanLine("eggs", true), com.dailytasks.app.ui.ScanLine("2 bananas", true),
            com.dailytasks.app.ui.ScanLine("call the dentist", false), com.dailytasks.app.ui.ScanLine("dish soap", true),
            com.dailytasks.app.ui.ScanLine("pay electricity bill", false), com.dailytasks.app.ui.ScanLine("milk", true, selected = false),
        ), "Read by Gemini"), vm.data.lists[0].id)
        compose.setContent { AppTheme { com.dailytasks.app.ui.ScanReviewSheet(vm) } }
        compose.waitForIdle()
        captureScreenRoboImage("../../screens/scan.png")
    }

    @Test fun settings() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        compose.setContent { AppTheme { SettingsScreen(vm) {} } }
        compose.onRoot().captureRoboImage("../../screens/settings.png")
    }
}
