package com.github.tvbox.osc.videocache;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class HttpRangeTest {

    @Test
    public void parsesNormalRanges() {
        HttpRange.Range r = HttpRange.resolve("bytes=0-99", 1000);
        assertNotNull(r);
        assertFalse(r.unsatisfiable);
        assertEquals(0, r.start);
        assertEquals(99, r.end);
        assertEquals(100, r.length());
    }

    @Test
    public void parsesOpenEndedAndSuffixRanges() {
        HttpRange.Range open = HttpRange.resolve("bytes=500-", 1000);
        assertEquals(500, open.start);
        assertEquals(999, open.end);

        HttpRange.Range suffix = HttpRange.resolve("bytes=-100", 1000);
        assertEquals(900, suffix.start);
        assertEquals(999, suffix.end);

        HttpRange.Range bigSuffix = HttpRange.resolve("bytes=-5000", 1000);
        assertEquals(0, bigSuffix.start);
        assertEquals(999, bigSuffix.end);
    }

    @Test
    public void clampsEndAndDetectsUnsatisfiable() {
        HttpRange.Range clamped = HttpRange.resolve("bytes=900-5000", 1000);
        assertEquals(900, clamped.start);
        assertEquals(999, clamped.end);

        HttpRange.Range beyond = HttpRange.resolve("bytes=1000-", 1000);
        assertNotNull(beyond);
        assertTrue(beyond.unsatisfiable);

        HttpRange.Range beyond2 = HttpRange.resolve("bytes=2000-3000", 1000);
        assertTrue(beyond2.unsatisfiable);

        HttpRange.Range zeroSuffix = HttpRange.resolve("bytes=-0", 1000);
        assertTrue(zeroSuffix.unsatisfiable);
    }

    @Test
    public void ignoresInvalidOrMultiRange() {
        assertNull(HttpRange.resolve(null, 1000));
        assertNull(HttpRange.resolve("items=0-1", 1000));
        assertNull(HttpRange.resolve("bytes=abc-def", 1000));
        assertNull(HttpRange.resolve("bytes=500-100", 1000));

        HttpRange.Range multi = HttpRange.resolve("bytes=0-9, 20-29", 1000);
        assertNotNull(multi);
        assertEquals(0, multi.start);
        assertEquals(9, multi.end);
    }

    @Test
    public void formatsHeaders() {
        assertEquals("bytes 0-99/1000", HttpRange.contentRange(0, 99, 1000));
        assertEquals("bytes */1000", HttpRange.unsatisfiableContentRange(1000));
    }
}
