package ir.ashganharam.app

import ir.ashganharam.app.core.mawkib.MawkibMerge
import ir.ashganharam.app.core.mawkib.MawkibMerge.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class MawkibMergeTest {
    @Test fun rules() {
        assertEquals(Decision.INSERT, MawkibMerge.decide(null, null, "K1", 5))
        assertEquals(Decision.UPDATE, MawkibMerge.decide("K1", 5, "K1", 6))
        assertEquals(Decision.IGNORE_OLD, MawkibMerge.decide("K1", 6, "K1", 6))
        assertEquals(Decision.IGNORE_OLD, MawkibMerge.decide("K1", 6, "K1", 2))
        assertEquals(Decision.REJECT_NOT_OWNER, MawkibMerge.decide("K1", 6, "K2", 9))
    }
}
