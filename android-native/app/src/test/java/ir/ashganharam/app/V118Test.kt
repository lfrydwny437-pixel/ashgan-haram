package ir.ashganharam.app

import ir.ashganharam.app.core.security.AppLockPolicy
import ir.ashganharam.app.core.security.BorderSafe
import ir.ashganharam.app.core.security.CrashFormat
import ir.ashganharam.app.core.security.PanicPin
import ir.ashganharam.app.core.security.SecurePin
import ir.ashganharam.app.core.security.Sunlight
import org.junit.Assert.*
import org.junit.Test

/** v1.18: roadmap §2.55 (sunlight contrast), §2.56 (app lock), §2.57 (panic PIN), §2.59 (crash log), §2.60 (border-safe). */
class V118Test {
    @Test fun sunlightHysteresis() {
        assertTrue(Sunlight.next(false, 20_000f))
        assertTrue(Sunlight.next(true, 9_000f))      // between thresholds: keep
        assertFalse(Sunlight.next(false, 9_000f))
        assertFalse(Sunlight.next(true, 4_000f))
        assertTrue(Sunlight.effective(Sunlight.Mode.ON, false)); assertFalse(Sunlight.effective(Sunlight.Mode.OFF, true))
        assertTrue(Sunlight.effective(Sunlight.Mode.AUTO, true))
        assertEquals(Sunlight.Mode.OFF, Sunlight.Mode.of("bogus")); assertEquals(Sunlight.Mode.AUTO, Sunlight.Mode.of("auto"))
    }

    @Test fun lockTimingAndBackoff() {
        assertFalse(AppLockPolicy.shouldLock(false, 0, 999_999, 0))
        assertFalse(AppLockPolicy.shouldLock(true, null, 999_999, 0))      // never went to the background
        assertTrue(AppLockPolicy.shouldLock(true, 1_000, 1_000, 0))         // «every time»
        assertFalse(AppLockPolicy.shouldLock(true, 1_000, 30_999, 30))
        assertTrue(AppLockPolicy.shouldLock(true, 1_000, 31_000, 30))
        assertEquals(0L, AppLockPolicy.waitMs(4))
        assertEquals(30_000L, AppLockPolicy.waitMs(5)); assertEquals(60_000L, AppLockPolicy.waitMs(6))
        assertEquals(15 * 60_000L, AppLockPolicy.waitMs(50))
    }

    @Test fun pins() {
        assertTrue(SecurePin.valid("1234")); assertTrue(SecurePin.valid("12345678"))
        assertFalse(SecurePin.valid("123")); assertFalse(SecurePin.valid("123456789")); assertFalse(SecurePin.valid("12a4"))
        val salt = ByteArray(16) { it.toByte() }
        val h = SecurePin.hash("4321", salt, 1000)
        assertTrue(SecurePin.matches("4321", salt, SecurePin.hash("4321", salt)))
        assertFalse(java.security.MessageDigest.isEqual(h, SecurePin.hash("4322", salt, 1000)))
        assertFalse(java.security.MessageDigest.isEqual(h, SecurePin.hash("4321", ByteArray(16), 1000)))   // salt matters
        assertFalse(PanicPin.acceptable("1111", "1111")); assertTrue(PanicPin.acceptable("2222", "1111")); assertFalse(PanicPin.acceptable("22", null))
    }

    @Test fun crashFilesKeepNewestTen() {
        val names = (1..14).map { CrashFormat.fileName(1_700_000_000_000L + it) } + "notes.txt"
        val del = CrashFormat.toDelete(names)
        assertEquals(4, del.size)
        assertTrue(del.all { CrashFormat.timeOf(it)!! <= 1_700_000_000_004L })
        assertNull(CrashFormat.timeOf("notes.txt"))
        val r = CrashFormat.report("2026-12-20T10:00:00+0330", "1.18.2500", 2500, 21, "Samsung A10", "main", "java.lang.IllegalStateException: x\n\tat a.b")
        assertTrue(r.contains("API 21") && r.contains("1.18.2500 (2500)") && r.contains("IllegalStateException"))
        assertEquals(CrashFormat.MAX_CHARS, CrashFormat.report("t", "v", 1, 21, "d", "m", "x".repeat(50_000)).length)
    }

    @Test fun borderSafeRoutes() {
        assertTrue(BorderSafe.hidden(true, "Docs"))
        assertTrue(BorderSafe.hidden(true, "PrivateChat(peer=abc)"))
        assertTrue(BorderSafe.hidden(true, "CaravanChat(groupId=g1)"))
        assertFalse(BorderSafe.hidden(true, "Emergency")); assertFalse(BorderSafe.hidden(true, "Home"))
        assertFalse(BorderSafe.hidden(true, "DocsHelp"))       // exact names only
        assertFalse(BorderSafe.hidden(false, "Docs"))
        // the real Route names line up with the list
        assertEquals("Docs", ir.ashganharam.app.ui.Route.Docs.toString())
        assertTrue(ir.ashganharam.app.ui.Route.PrivateChat("k").toString().startsWith("PrivateChat("))
        assertTrue(BorderSafe.hidden(true, ir.ashganharam.app.ui.Route.WomenHealth.toString()))
        assertTrue(BorderSafe.hidden(true, ir.ashganharam.app.ui.Route.BackupR.toString()))
    }
}
