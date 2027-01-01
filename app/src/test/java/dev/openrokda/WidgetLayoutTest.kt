package dev.openrokda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** A launcher draws only a short list of views inside a widget. One other, even a plain View, and it says "Can't load widget". */
class WidgetLayoutTest {
    private val allowed = setOf("FrameLayout", "LinearLayout", "RelativeLayout", "GridLayout", "TextView", "Button", "ImageView", "ImageButton", "ProgressBar", "Chronometer")

    @Test fun widgetsHoldOnlyWhatALauncherDraws() {
        val files = File("src/main/res/layout").listFiles { f -> f.name.startsWith("widget_") }!!
        assertTrue(files.isNotEmpty())
        for (f in files) {
            val all = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f).getElementsByTagName("*")
            assertEquals(f.name, emptyList<String>(), (0 until all.length).map { all.item(it).nodeName }.filter { it !in allowed })
        }
    }
}
