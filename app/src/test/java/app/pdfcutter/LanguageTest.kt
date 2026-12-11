package app.pdfcutter

import app.pdfcutter.ui.LANGUAGES
import app.pdfcutter.ui.languageCodeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LanguageTest {
    @Test fun elfSprachenMitDeutschUndEnglisch() {
        assertEquals(11, LANGUAGES.size)
        assertEquals(listOf("de", "en", "zh-CN", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur"), LANGUAGES.map { it.first })
    }

    @Test fun sprachTagsWerdenZugeordnet() {
        assertEquals("zh-CN", languageCodeFor("zh-CN"))
        assertEquals("en", languageCodeFor("en-US"))
        assertEquals("de", languageCodeFor("de"))
        assertEquals("ar", languageCodeFor("ar-EG"))
        assertEquals(null, languageCodeFor("lb"))
    }

    @Test fun startspracheJeAusgabe() {
        assertTrue(BuildConfig.DEFAULT_LANGUAGE in LANGUAGES.map { it.first })
        when (BuildConfig.FLAVOR) {
            "github" -> {
                assertEquals("en", BuildConfig.DEFAULT_LANGUAGE)
                assertTrue(BuildConfig.ASK_LANGUAGE_ON_FIRST_START)
            }
        }
    }

    /** Alle 11 Sprachdateien haben dieselben Texte mit denselben Platzhaltern. */
    @Test fun sprachdateienVollstaendig() {
        val res = File("src/main/res")
        val folders = listOf("values", "values-en", "values-zh-rCN", "values-hi", "values-es", "values-fr",
            "values-ar", "values-bn", "values-pt", "values-ru", "values-ur")
        val re = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        val ph = Regex("%\\d+\\$[sd]")
        fun read(f: String) = re.findAll(File(res, "$f/strings.xml").readText()).associate { it.groupValues[1] to it.groupValues[2] }
        val base = read("values")
        assertTrue(base.containsKey("resume_title") && base.containsKey("lang_pick_title"))
        for (f in folders) {
            val m = read(f)
            assertEquals("Schlüssel in $f", base.keys, m.keys)
            for ((k, v) in m) assertEquals("Platzhalter $f/$k", ph.findAll(base[k]!!).map { it.value }.sorted().toList(), ph.findAll(v).map { it.value }.sorted().toList())
        }
    }
}
