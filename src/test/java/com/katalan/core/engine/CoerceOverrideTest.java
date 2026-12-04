package com.katalan.core.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * -g_ overrides must not turn IDs into numbers: order #3536 failed with
 * "No signature of method: WebUiBuiltInKeywords.setText() ... (TestObject, Integer)"
 * because user_approval="9997751" was auto-converted to Integer.
 */
class CoerceOverrideTest {

    @Test
    void undeclaredNumericLookingValueStaysString() {
        Object v = GlobalVariableLoader.coerceOverride("9997751", null);
        assertInstanceOf(String.class, v);
        assertEquals("9997751", v);
    }

    @Test
    void declaredStringStaysStringEvenIfNumeric() {
        assertEquals("9997005", GlobalVariableLoader.coerceOverride("9997005", "9997751"));
    }

    @Test
    void declaredIntegerIsParsed() {
        assertEquals(0, GlobalVariableLoader.coerceOverride("0", 5));
        assertEquals(20, GlobalVariableLoader.coerceOverride(" 20 ", 5));
    }

    @Test
    void declaredLongAndDecimalAreParsed() {
        assertEquals(7L, GlobalVariableLoader.coerceOverride("7", 1L));
        assertEquals(1.5d, GlobalVariableLoader.coerceOverride("1.5", 0.0d));
    }

    @Test
    void declaredBooleanIsParsed() {
        assertEquals(Boolean.TRUE, GlobalVariableLoader.coerceOverride("true", false));
        assertEquals(Boolean.FALSE, GlobalVariableLoader.coerceOverride("FALSE", true));
    }

    @Test
    void valueThatDoesNotFitDeclaredTypeStaysString() {
        assertEquals("abc", GlobalVariableLoader.coerceOverride("abc", 5));
        assertEquals("yes", GlobalVariableLoader.coerceOverride("yes", true));
    }

    @Test
    void nullRawIsNull() {
        assertNull(GlobalVariableLoader.coerceOverride(null, 5));
    }
}
