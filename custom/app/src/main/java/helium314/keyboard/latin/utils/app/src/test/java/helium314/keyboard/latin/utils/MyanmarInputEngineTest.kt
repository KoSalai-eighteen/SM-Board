package helium314.keyboard.latin.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MyanmarInputEngineTest {

    private fun type(engine: MyanmarInputEngine, keys: String): String {
        val buf = StringBuilder()
        for (ch in keys) {
            val tail = if (buf.length > 6) buf.substring(buf.length - 6) else buf.toString()
            val edit = engine.process(tail, ch)
            if (edit != null) {
                if (edit.deleteBeforeCursor > 0) {
                    buf.delete(buf.length - edit.deleteBeforeCursor, buf.length)
                }
                buf.append(edit.replacement)
            } else {
                buf.append(ch)
            }
        }
        return buf.toString()
    }

    @Test
    fun reorderingAndAutoAa() {
        val e = MyanmarInputEngine()
        assertEquals("\u1000\u1031", type(e, "\u1031\u1000"))
        e.reset()
        assertEquals("\u1000\u1031\u1019", type(e, "\u1000\u1031\u1019"))
        e.reset()
        assertEquals("\u1000\u103C\u1031", type(e, "\u1031\u103C\u1000"))
        e.reset()
        assertEquals("\u1000\u103C\u103D\u1031", type(e, "\u1000\u103D\u1031\u103C"))
        e.reset()
        assertEquals("\u1001\u1031\u102B", type(e, "\u1001\u1031\u102C"))
        e.reset()
        assertEquals("\u1000\u102C", type(e, "\u1000\u102B"))
        e.reset()
        assertEquals("\u1017\u102F\u1012\u1039\u1013\u1031\u102B", type(e, "\u1017\u102F\u1031\u1012\u1039\u1013\u102C"))
        e.reset()
        assertEquals("\u101E\u102D\u1000\u1039\u1001\u102C", type(e, "\u101E\u102D\u1000\u1039\u1001\u102B"))
        e.reset()
        assertEquals("\u101E\u1004\u103A\u1039\u1001\u102B\u101B", type(e, "\u101E\u1004\u103A\u1039\u1001\u102C\u101B"))
        e.reset()
        assertEquals("\u1015\u1039\u1015\u102C", type(e, "\u1015\u1039\u1015\u102C"))
        e.reset()
        assertEquals("\u1015\u1039\u1015\u102B", type(e, "\u1015\u1039\u1015\u102B"))
        e.reset()
        assertEquals("\u100F\u1039\u100D\u102C", type(e, "\u100F\u1039\u100D\u102C"))
        e.reset()
        assertEquals("\u1000\u102D\u102F", type(e, "\u1000\u102F\u102D"))
    }

    @Test
    fun visualFirstAndDoubleTap() {
        val vf = MyanmarInputEngine(MyanmarInputEngine.Config(visualFirstVowelE = true))
        assertEquals("\u1021\u1019\u1031", type(vf, "\u1021\u1031\u1019"))

        val dt = MyanmarInputEngine(MyanmarInputEngine.Config(enableDoubleTapAlternate = true))
        assertNull(dt.process("", '\u1000', 1000L))
        assertEquals(MyanmarInputEngine.EditResult(1, "\u1025"), dt.process("\u1000", '\u1000', 1200L))
        assertNull(dt.process("", '\u1000', 2000L))
        assertNull(dt.process("\u1000", '\u1000', 2600L))
    }

    @Test
    fun inlineCalculator() {
        assertEquals("19", MyanmarInputEngine.evaluateCalculation("12+7=")?.answer)
        assertEquals("\u1041\u1049", MyanmarInputEngine.evaluateCalculation("\u1041\u1042+\u1047=")?.answer)
        assertEquals("14", MyanmarInputEngine.evaluateCalculation("2+3\u00D74=")?.answer)
        assertEquals("\u1042.\u1045", MyanmarInputEngine.evaluateCalculation("\u1041\u1040\u00F7\u1044=")?.answer)
        assertNull(MyanmarInputEngine.evaluateCalculation("10/0="))
        assertNull(MyanmarInputEngine.evaluateCalculation("12="))
    }
}
