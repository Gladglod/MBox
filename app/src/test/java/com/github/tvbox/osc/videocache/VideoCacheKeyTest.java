package com.github.tvbox.osc.videocache;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class VideoCacheKeyTest {

    @Test
    public void sameUrlAndHeadersProduceSameKey() {
        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Bearer abc");
        headers.put("User-Agent", "ua");
        String k1 = VideoCacheKey.generate("https://example.com/video.mp4?id=1", headers);
        String k2 = VideoCacheKey.generate("https://example.com/video.mp4?id=1", new HashMap<>(headers));
        assertEquals(k1, k2);
        assertEquals(64, k1.length());
    }

    @Test
    public void urlQueryVersionAndAuthAffectKey() {
        String base = VideoCacheKey.generate("https://example.com/video.mp4?id=1", null);
        String queryChanged = VideoCacheKey.generate("https://example.com/video.mp4?id=2", null);
        String versionChanged = VideoCacheKey.generate("https://example.com/video.mp4?id=1", null, "v2");
        Map<String, String> h1 = new HashMap<>();
        h1.put("Authorization", "Bearer tokenA");
        Map<String, String> h2 = new HashMap<>();
        h2.put("Authorization", "Bearer tokenB");
        String authA = VideoCacheKey.generate("https://example.com/video.mp4?id=1", h1);
        String authB = VideoCacheKey.generate("https://example.com/video.mp4?id=1", h2);

        assertNotEquals(base, queryChanged);
        assertNotEquals(base, versionChanged);
        assertNotEquals(authA, authB);
        assertNotEquals(base, authA);
    }

    @Test
    public void rangeHeaderDoesNotAffectKey() {
        Map<String, String> h1 = new HashMap<>();
        h1.put("Range", "bytes=0-99");
        Map<String, String> h2 = new HashMap<>();
        h2.put("Range", "bytes=100-199");
        assertEquals(VideoCacheKey.generate("https://example.com/a.mp4", h1),
                VideoCacheKey.generate("https://example.com/a.mp4", h2));
    }

    @Test
    public void sanitizeUrlRemovesSensitiveParts() {
        String sanitized = VideoCacheKey.sanitizeUrl(
                "https://user:pass@cdn.example.com:8443/path/video.mp4?token=secret123#frag");
        assertFalse(sanitized.contains("secret123"));
        assertFalse(sanitized.contains("pass"));
        assertFalse(sanitized.contains("token"));
        assertTrue(sanitized.startsWith("https://cdn.example.com:8443/path/video.mp4"));
    }
}
