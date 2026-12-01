package com.unreel.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RulesParserTest {

    @Test
    fun `gecerli dosya dogru ayristirilir`() {
        val rules = RulesParser.parse(
            """
            {
              "schemaVersion": 1,
              "rulesVersion": 7,
              "apps": {
                "com.example": {
                  "tab": { "viewIds": ["a:id/x"], "descriptions": ["Reels"], "texts": ["Reels"], "verified": true }
                }
              }
            }
            """
        )

        assertEquals(7, rules.rulesVersion)
        val app = rules.apps.getValue("com.example")
        assertEquals(listOf("a:id/x"), app.tab.viewIds)
        assertEquals(listOf("Reels"), app.tab.descriptions)
        assertTrue(app.tab.verified)
    }

    @Test
    fun `eksik alanlar bos kabul edilir`() {
        val rules = RulesParser.parse("""{ "schemaVersion": 1, "apps": { "com.example": {} } }""")

        assertEquals(0, rules.rulesVersion)
        val app = rules.apps.getValue("com.example")
        assertEquals(SignalSet.EMPTY, app.tab)
        assertEquals(SignalSet.EMPTY, app.viewer)
    }

    @Test
    fun `bos ve metin olmayan elemanlar atlanir`() {
        val rules = RulesParser.parse(
            """{ "schemaVersion": 1, "apps": { "p": { "tab": { "texts": ["  Reels ", "", 5, null] } } } }"""
        )

        assertEquals(listOf("Reels"), rules.apps.getValue("p").tab.texts)
        assertFalse(rules.apps.getValue("p").tab.verified)
    }

    @Test
    fun `requireClickable okunur, yoksa false kabul edilir`() {
        val rules = RulesParser.parse(
            """{ "schemaVersion": 1, "apps": { "p": { "tab": { "requireClickable": true }, "viewer": {} } } }"""
        )

        assertTrue(rules.apps.getValue("p").tab.requireClickable)
        assertFalse(rules.apps.getValue("p").viewer.requireClickable)
    }

    @Test
    fun `sekme ortu rengi okunur, yoksa ya da bozuksa varsayilan`() {
        val rules = RulesParser.parse(
            """
            { "schemaVersion": 1, "apps": {
                "a": { "tabCover": { "light": "#FAFAFA", "dark": "#800F0F0F" } },
                "b": {},
                "c": { "tabCover": { "light": "beyaz", "dark": "#12345" } }
            } }
            """
        )

        assertEquals(TabCover(0xFFFAFAFA.toInt(), 0x800F0F0F.toInt()), rules.apps.getValue("a").tabCover)
        assertEquals(TabCover.DEFAULT, rules.apps.getValue("b").tabCover)
        assertEquals(TabCover.DEFAULT, rules.apps.getValue("c").tabCover)
    }

    @Test(expected = RulesException::class)
    fun `bozuk JSON hata firlatir`() {
        RulesParser.parse("{ bu json degil")
    }

    @Test(expected = RulesException::class)
    fun `bilinmeyen schemaVersion hata firlatir`() {
        RulesParser.parse("""{ "schemaVersion": 2, "apps": {} }""")
    }

    @Test(expected = RulesException::class)
    fun `schemaVersion yoksa hata firlatir`() {
        RulesParser.parse("""{ "apps": {} }""")
    }

    @Test
    fun `depodaki rules json gecerlidir`() {
        // Birim testleri app/ modül klasöründe çalışır; paketlenen gerçek dosyayı da doğruluyoruz.
        val rules = RulesParser.parse(File("../rules/rules.json").readText())

        assertTrue(rules.apps.containsKey("com.instagram.android"))
        assertTrue(rules.apps.containsKey("com.google.android.youtube"))
    }
}
