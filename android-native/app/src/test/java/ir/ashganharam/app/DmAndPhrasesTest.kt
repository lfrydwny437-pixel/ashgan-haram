package ir.ashganharam.app

import ir.ashganharam.app.core.caravan.CaravanCrypto
import ir.ashganharam.app.core.currency.Currency
import ir.ashganharam.app.core.dm.DmCrypto
import ir.ashganharam.app.core.dm.KeyDirectory
import ir.ashganharam.app.core.phrases.Phrases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DmAndPhrasesTest {
    private val alice = "AliceSigningKey0123456789abcdef"
    private val bob = "BobSigningKey0123456789abcdefgh"
    private val eve = "EveSigningKey0123456789abcdefgh"

    @Test fun privateMessageOnlyForTheRecipient() {
        val b = CaravanCrypto.newX25519(); val e = CaravanCrypto.newX25519()
        val sealed = DmCrypto.seal(b.publicKey, alice, bob, "m1", "سلام".toByteArray())
        assertEquals("سلام", String(DmCrypto.open(b.privateKey, alice, bob, "m1", sealed)!!))
        assertNull("another phone cannot read it", DmCrypto.open(e.privateKey, alice, bob, "m1", sealed))
        assertNull("cannot be replayed under another id", DmCrypto.open(b.privateKey, alice, bob, "m2", sealed))
        assertNull("cannot claim another sender", DmCrypto.open(b.privateKey, eve, bob, "m1", sealed))
        val bad = sealed.copyOf(); bad[40] = (bad[40].toInt() xor 1).toByte()
        assertNull("tampering is detected", DmCrypto.open(b.privateKey, alice, bob, "m1", bad))
        assertNull(DmCrypto.open(b.privateKey, alice, bob, "m1", ByteArray(10)))
    }

    @Test fun eachMessageUsesAFreshKey() {
        val b = CaravanCrypto.newX25519()
        val s1 = DmCrypto.seal(b.publicKey, alice, bob, "m1", "x".toByteArray()); val s2 = DmCrypto.seal(b.publicKey, alice, bob, "m1", "x".toByteArray())
        assertTrue(!s1.copyOfRange(0, 32).contentEquals(s2.copyOfRange(0, 32)))
    }

    @Test fun keyDirectoryKeepsNewestAndNeverLosesTheKey() {
        val old = KeyDirectory.Entry(alice, "XPUB1", "علی", null, 100)
        val newer = KeyDirectory.Entry(alice, "", "علی رضایی", "AVATAR", 200)
        val m = KeyDirectory.merge(old, newer)
        assertEquals("XPUB1", m.xpubB64); assertEquals("علی رضایی", m.name); assertEquals("AVATAR", m.avatar)
        assertEquals("XPUB1", KeyDirectory.merge(m, KeyDirectory.Entry(alice, "XPUB0", "", null, 50)).xpubB64)
        val many = (0 until KeyDirectory.MAX_ENTRIES + 10).associate { "k$it" to KeyDirectory.Entry("k$it", "x", "", null, it.toLong()) }
        val t = KeyDirectory.trim(many)
        assertEquals(KeyDirectory.MAX_ENTRIES, t.size); assertTrue("k0" !in t)
    }

    @Test fun phrasesCoverEveryCategoryAndSearch() {
        Phrases.Category.entries.forEach { c -> assertTrue("$c has phrases", Phrases.of(c).size >= 3) }
        Phrases.all.forEach { p -> assertTrue(p.ar.isNotBlank() && p.faPron.isNotBlank() && p.latin.isNotBlank() && p.fa.isNotBlank()) }
        assertTrue(Phrases.search("دکتر").any { it.cat == Phrases.Category.MEDICAL })
        assertTrue(Phrases.search("water").isNotEmpty())
        assertTrue(Phrases.search("وين").size >= 5)
    }

    @Test fun converterWithUserRates() {
        val r = Currency.Rates(iqdPerUsd = 1420.0, iqdPer1000Toman = 12.5)
        assertEquals(142_000.0, Currency.convert(100.0, Currency.Money.USD, Currency.Money.IQD, r)!!, 0.001)
        assertEquals(1_000_000.0, Currency.convert(12_500.0, Currency.Money.IQD, Currency.Money.TOMAN, r)!!, 0.001)
        assertEquals(10.0, Currency.convert(14_200.0, Currency.Money.IQD, Currency.Money.USD, r)!!, 0.001)
        assertNull(Currency.convert(1.0, Currency.Money.USD, Currency.Money.IQD, Currency.Rates(null, null)))
        assertEquals(25_000.0, Currency.parseNumber("۲۵٬۰۰۰")!!, 0.0)
        assertEquals(1.5, Currency.parseNumber("١٫٥")!!, 0.0)
        assertNull(Currency.parseNumber("12a"))
        assertEquals("142,000", Currency.format(142_000.4, Currency.Money.IQD))
        assertEquals("10.50", Currency.format(10.5, Currency.Money.USD))
        assertEquals(listOf(25000 to 1, 10000 to 1, 5000 to 1, 250 to 1), Currency.notesFor(40_250))
    }

    @Test fun onlineRateParsingIsStrict() {
        assertEquals(1418.0, Currency.parseUsdIqd("""{"result":"success","rates":{"IQD":1418.0,"USD":1}}""")!!, 0.0)
        assertNull(Currency.parseUsdIqd("""{"result":"error"}"""))
        assertNull(Currency.parseUsdIqd("""{"result":"success","rates":{"IQD":3}}"""))
        assertNotNull(Phrases.all.firstOrNull())
    }
}
