package com.dailytasks.app

import androidx.test.core.app.ApplicationProvider
import com.dailytasks.app.ui.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LogicTest {
    @Test fun inkSurvivesSaveAndLoad() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        val ink = com.dailytasks.app.data.InkData(listOf(floatArrayOf(1f, 2f, 3.5f, 4f)))
        vm.addInkItem(vm.data.lists[1].id, ink, "call mum")
        val json = com.dailytasks.app.data.appToJson(vm.data)
        val back = com.dailytasks.app.data.appFromJson(json)
        val item = back.lists[1].items.first { it.text == "Call mum" }
        assertEquals(listOf(1f, 2f, 3.5f, 4f), item.ink!!.strokes[0].toList())
    }

    @Test fun tickedItemsGoToBottomAndBack() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        val list = vm.data.lists[0]
        val first = list.items[0]
        vm.toggleDone(first.id)
        assertEquals(first.id, vm.data.lists[0].items.last().id)
        vm.addItems(list.id, "Milk")
        // new item goes above completed ones
        assertEquals("Milk", vm.data.lists[0].items[vm.data.lists[0].items.size - 2].text)
        vm.toggleDone(first.id)
        assertEquals(false, vm.data.lists[0].items.first { it.id == first.id }.done)
        assertEquals(first.id, vm.data.lists[0].items.last().id) // back at end of active items
    }

    @Test fun dragReorderAndVoiceSplit() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        val l = vm.data.lists[0]
        val a = l.items[0].id; val c = l.items[2].id
        vm.moveItem(l.id, a, c)
        assertEquals(a, vm.data.lists[0].items[2].id)
        vm.addItems(l.id, "milk and eggs, butter", split = true)
        val texts = vm.data.lists[0].items.map { it.text }
        assert(texts.containsAll(listOf("Milk", "Eggs", "Butter")))
    }

    @Test fun duplicatesAreSkippedOrRevived() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        val shop = vm.data.lists[0].id
        val before = vm.data.lists[0].items.size
        vm.addItems(shop, "bread")                       // "Bread" already there
        vm.addItems(shop, "  BREAD. ")
        assertEquals(before, vm.data.lists[0].items.size)
        assert(vm.notice!!.contains("Already on the list"))
        vm.addItems(shop, "eggs and egg and milk", split = true) // repeated in one go
        assertEquals(before + 2, vm.data.lists[0].items.size)
        val milk = vm.data.lists[0].items.first { it.text == "Milk" }
        vm.toggleDone(milk.id)
        vm.addItems(shop, "milk")                         // ticked one comes back instead of a copy
        assertEquals(before + 2, vm.data.lists[0].items.size)
        assertEquals(false, vm.data.lists[0].items.first { it.id == milk.id }.done)
        vm.addInkItem(shop, com.dailytasks.app.data.InkData(listOf(floatArrayOf(1f, 1f))), "Eggs")
        assertEquals(before + 2, vm.data.lists[0].items.size)
        // same text in another list is fine
        vm.addItems(vm.data.lists[1].id, "Bread")
        assert(vm.data.lists[1].items.any { it.text == "Bread" })
    }

    @Test fun backupRoundTripWithoutKeys() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        vm.updateSettings { it.copy(geminiKey = "SECRET-KEY-123", title = "Home") }
        val json = com.dailytasks.app.ui.Backup.toJson(vm.data)
        assert(!json.contains("SECRET-KEY-123"))
        val (back, created) = com.dailytasks.app.ui.Backup.parse(json)
        assert(created > 0)
        assertEquals(vm.data.lists.map { it.name }, back.lists.map { it.name })
        assertEquals("Home", back.settings.title)
        var failed = false
        try { com.dailytasks.app.ui.Backup.parse("{\"hello\":1}") } catch (e: Exception) { failed = true }
        assert(failed)
    }

    @Test fun printHtmlSample() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        val shop = vm.data.lists[0]
        val wave = FloatArray(80) { i -> if (i % 2 == 0) (i / 2) * 2.4f else 14f + 7f * kotlin.math.sin((i / 2) * 0.5f) }
        vm.addInkItem(shop.id, com.dailytasks.app.data.InkData(listOf(wave)), "tea")
        vm.toggleDone(vm.data.lists[0].items[3].id)
        val html = com.dailytasks.app.ui.listsToHtml(vm.data.lists, "My Lists")
        assert(html.contains("<svg") && !html.contains("price"))
        java.io.File("../../screens/print-sample.html").writeText(html)
    }

    @Test fun oldSaveWithPricesStillLoads() {
        val old = """{"version":1,"currentPage":0,"settings":{"title":"Mine","provider":"GEMINI","geminiKey":"k","autoPrice":true,"stores":["Coles"]},
            "lists":[{"id":"a","name":"Shop","type":"SHOPPING","items":[{"id":"1","text":"Bread","done":false,
            "price":{"status":"OK","best":{"store":"Aldi","product":"x","price":2.4},"offers":[],"note":""}}]}]}"""
        val d = com.dailytasks.app.data.appFromJson(org.json.JSONObject(old))
        assertEquals("Bread", d.lists[0].items[0].text)
        assertEquals("Mine", d.settings.title)
        assert(!com.dailytasks.app.data.appToJson(d).toString().contains("price"))
    }

    private fun waitFor(cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!cond() && System.currentTimeMillis() < end) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(50)
        }
        assert(cond())
    }

    @Test fun driveBackupConnectBackupRestore() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        vm.updateSettings { it.copy(geminiKey = "SECRET") }
        val f = java.io.File.createTempFile("drive", ".json")
        vm.connectDrive(android.net.Uri.fromFile(f))
        waitFor { vm.data.settings.driveLast > 0 }
        val text = f.readText()
        assert(text.contains("Daily Tasks") && !text.contains("SECRET") && !text.contains("driveUri\":\"file"))
        vm.restoreFromDrive()
        waitFor { vm.pendingRestore != null }
        assert(vm.pendingRestore!!.second.contains("2 lists"))
        vm.cancelRestore()
        vm.disconnectDrive()
        assertEquals(null, vm.data.settings.driveUri)
    }

    @Test fun everyChangeIsSavedToDriveByItself() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        val f = java.io.File.createTempFile("drive", ".json")
        vm.connectDrive(android.net.Uri.fromFile(f))
        waitFor { vm.driveSync == com.dailytasks.app.ui.DriveSync.SAVED && f.length() > 0 }
        val shop = vm.data.lists[0].id
        fun settle(check: () -> Boolean) {
            val end = System.currentTimeMillis() + 10_000
            while (!check() && System.currentTimeMillis() < end) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS); Thread.sleep(30)
            }
            assert(check())
        }
        vm.addItems(shop, "Pineapple")                                   // add
        assertEquals(com.dailytasks.app.ui.DriveSync.PENDING, vm.driveSync)
        settle { f.readText().contains("Pineapple") && vm.driveSync == com.dailytasks.app.ui.DriveSync.SAVED }
        val id = vm.data.lists[0].items.first { it.text == "Pineapple" }.id
        vm.toggleDone(id)                                                // tick
        settle { com.dailytasks.app.data.appFromJson(org.json.JSONObject(f.readText())).lists[0].items.first { it.id == id }.done }
        vm.deleteItem(id)                                                // delete
        vm.flushDrive()                                                  // app closed: saved straight away
        settle { com.dailytasks.app.data.appFromJson(org.json.JSONObject(f.readText())).lists[0].items.none { it.id == id } &&
            vm.driveSync == com.dailytasks.app.ui.DriveSync.SAVED }
        vm.setPage(1)                                                    // just swiping pages doesn't upload
        assertEquals(com.dailytasks.app.ui.DriveSync.SAVED, vm.driveSync)
    }

    @Test fun recycleBinRestoresItemsSubItemsAndLists() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        vm.emptyBin()
        val shop = vm.data.lists[0]
        val olive = shop.items[1]
        vm.deleteItem(olive.id)
        assertEquals(1, vm.data.bin.size)
        assert(vm.data.lists[0].items.none { it.id == olive.id })
        vm.restoreFromBin(vm.data.bin[0].id)
        assertEquals(olive.id, vm.data.lists[0].items[1].id)   // back in the same place
        assertEquals(0, vm.data.bin.size)

        // sub-item goes back under its parent
        val bills = vm.data.lists[1].items.first { it.text == "Pay bills" }
        val internet = bills.subItems[1]
        vm.deleteItem(internet.id)
        assertEquals(1, vm.data.lists[1].items.first { it.id == bills.id }.subItems.size)
        vm.undoDelete()
        assertEquals(internet.id, vm.data.lists[1].items.first { it.id == bills.id }.subItems[1].id)

        // a whole list, then an item whose list is gone
        val tasks = vm.data.lists[1]
        vm.deleteItem(tasks.items[0].id)
        vm.deleteList(tasks.id)
        assertEquals(1, vm.data.lists.size)
        assertEquals(2, vm.data.bin.size)
        vm.restoreFromBin(vm.data.bin.first { it.list != null }.id)
        assertEquals(tasks.id, vm.data.lists[1].id)
        vm.restoreFromBin(vm.data.bin[0].id)
        assertEquals("Morning walk", vm.data.lists[1].items[0].text)

        // clear completed -> bin, undo puts them all back
        vm.toggleDone(vm.data.lists[0].items[0].id)
        vm.toggleDone(vm.data.lists[0].items[0].id)
        vm.clearCompleted(vm.data.lists[0].id)
        assertEquals(2, vm.data.bin.size)
        assertEquals(vm.undoMessage, vm.notice)
        vm.undoDelete()
        assertEquals(2, vm.data.lists[0].items.count { it.done })
        assertEquals(0, vm.data.bin.size)

        // bin survives save/load; old entries are dropped after 30 days
        vm.deleteItem(vm.data.lists[0].items[0].id)
        val back = com.dailytasks.app.data.appFromJson(com.dailytasks.app.data.appToJson(vm.data))
        assertEquals(vm.data.bin[0].item!!.text, back.bin[0].item!!.text)
        val old = back.bin.map { it.copy(deletedAt = 0L) }
        assertEquals(0, com.dailytasks.app.data.pruneBin(old).size)
    }

    @Test fun colourStyleSavedAndOldSettingRead() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        vm.updateSettings { it.copy(colorStyle = com.dailytasks.app.data.ColorStyle.OUTLINE) }
        val back = com.dailytasks.app.data.appFromJson(com.dailytasks.app.data.appToJson(vm.data))
        assertEquals(com.dailytasks.app.data.ColorStyle.OUTLINE, back.settings.colorStyle)
        val old = org.json.JSONObject("""{"lists":[],"settings":{"fillColor":false}}""")
        assertEquals(com.dailytasks.app.data.ColorStyle.STRIPE, com.dailytasks.app.data.appFromJson(old).settings.colorStyle)
    }
}
