package com.dailytasks.app

import com.dailytasks.app.ai.PriceFinder
import com.dailytasks.app.data.Settings
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs only when LIVE_GEMINI_KEY is set: real call to Gemini through the app's own code. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LivePriceTest {
    @Test fun realGeminiLookup() {
        val key = System.getenv("LIVE_GEMINI_KEY").orEmpty()
        assumeTrue(key.isNotBlank())
        val p = runBlocking { PriceFinder.find("Olive oil", Settings(geminiKey = key)) }
        println("LIVE RESULT: status=${p.status} estimated=${p.estimated} best=${p.best} offers=${p.offers.size} note=${p.note}")
        assert(p.status.name == "OK")
    }

    @Test fun realScanOfPaperList() {
        val key = System.getenv("LIVE_GEMINI_KEY").orEmpty()
        val img = System.getenv("LIVE_SCAN_IMAGE").orEmpty()
        assumeTrue(key.isNotBlank() && img.isNotBlank())
        val lines = runBlocking { PriceFinder.readListFromImage(java.io.File(img).readBytes(), Settings(geminiKey = key)) }
        println("LIVE SCAN: " + lines.joinToString(" | ") { (if (it.isShopping) "SHOP " else "TASK ") + it.text })
        assert(lines.size >= 5)
    }
}
