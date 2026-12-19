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
}
