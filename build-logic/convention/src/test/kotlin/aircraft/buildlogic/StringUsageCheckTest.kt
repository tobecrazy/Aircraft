package aircraft.buildlogic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Covers the pure core of checkAppStringUsage / checkDevStringUsage. */
class StringUsageCheckTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun file(relPath: String, content: String) =
        tmp.root.resolve(relPath).also {
            it.parentFile.mkdirs()
            it.writeText(content)
        }

    private fun strings(vararg keys: String) =
        file(
            "res/values/strings.xml",
            buildString {
                append("<resources>")
                keys.forEach { append("""<string name="$it">v</string>""") }
                append("</resources>")
            }
        )

    @Test
    fun `flags a declared key with no reference`() {
        val xml = strings("greeting")
        val source = file("Foo.kt", "val x = 1")
        assertEquals(listOf("greeting"), findUnusedStringKeys(xml, listOf(source)))
    }

    @Test
    fun `accepts kotlin R string references`() {
        val xml = strings("greeting")
        val source = file("Foo.kt", "val x = context.getString(R.string.greeting)")
        assertTrue(findUnusedStringKeys(xml, listOf(source)).isEmpty())
    }

    @Test
    fun `accepts aliased foundation R string references`() {
        val xml = strings("greeting")
        val source = file("Foo.kt", "import com.young.foundation.R as FoundationR\nval x = FoundationR.string.greeting")
        assertTrue(findUnusedStringKeys(xml, listOf(source)).isEmpty())
    }

    @Test
    fun `accepts xml at string references`() {
        val xml = strings("greeting")
        val arrays = file("res/values/arrays.xml", """<item>@string/greeting</item>""")
        assertTrue(findUnusedStringKeys(xml, listOf(arrays)).isEmpty())
    }

    @Test
    fun `does not count platform strings`() {
        val xml = strings("ok")
        val source = file("Foo.kt", "val x = android.R.string.ok")
        assertEquals(listOf("ok"), findUnusedStringKeys(xml, listOf(source)))
    }

    @Test
    fun `does not treat a referenced longer key as covering its prefix`() {
        val xml = strings("item", "item_long")
        val source = file("Foo.kt", "val x = R.string.item_long")
        assertEquals(listOf("item"), findUnusedStringKeys(xml, listOf(source)))
    }

    @Test
    fun `ignores non string resources in the same file`() {
        val xml = file(
            "res/values/strings.xml",
            """<resources><string-array name="modes"><item>R.string.mode</item></string-array></resources>"""
        )
        assertTrue(readStringKeys(xml).isEmpty())
    }
}
