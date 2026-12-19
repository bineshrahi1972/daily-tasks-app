package com.dailytasks.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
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

    private fun sampleVm(): MainViewModel {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        val shop = vm.data.lists[0]
        vm.addItems(shop.id, "Onion")
        vm.addItems(shop.id, "Petrol")
        vm.addItems(shop.id, "Jelly")
        vm.toggleDone(vm.data.lists[0].items.first { it.text == "Jelly" }.id)
        return vm
    }

    @Test fun board() {
        val vm = sampleVm()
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
        val vm = sampleVm()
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
        val vm = sampleVm()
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

    @Test fun settingsDrive() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        vm.updateSettings { it.copy(driveUri = "content://x/y", driveName = "daily-lists-backup.json in Google Drive", driveLast = 1766100000000L) }
        compose.setContent { AppTheme { SettingsScreen(vm) {} } }
        compose.onNodeWithText("Restore from Drive").performScrollTo()
        compose.onRoot().captureRoboImage("../../screens/settings-drive.png")
    }

    @Test fun outlineStyle() {
        val vm = sampleVm()
        val shop = vm.data.lists[0]
        listOf("Onion" to 0xFFEF5350L, "Petrol" to 0xFF66BB6AL, "Bread" to 0xFFFFCA28L).forEach { (t, c) ->
            vm.updateItem(shop.items.first { it.text == t }.id) { it.copy(color = c) }
        }
        vm.updateSettings { it.copy(colorStyle = com.dailytasks.app.data.ColorStyle.OUTLINE, driveUri = "content://x/y") }
        compose.setContent { AppTheme { BoardScreen(vm) {} } }
        compose.onRoot().captureRoboImage("../../screens/outline.png")
    }

    @Test fun recycleBin() {
        val vm = sampleVm()
        vm.emptyBin()
        val shop = vm.data.lists[0]
        vm.deleteItem(shop.items.first { it.text == "Onion" }.id)
        vm.deleteItem(shop.items.first { it.text == "Olive oil" }.id)
        vm.deleteItem(vm.data.lists[1].items.first { it.text == "Pay bills" }.subItems[0].id)
        vm.clearNotice()
        vm.binOpen = true
        compose.setContent { AppTheme { BoardScreen(vm) {} } }
        compose.waitForIdle()
        captureScreenRoboImage("../../screens/recycle-bin.png")
    }
}
