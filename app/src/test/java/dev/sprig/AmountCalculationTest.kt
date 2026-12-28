package dev.sprig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountCalculationTest {
    private fun enter(keys: String) = keys.fold("", ::appendAmountKey)

    @Test fun multiplicationAndDivisionTakePrecedence() {
        assertEquals(1400L, calculateAmount("2+3×4").paise)
        assertEquals(950L, calculateAmount("10−6÷2+2.5").paise)
        assertEquals(200L, calculateAmount("12÷3÷2").paise)
        assertEquals(150L, calculateAmount("3−2+0.5").paise)
    }

    @Test fun calculationsRoundOnlyOnceToPaise() {
        assertEquals(30L, calculateAmount("0.1+0.2").paise)
        assertEquals(10000L, calculateAmount("100÷3×3").paise)
        assertEquals(3333L, calculateAmount("100÷3").paise)
        assertEquals(1L, calculateAmount("0.01÷2").paise)
        assertEquals(1L, calculateAmount("0.01÷3+0.01÷6").paise)
    }

    @Test fun keypadHandlesDecimalsLeadingZerosAndOperatorChanges() {
        assertEquals("0.05+0.9", enter(".05+.9"))
        assertEquals("1.23", enter("0001.2.34"))
        assertEquals("5×2", enter("+5+÷×2"))
        assertEquals("9999999999.99", enter("99999999999.999"))
    }

    @Test fun invalidAmountsCannotBeApplied() {
        for (input in listOf("", "0", "2−3", "5÷0", "1+", "2×÷2", "9999999999.99+0.01", "9".repeat(101))) {
            assertFalse(input, calculateAmount(input).canApply)
        }
        assertTrue(calculateAmount("9999999999.99").canApply)
        assertTrue(calculateAmount("5÷0.5").canApply)
    }
}
