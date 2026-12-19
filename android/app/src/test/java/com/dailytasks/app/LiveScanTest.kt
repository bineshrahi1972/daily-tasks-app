package com.dailytasks.app

import com.dailytasks.app.ai.ListReader
import com.dailytasks.app.data.Settings
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs only when LIVE_GEMINI_KEY and LIVE_SCAN_IMAGE are set: real Gemini call through the app's own code. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveScanTest {
    @Test fun realScanOfPaperList() {
        val key = System.getenv("LIVE_GEMINI_KEY").orEmpty()
        val img = System.getenv("LIVE_SCAN_IMAGE").orEmpty()
        assumeTrue(key.isNotBlank() && img.isNotBlank())
        val lines = runBlocking { ListReader.readListFromImage(java.io.File(img).readBytes(), Settings(geminiKey = key)) }
        println("LIVE SCAN: " + lines.joinToString(" | ") { (if (it.isShopping) "SHOP " else "TASK ") + it.text })
        assert(lines.size >= 5)
    }
}
