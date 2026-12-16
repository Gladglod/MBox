package com.github.tvbox.osc.videocache;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class VideoCacheEvictorTest {

    private File root;
    private byte[] data;

    @Before
    public void setUp() {
        root = new File(System.getProperty("java.io.tmpdir"), "vcache-evictor-" + System.nanoTime());
        assertTrue(root.mkdirs());
        data = new byte[1024];
    }

    @After
    public void tearDown() {
        deleteRecursively(root);
    }

    private void put(BlockCacheStorage storage, String key, long accessAt) throws Exception {
        BlockCacheEntry entry = storage.getOrCreate(key, "http://example.com/" + key, "video/mp4");
        entry.setTotalLength(1024);
        entry.writeBlockData(0, data, 0, 1024, 0);
        assertTrue(entry.commitBlock(0, 1024, true));
        entry.setLastAccessAt(accessAt);
    }

    @Test
    public void evictorEnforcesSharedBudgetWithExoCache() throws Exception {
        VideoCacheConfig config = VideoCacheConfig.builder(root)
                .blockSize(1024)
                .maxCacheBytes(4 * 1024)
                .cacheTtlMs(0)
                .build();
        BlockCacheStorage storage = new BlockCacheStorage(new File(root, "ijk"), 1024);
        put(storage, "a", 1000);
        put(storage, "b", 2000);
        put(storage, "c", 3000);
        assertEquals(3 * 1024, storage.getTotalSize());

        final long[] exoSize = {3 * 1024};
        VideoCacheStats stats = new VideoCacheStats();
        VideoCacheEvictor evictor = new VideoCacheEvictor(storage, config, stats,
                new VideoCacheEvictor.ExoSizeProvider() {
                    @Override
                    public long getExoCacheSize() {
                        return exoSize[0];
                    }
                });
        // Ijk 预算 = 4KB - 3KB = 1KB，淘汰最久未使用的 a、b
        long freed = evictor.evictNow();
        assertEquals(2 * 1024, freed);
        assertNull(storage.getEntry("a"));
        assertNull(storage.getEntry("b"));
        assertNotNull(storage.getEntry("c"));
        assertEquals(1024, storage.getTotalSize());
        assertEquals(2048, stats.getEvictedBytes());

        // Exo 释放后，不再需要淘汰 Ijk 条目
        exoSize[0] = 0;
        assertEquals(0, evictor.evictNow());
        assertNotNull(storage.getEntry("c"));
    }

    @Test
    public void evictorCleansExpiredEntriesBeforeLru() throws Exception {
        VideoCacheConfig config = VideoCacheConfig.builder(root)
                .blockSize(1024)
                .maxCacheBytes(1024 * 1024)
                .cacheTtlMs(5000)
                .build();
        BlockCacheStorage storage = new BlockCacheStorage(new File(root, "ijk"), 1024);
        put(storage, "expired", 1000);
        put(storage, "fresh", System.currentTimeMillis());
        VideoCacheStats stats = new VideoCacheStats();
        VideoCacheEvictor evictor = new VideoCacheEvictor(storage, config, stats, null);
        long freed = evictor.evictNow();
        assertEquals(1024, freed);
        assertNull(storage.getEntry("expired"));
        assertNotNull(storage.getEntry("fresh"));
        assertEquals(1024, stats.getEvictedBytes());
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        file.delete();
    }
}
