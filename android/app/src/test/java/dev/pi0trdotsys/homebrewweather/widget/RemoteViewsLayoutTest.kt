package dev.pi0trdotsys.homebrewweather.widget

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A widget's layout is inflated as RemoteViews, which only allows a fixed list of view classes. A plain `<View>` is not on it:
 * a layout that uses one compiles, installs and then fails to load on the home screen ("problem loading widget"), which no
 * other test sees. This reads the widget layouts and holds them to the list (the framework's own, API 31).
 */
class RemoteViewsLayoutTest {

    private val allowed = setOf(
        "FrameLayout", "LinearLayout", "RelativeLayout", "GridLayout", "AbsoluteLayout",
        "TextView", "Button", "ImageButton", "ImageView", "ProgressBar", "Chronometer", "AnalogClock", "TextClock",
        "ViewFlipper", "ViewStub", "ListView", "GridView", "StackView", "AdapterViewFlipper",
        "CheckBox", "RadioButton", "RadioGroup", "Switch", "SeekBar",
    )

    @Test
    fun `widget layouts use only classes RemoteViews may inflate`() {
        val dir = File("src/main/res/layout")
        val files = dir.listFiles { f -> f.name.startsWith("widget_") && f.name.endsWith(".xml") }.orEmpty()
        assertTrue("found the layouts", files.isNotEmpty())
        val bad = files.flatMap { f ->
            Regex("<([A-Za-z][A-Za-z0-9_.]*)").findAll(f.readText().replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), ""))
                .map { it.groupValues[1] }
                .filter { it !in allowed }
                .map { "${f.name}: <$it>" }
                .toList()
        }
        assertTrue("not allowed in RemoteViews: $bad", bad.isEmpty())
    }
}
