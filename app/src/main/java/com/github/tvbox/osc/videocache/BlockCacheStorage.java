package com.github.tvbox.osc.videocache;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 磁盘分块缓存存储：管理所有 {@link BlockCacheEntry}，负责目录扫描恢复、LRU 淘汰与过期清理。
 */
public final class BlockCacheStorage {

    private final File rootDir;
    private final int blockSize;
    private final Map<String, BlockCacheEntry> entries = new HashMap<>();

    public BlockCacheStorage(File rootDir, int blockSize) {
        this.rootDir = rootDir;
        this.blockSize = blockSize;
        if (!rootDir.exists()) {
            rootDir.mkdirs();
        }
        scan();
    }

    /** 启动时扫描缓存目录，恢复已有索引并校验完整性。 */
    public void scan() {
        synchronized (entries) {
            entries.clear();
            File[] dirs = rootDir.listFiles();
            if (dirs == null) {
                return;
            }
            for (File dir : dirs) {
                if (dir == null || !dir.isDirectory()) {
                    continue;
                }
                String key = dir.getName();
                if (key.endsWith(".tmp")) {
                    deleteRecursively(dir);
                    continue;
                }
                try {
                    BlockCacheEntry entry = new BlockCacheEntry(key, dir, blockSize);
                    entries.put(key, entry);
                } catch (Throwable th) {
                    CacheLog.w("cache entry load failed key=" + key, th);
                    deleteRecursively(dir);
                }
            }
        }
    }

    public BlockCacheEntry getOrCreate(String key, String urlHint, String contentType) {
        if (key == null || key.isEmpty()) {
            throw new IllegalArgumentException("cache key empty");
        }
        BlockCacheEntry entry;
        boolean created = false;
        synchronized (entries) {
            entry = entries.get(key);
            if (entry == null) {
                File dir = new File(rootDir, key);
                entry = new BlockCacheEntry(key, dir, blockSize);
                entries.put(key, entry);
                created = true;
            }
        }
        if (created) {
            CacheLog.i("cache entry create key=" + key + " url=" + VideoCacheKey.sanitizeUrl(urlHint));
        }
        if (contentType != null && !contentType.isEmpty()) {
            entry.setContentType(contentType);
        }
        return entry;
    }

    public BlockCacheEntry getEntry(String key) {
        if (key == null) {
            return null;
        }
        synchronized (entries) {
            return entries.get(key);
        }
    }

    public List<BlockCacheEntry> snapshotEntries() {
        synchronized (entries) {
            return new ArrayList<>(entries.values());
        }
    }

    public int getEntryCount() {
        synchronized (entries) {
            return entries.size();
        }
    }

    public long getTotalSize() {
        long total = 0;
        for (BlockCacheEntry entry : snapshotEntries()) {
            total += entry.getCachedBytes();
        }
        return total;
    }

    public boolean removeEntry(String key) {
        BlockCacheEntry entry;
        synchronized (entries) {
            entry = entries.remove(key);
        }
        if (entry == null) {
            return false;
        }
        entry.delete();
        return true;
    }

    public long clearAll() {
        List<BlockCacheEntry> all = snapshotEntries();
        long freed = 0;
        synchronized (entries) {
            entries.clear();
        }
        for (BlockCacheEntry entry : all) {
            freed += entry.getCachedBytes();
            entry.delete();
        }
        File[] remaining = rootDir.listFiles();
        if (remaining != null) {
            for (File file : remaining) {
                deleteRecursively(file);
            }
        }
        return freed;
    }

    /** 清理超过有效期的条目（正在播放/读取的条目跳过，下次再清理）。 */
    public long cleanExpired(long ttlMs, long nowMs) {
        if (ttlMs <= 0) {
            return 0;
        }
        long threshold = nowMs - ttlMs;
        long freed = 0;
        List<BlockCacheEntry> candidates = new ArrayList<>();
        for (BlockCacheEntry entry : snapshotEntries()) {
            if (entry.getLastAccessAt() < threshold && !entry.isActive()) {
                candidates.add(entry);
            }
        }
        for (BlockCacheEntry entry : candidates) {
            freed += entry.getCachedBytes();
            if (removeEntry(entry.getKey())) {
                CacheLog.i("cache expired key=" + entry.getKey());
            }
        }
        return freed;
    }

    /** 按 LRU 淘汰最久未使用的条目，直到总占用 <= maxBytes。 */
    public long evictToFit(long maxBytes) {
        long total = getTotalSize();
        if (total <= maxBytes) {
            return 0;
        }
        List<BlockCacheEntry> list = snapshotEntries();
        Collections.sort(list, new Comparator<BlockCacheEntry>() {
            @Override
            public int compare(BlockCacheEntry a, BlockCacheEntry b) {
                long la = a.getLastAccessAt();
                long lb = b.getLastAccessAt();
                if (la < lb) {
                    return -1;
                }
                if (la > lb) {
                    return 1;
                }
                return a.getKey().compareTo(b.getKey());
            }
        });
        long freed = 0;
        for (BlockCacheEntry entry : list) {
            if (total <= maxBytes) {
                break;
            }
            if (entry.isActive()) {
                continue;
            }
            long bytes = entry.getCachedBytes();
            if (removeEntry(entry.getKey())) {
                total -= bytes;
                freed += bytes;
                CacheLog.i("cache evict lru key=" + entry.getKey() + " bytes=" + bytes);
            }
        }
        return freed;
    }

    public void flushAll() {
        for (BlockCacheEntry entry : snapshotEntries()) {
            entry.flush();
        }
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
