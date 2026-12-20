package com.hotel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hotel.util.Json;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {
    @Test
    @SuppressWarnings("unchecked")
    void parsesNestedStructures() {
        Map<String, Object> m = (Map<String, Object>) Json.parse(
                "{\"a\": 1, \"b\": [true, null, \"x\"], \"c\": {\"d\": 2.5}, \"e\": -7}");
        assertEquals(1L, m.get("a"));
        assertEquals(-7L, m.get("e"));
        List<Object> b = (List<Object>) m.get("b");
        assertEquals(Boolean.TRUE, b.get(0));
        assertNull(b.get(1));
        assertEquals("x", b.get(2));
        assertEquals(2.5, ((Map<String, Object>) m.get("c")).get("d"));
    }

    @Test
    void roundTripsEscapesAndUnicode() {
        String text = "line1\nline2 \"quoted\" back\\slash tab\t \u20B9 caf\u00E9";
        String json = Json.stringify(Json.obj("t", text));
        assertEquals(text, ((Map<?, ?>) Json.parse(json)).get("t"));
    }

    @Test
    void writesWholeDoublesAsIntegers() {
        assertEquals("{\"n\":5}", Json.stringify(Json.obj("n", 5.0)));
        assertEquals("{\"n\":5.5}", Json.stringify(Json.obj("n", 5.5)));
    }

    @Test
    void rejectsMalformedInput() {
        for (String s : new String[] {"{", "[1,", "{\"a\" 1}", "tru", "{\"a\":1} extra", "\"open"}) {
            assertThrows(IllegalArgumentException.class, () -> Json.parse(s));
        }
        assertTrue(Json.parse("  [ ]  ") instanceof List);
    }
}
