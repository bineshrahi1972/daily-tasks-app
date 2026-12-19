package com.dailytasks.app

import androidx.test.core.app.ApplicationProvider
import com.dailytasks.app.ai.PriceFinder
import com.dailytasks.app.data.PriceStatus
import com.dailytasks.app.ui.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LogicTest {
    @Test fun parsesAiAnswerAndPicksCheapest() {
        val raw = "```json\n{\"best\":null,\"offers\":[{\"store\":\"Coles\",\"product\":\"Milk 2L\",\"price\":3.1}," +
            "{\"store\":\"Aldi\",\"product\":\"Farmdale Milk 2L\",\"price\":2.99}],\"note\":\"ok\"}\n```"
        val p = PriceFinder.parse(raw)
        assertEquals(PriceStatus.OK, p.status)
        assertEquals("Aldi", p.best?.store)
        assertEquals(listOf("Aldi", "Coles"), p.offers.map { it.store })
    }

    @Test fun inkSurvivesSaveAndLoad() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        val ink = com.dailytasks.app.data.InkData(listOf(floatArrayOf(1f, 2f, 3.5f, 4f)))
        vm.addInkItem(vm.data.lists[1].id, ink, "call mum")
        val json = com.dailytasks.app.data.appToJson(vm.data)
        val back = com.dailytasks.app.data.appFromJson(json)
        val item = back.lists[1].items.first { it.text == "Call mum" }
        assertEquals(listOf(1f, 2f, 3.5f, 4f), item.ink!!.strokes[0].toList())
    }

    @Test fun notFound() {
        assertEquals(PriceStatus.NOT_FOUND, PriceFinder.parse("{\"best\":null,\"offers\":[],\"note\":\"x\"}").status)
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
        vm.updateItem(shop.items[0].id) {
            it.copy(price = com.dailytasks.app.data.PriceInfo(com.dailytasks.app.data.PriceStatus.OK,
                com.dailytasks.app.data.PriceOffer("Aldi", "Bakers Life White Bread 700g", 2.40)))
        }
        vm.updateItem(shop.items[1].id) {
            it.copy(price = com.dailytasks.app.data.PriceInfo(com.dailytasks.app.data.PriceStatus.OK,
                com.dailytasks.app.data.PriceOffer("Woolworths", "Olive Oil 1L", 12.99), estimated = true))
        }
        val wave = FloatArray(80) { i -> if (i % 2 == 0) (i / 2) * 2.4f else 14f + 7f * kotlin.math.sin((i / 2) * 0.5f) }
        vm.addInkItem(shop.id, com.dailytasks.app.data.InkData(listOf(wave)), "tea")
        vm.toggleDone(vm.data.lists[0].items[3].id)
        val html = com.dailytasks.app.ui.listsToHtml(vm.data.lists, "My Lists")
        assert(html.contains("<svg") && html.contains("Cheapest total"))
        java.io.File("../../screens/print-sample.html").writeText(html)
    }
}
