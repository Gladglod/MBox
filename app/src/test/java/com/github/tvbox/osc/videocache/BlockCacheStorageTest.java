package com.github.tvbox.osc.videocache;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.Arrays;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class BlockCacheStorageTest {

    private File root;
    private byte[] data;

    @Before
    public void setUp() {
        root = new File(System.getProperty("java.io.tmpdir"), "vcache-storage-" + System.nanoTime());
        assertTrue(root.mkdirs());
        data = new byte[4096];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) ((i * 31 + i / 251) & 0xFF);
        }
    }

    @After
    public void tearDown() {
        deleteRecursively(root);
    }

    private void fillEntry(BlockCacheStorage storage, String key, int size) throws Exception {
        BlockCacheEntry entry = storage.getOrCreate(key, "http://example.com/" + key + ".mp4", "video/mp4");
        entry.setTotalLength(size);
        int blockSize = entry.getBlockSize();
        int blocks = (size + blockSize - 1) / blockSize;
        for (int i = 0; i < blocks; i++) {
            int start = i * blockSize;
            int len = Math.min(blockSize, size - start);
            entry.writeBlockData(i, data, start, len, 0);
            assertTrue(entry.commitBlock(i, len, i == blocks - 1));
        }
    }

    @Test
    public void writesReadsAndRecoversAfterRestart() throws Exception {
        BlockCacheStorage storage = new BlockCacheStorage(root, 1024);
        fillEntry(storage, "keyA", 4096);
        BlockCacheEntry entry = storage.getEntry("keyA");
        assertNotNull(entry);
        assertEquals(4096, entry.getTotalLength());
        assertEquals(4096, entry.getCachedBytes());
        assertTrue(entry.isComplete());
        assertEquals(4, entry.getCachedBlockCount());

        byte[] buf = new byte[100];
        int n = entry.readBlockBytes(2, 10, buf, 0, 100);
        assertEquals(100, n);
        assertArrayEquals(Arrays.copyOfRange(data, 2 * 1024 + 10, 2 * 1024 + 110), buf);
        entry.releaseStream();

        // 模拟应用重启：重新扫描目录恢复索引
        BlockCacheStorage reopened = new BlockCacheStorage(root, 1024);
        BlockCacheEntry restored = reopened.getEntry("keyA");
        assertNotNull(restored);
        assertEquals(4096, restored.getCachedBytes());
        assertTrue(restored.isComplete());
        byte[] buf2 = new byte[64];
        assertEquals(64, restored.readBlockBytes(3, 0, buf2, 0, 64));
        assertArrayEquals(Arrays.copyOfRange(data, 3 * 1024, 3 * 1024 + 64), buf2);
    }

    @Test
    public void integrityCheckDiscardsTruncatedBlocks() throws Exception {
        BlockCacheStorage storage = new BlockCacheStorage(root, 1024);
        fillEntry(storage, "keyB", 4096);
        File dataFile = new File(storage.getEntry("keyB").getDir(), "data.bin");
        try (RandomAccessFile raf = new RandomAccessFile(dataFile, "rw")) {
            raf.setLength(2500);
        }
        BlockCacheStorage reopened = new BlockCacheStorage(root, 1024);
        BlockCacheEntry entry = reopened.getEntry("keyB");
        assertNotNull(entry);
        assertTrue(entry.isBlockCached(0));
        assertTrue(entry.isBlockCached(1));
        assertFalse(entry.isBlockCached(2));
        assertFalse(entry.isBlockCached(3));
        assertEquals(2048, entry.getCachedBytes());
        assertFalse(entry.isComplete());
    }

    @Test
    public void evictsLeastRecentlyUsedWhenOverCapacity() throws Exception {
        BlockCacheStorage storage = new BlockCacheStorage(root, 1024);
        fillEntry(storage, "a", 2048);
        fillEntry(storage, "b", 2048);
        fillEntry(storage, "c", 2048);
        storage.getEntry("a").setLastAccessAt(1000);
        storage.getEntry("b").setLastAccessAt(2000);
        storage.getEntry("c").setLastAccessAt(3000);
        assertEquals(6144, storage.getTotalSize());

        long freed = storage.evictToFit(4096);
        assertEquals(2048, freed);
        assertNull(storage.getEntry("a"));
        assertNotNull(storage.getEntry("b"));
        assertNotNull(storage.getEntry("c"));
        assertEquals(4096, storage.getTotalSize());
    }

    @Test
    public void activeEntryIsNotEvicted() throws Exception {
        BlockCacheStorage storage = new BlockCacheStorage(root, 1024);
        fillEntry(storage, "active", 2048);
        fillEntry(storage, "idle", 2048);
        BlockCacheEntry active = storage.getEntry("active");
        active.acquireStream();
        active.setLastAccessAt(1);
        storage.getEntry("idle").setLastAccessAt(2);
        storage.evictToFit(2048);
        assertNotNull(storage.getEntry("active"));
        assertNull(storage.getEntry("idle"));
        active.releaseStream();
        storage.evictToFit(0);
        assertNull(storage.getEntry("active"));
    }

    @Test
    public void cleansExpiredEntries() throws Exception {
        BlockCacheStorage storage = new BlockCacheStorage(root, 1024);
        fillEntry(storage, "old", 1024);
        fillEntry(storage, "fresh", 1024);
        storage.getEntry("old").setLastAccessAt(1000);
        storage.getEntry("fresh").setLastAccessAt(9000);
        long freed = storage.cleanExpired(5000, 10000);
        assertEquals(1024, freed);
        assertNull(storage.getEntry("old"));
        assertNotNull(storage.getEntry("fresh"));
    }

    @Test
    public void clearAllRemovesEverything() throws Exception {
        BlockCacheStorage storage = new BlockCacheStorage(root, 1024);
        fillEntry(storage, "x", 1024);
        fillEntry(storage, "y", 1024);
        assertEquals(2048, storage.getTotalSize());
        storage.clearAll();
        assertEquals(0, storage.getTotalSize());
        assertEquals(0, storage.getEntryCount());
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
