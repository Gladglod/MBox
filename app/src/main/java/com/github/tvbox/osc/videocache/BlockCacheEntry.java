package com.github.tvbox.osc.videocache;

import com.google.gson.Gson;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 单个视频的分块磁盘缓存条目。
 * <p>
 * 布局：{@code <root>/<key>/data.bin}（稀疏数据文件，块 i 位于 i * blockSize）、
 * {@code blocks.idx}（每块 1 字节的完成位图）、{@code meta.json}（总长度、内容类型、最后访问时间等）。
 * 数据文件通过 FileChannel 的定位读写实现随机位置读取，位图只有在整块数据完整落盘后才置位，
 * 因此中断/并发写入不会把半块数据当作有效缓存。
 */
public final class BlockCacheEntry {

    private static final Gson GSON = new Gson();
    private static final String FILE_DATA = "data.bin";
    private static final String FILE_BITMAP = "blocks.idx";
    private static final String FILE_META = "meta.json";

    private final String key;
    private final File dir;
    private final int blockSize;
    private final Object metaLock = new Object();
    private final Object bitmapLock = new Object();
    private final Object channelLock = new Object();
    private final ConcurrentHashMap<Integer, ReentrantLock> blockLocks = new ConcurrentHashMap<>();
    private final AtomicInteger activeStreams = new AtomicInteger();

    private CacheEntryMeta meta;
    private byte[] bitmap = new byte[0];
    private RandomAccessFile raf;
    private FileChannel channel;
    private long cachedBytes;
    private long lastPersistedAccess;
    private volatile boolean deleted;
    private volatile boolean closed;

    BlockCacheEntry(String key, File dir, int blockSize) {
        this.key = key;
        this.dir = dir;
        this.blockSize = blockSize;
        loadFromDisk();
    }

    private void loadFromDisk() {
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File metaFile = new File(dir, FILE_META);
        if (metaFile.exists()) {
            try {
                String json = readSmallFile(metaFile);
                CacheEntryMeta loaded = GSON.fromJson(json, CacheEntryMeta.class);
                if (loaded != null && key.equals(loaded.key)) {
                    meta = loaded;
                }
            } catch (Throwable th) {
                CacheLog.w("cache meta read failed key=" + key, th);
            }
        }
        if (meta == null) {
            meta = new CacheEntryMeta();
            meta.key = key;
            meta.createdAt = System.currentTimeMillis();
            meta.lastAccessAt = meta.createdAt;
            meta.blockSize = blockSize;
            meta.rangeSupported = true;
        }
        if (meta.blockSize <= 0) {
            meta.blockSize = blockSize;
        }
        lastPersistedAccess = meta.lastAccessAt;
        File bitmapFile = new File(dir, FILE_BITMAP);
        if (bitmapFile.exists()) {
            try {
                byte[] raw = readAll(bitmapFile);
                if (raw != null && raw.length > 0) {
                    bitmap = raw;
                    for (int i = 0; i < bitmap.length; i++) {
                        bitmap[i] = (byte) (bitmap[i] == 1 ? 1 : 0);
                    }
                }
            } catch (Throwable th) {
                CacheLog.w("cache bitmap read failed key=" + key, th);
                bitmap = new byte[0];
            }
        }
        verifyIntegrity();
    }

    /** 校验位图与数据文件长度是否一致，损坏/不完整的块直接作废。 */
    private void verifyIntegrity() {
        boolean changed = false;
        File dataFile = new File(dir, FILE_DATA);
        long dataLen = dataFile.exists() ? dataFile.length() : 0L;
        synchronized (bitmapLock) {
            if (meta.totalLength < 0) {
                for (int i = 0; i < bitmap.length; i++) {
                    if (bitmap[i] != 0) {
                        bitmap[i] = 0;
                        changed = true;
                    }
                }
            } else {
                int maxBlock = lastBlockIndex();
                for (int i = 0; i < bitmap.length; i++) {
                    if (bitmap[i] == 0) {
                        continue;
                    }
                    if (i > maxBlock) {
                        bitmap[i] = 0;
                        changed = true;
                        continue;
                    }
                    long start = (long) i * blockSize;
                    int len = blockLengthLocked(i);
                    if (len <= 0 || dataLen < start + len) {
                        bitmap[i] = 0;
                        changed = true;
                    }
                }
            }
            recalcCachedBytesLocked();
        }
        if (changed) {
            persistBitmap();
        }
    }

    private void recalcCachedBytesLocked() {
        long total = 0;
        for (int i = 0; i < bitmap.length; i++) {
            if (bitmap[i] == 1) {
                total += blockLengthLocked(i);
            }
        }
        cachedBytes = total;
    }

    private int lastBlockIndex() {
        if (meta.totalLength < 0) {
            return -1;
        }
        if (meta.totalLength == 0) {
            return -1;
        }
        return (int) ((meta.totalLength - 1) / blockSize);
    }

    private int blockLengthLocked(int blockIndex) {
        if (meta.totalLength < 0) {
            return blockSize;
        }
        long start = (long) blockIndex * blockSize;
        if (start >= meta.totalLength) {
            return 0;
        }
        return (int) Math.min(blockSize, meta.totalLength - start);
    }

    public String getKey() {
        return key;
    }

    public File getDir() {
        return dir;
    }

    public int getBlockSize() {
        return blockSize;
    }

    public long getTotalLength() {
        synchronized (metaLock) {
            return meta.totalLength;
        }
    }

    public boolean hasTotalLength() {
        return getTotalLength() >= 0;
    }

    public void setTotalLength(long totalLength) {
        if (totalLength < 0) {
            return;
        }
        boolean changed = false;
        synchronized (metaLock) {
            if (meta.totalLength != totalLength) {
                meta.totalLength = totalLength;
                changed = true;
            }
        }
        if (changed) {
            synchronized (bitmapLock) {
                // 长度变化时重新校验已有块
                int maxBlock = lastBlockIndex();
                for (int i = 0; i < bitmap.length; i++) {
                    if (bitmap[i] == 1 && (i > maxBlock || blockLengthLocked(i) <= 0)) {
                        bitmap[i] = 0;
                    }
                }
                recalcCachedBytesLocked();
            }
            persistBitmap();
            persistMeta();
        }
    }

    public String getContentType() {
        synchronized (metaLock) {
            return meta.contentType;
        }
    }

    public void setContentType(String contentType) {
        if (contentType == null || contentType.isEmpty()) {
            return;
        }
        boolean changed;
        synchronized (metaLock) {
            changed = !contentType.equals(meta.contentType);
            if (changed) {
                meta.contentType = contentType;
            }
        }
        if (changed) {
            persistMeta();
        }
    }

    public String getEtag() {
        synchronized (metaLock) {
            return meta.etag;
        }
    }

    public void setEtag(String etag) {
        if (etag == null || etag.isEmpty()) {
            return;
        }
        boolean changed;
        synchronized (metaLock) {
            changed = !etag.equals(meta.etag);
            if (changed) {
                meta.etag = etag;
            }
        }
        if (changed) {
            persistMeta();
        }
    }

    public boolean isRangeSupported() {
        synchronized (metaLock) {
            return meta.rangeSupported;
        }
    }

    public void setRangeSupported(boolean supported) {
        boolean changed;
        synchronized (metaLock) {
            changed = meta.rangeSupported != supported;
            if (changed) {
                meta.rangeSupported = supported;
            }
        }
        if (changed) {
            persistMeta();
        }
    }

    public long getCreatedAt() {
        synchronized (metaLock) {
            return meta.createdAt;
        }
    }

    public long getLastAccessAt() {
        synchronized (metaLock) {
            return meta.lastAccessAt;
        }
    }

    public void setLastAccessAt(long timestamp) {
        synchronized (metaLock) {
            meta.lastAccessAt = timestamp;
        }
        persistMeta();
    }

    /** 更新最近访问时间（限频持久化，避免每次读取都写磁盘）。 */
    public void touch() {
        long now = System.currentTimeMillis();
        boolean persist;
        synchronized (metaLock) {
            meta.lastAccessAt = now;
            persist = now - lastPersistedAccess > 5000L;
            if (persist) {
                lastPersistedAccess = now;
            }
        }
        if (persist) {
            persistMeta();
        }
    }

    public long getCachedBytes() {
        synchronized (bitmapLock) {
            return cachedBytes;
        }
    }

    public int getCachedBlockCount() {
        synchronized (bitmapLock) {
            int count = 0;
            for (byte b : bitmap) {
                if (b == 1) {
                    count++;
                }
            }
            return count;
        }
    }

    public boolean isBlockCached(int blockIndex) {
        if (blockIndex < 0) {
            return false;
        }
        synchronized (bitmapLock) {
            return blockIndex < bitmap.length && bitmap[blockIndex] == 1;
        }
    }

    public boolean isComplete() {
        synchronized (metaLock) {
            if (meta.totalLength < 0) {
                return false;
            }
            if (meta.totalLength == 0) {
                return true;
            }
        }
        return getCachedBytes() >= getTotalLength();
    }

    /** 返回块 index 的有效数据长度（考虑最后一块的截断）。 */
    public int blockLength(int blockIndex) {
        synchronized (metaLock) {
            return blockLengthLocked(blockIndex);
        }
    }

    /** 某字节区间已缓存的比例（0..1），用于跳过已缓存区间与状态查询。 */
    public double cachedRatio(long start, long length) {
        if (length <= 0) {
            return 1d;
        }
        long total = getTotalLength();
        if (total <= 0) {
            return 0d;
        }
        long end = Math.min(total, start + length);
        if (end <= start) {
            return 1d;
        }
        long cached = 0;
        int firstBlock = (int) (start / blockSize);
        int lastBlock = (int) ((end - 1) / blockSize);
        for (int i = firstBlock; i <= lastBlock; i++) {
            if (!isBlockCached(i)) {
                continue;
            }
            long blockStart = (long) i * blockSize;
            long blockEnd = Math.min(total, blockStart + blockLength(i));
            long overlapStart = Math.max(start, blockStart);
            long overlapEnd = Math.min(end, blockEnd);
            if (overlapEnd > overlapStart) {
                cached += overlapEnd - overlapStart;
            }
        }
        return (double) cached / (double) (end - start);
    }

    public void invalidateBlock(int blockIndex) {
        synchronized (bitmapLock) {
            if (blockIndex >= 0 && blockIndex < bitmap.length && bitmap[blockIndex] == 1) {
                bitmap[blockIndex] = 0;
                recalcCachedBytesLocked();
            } else {
                return;
            }
        }
        persistBitmap();
    }

    private void ensureBitmapSizeLocked(int size) {
        if (bitmap.length >= size) {
            return;
        }
        byte[] next = new byte[size];
        System.arraycopy(bitmap, 0, next, 0, bitmap.length);
        bitmap = next;
    }

    /**
     * 写入块内一段数据（支持边接收边落盘）。
     *
     * @param blockIndex    块序号
     * @param data          数据
     * @param offset        数据起始下标
     * @param length        长度
     * @param offsetInBlock 块内偏移
     */
    public void writeBlockData(int blockIndex, byte[] data, int offset, int length, int offsetInBlock)
            throws IOException {
        if (length <= 0) {
            return;
        }
        FileChannel ch = ensureChannel();
        long position = (long) blockIndex * blockSize + offsetInBlock;
        ByteBuffer buffer = ByteBuffer.wrap(data, offset, length);
        while (buffer.hasRemaining()) {
            int written = ch.write(buffer, position);
            if (written <= 0) {
                throw new IOException("writeBlockData failed key=" + key + " pos=" + position);
            }
            position += written;
        }
    }

    /**
     * 标记块下载完成并持久化位图/元数据。只有整块数据写完后才调用。
     *
     * @param blockIndex  块序号
     * @param validLength 本次写入的有效字节数
     * @param last        是否为流末尾（用于推断总长度）
     * @return true 表示该块已生效
     */
    public boolean commitBlock(int blockIndex, int validLength, boolean last) throws IOException {
        if (deleted || closed) {
            throw new IOException("entry closed key=" + key);
        }
        FileChannel ch = ensureChannel();
        try {
            ch.force(false);
        } catch (IOException ignored) {
            // 部分文件系统不支持 force，忽略
        }
        synchronized (metaLock) {
            synchronized (bitmapLock) {
                if (meta.totalLength < 0 && last) {
                    meta.totalLength = (long) blockIndex * blockSize + validLength;
                }
                if (meta.totalLength >= 0) {
                    int expected = blockLengthLocked(blockIndex);
                    if (expected <= 0) {
                        return false;
                    }
                    if (last && validLength < expected && blockIndex == lastBlockIndex()) {
                        // 数据不完整，不置位
                        return false;
                    }
                    if (validLength > expected) {
                        validLength = expected;
                    }
                    if (!last && validLength < blockSize && blockIndex < lastBlockIndex()) {
                        return false;
                    }
                } else if (validLength <= 0) {
                    return false;
                }
                ensureBitmapSizeLocked(blockIndex + 1);
                if (bitmap[blockIndex] != 1) {
                    bitmap[blockIndex] = 1;
                    recalcCachedBytesLocked();
                }
                meta.lastAccessAt = System.currentTimeMillis();
                lastPersistedAccess = meta.lastAccessAt;
            }
        }
        persistBitmap();
        persistMeta();
        return true;
    }

    /** 按块读取已缓存数据；返回实际读取字节数，块未缓存或损坏返回 -1。 */
    public int readBlockBytes(int blockIndex, int offsetInBlock, byte[] dst, int dstOff, int len)
            throws IOException {
        if (len <= 0 || !isBlockCached(blockIndex)) {
            return -1;
        }
        int blockLen = blockLength(blockIndex);
        if (blockLen <= 0 || offsetInBlock >= blockLen) {
            return -1;
        }
        int toRead = Math.min(len, blockLen - offsetInBlock);
        FileChannel ch = ensureChannel();
        long position = (long) blockIndex * blockSize + offsetInBlock;
        ByteBuffer buffer = ByteBuffer.wrap(dst, dstOff, toRead);
        int totalRead = 0;
        while (buffer.hasRemaining()) {
            int n = ch.read(buffer, position);
            if (n < 0) {
                break;
            }
            if (n == 0) {
                break;
            }
            position += n;
            totalRead += n;
        }
        return totalRead > 0 ? totalRead : -1;
    }

    public ReentrantLock getBlockLock(int blockIndex) {
        Integer boxed = blockIndex;
        ReentrantLock lock = blockLocks.get(boxed);
        if (lock == null) {
            ReentrantLock created = new ReentrantLock();
            ReentrantLock existing = blockLocks.putIfAbsent(boxed, created);
            lock = existing != null ? existing : created;
        }
        return lock;
    }

    public void acquireStream() {
        activeStreams.incrementAndGet();
        touch();
    }

    public void releaseStream() {
        int remaining = activeStreams.decrementAndGet();
        if (remaining <= 0) {
            closeChannelQuietly();
        }
    }

    public boolean isActive() {
        return activeStreams.get() > 0;
    }

    private FileChannel ensureChannel() throws IOException {
        synchronized (channelLock) {
            if (deleted) {
                throw new IOException("entry deleted key=" + key);
            }
            if (channel == null || !channel.isOpen()) {
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new IOException("cannot create cache dir " + dir);
                }
                raf = new RandomAccessFile(new File(dir, FILE_DATA), "rw");
                channel = raf.getChannel();
            }
            return channel;
        }
    }

    private void closeChannelQuietly() {
        synchronized (channelLock) {
            try {
                if (channel != null) {
                    channel.close();
                }
            } catch (IOException ignored) {
            }
            try {
                if (raf != null) {
                    raf.close();
                }
            } catch (IOException ignored) {
            }
            channel = null;
            raf = null;
        }
    }

    public void flush() {
        persistMeta();
        persistBitmap();
        synchronized (channelLock) {
            if (channel != null && channel.isOpen()) {
                try {
                    channel.force(false);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private void persistMeta() {
        if (deleted) {
            return;
        }
        String json;
        synchronized (metaLock) {
            meta.blockSize = blockSize;
            json = GSON.toJson(meta);
        }
        writeAtomic(new File(dir, FILE_META), json.getBytes());
    }

    private void persistBitmap() {
        if (deleted) {
            return;
        }
        byte[] copy;
        synchronized (bitmapLock) {
            copy = new byte[bitmap.length];
            System.arraycopy(bitmap, 0, copy, 0, bitmap.length);
        }
        writeAtomic(new File(dir, FILE_BITMAP), copy);
    }

    private void writeAtomic(File target, byte[] data) {
        if (!dir.exists() && !dir.mkdirs()) {
            return;
        }
        File tmp = new File(dir, target.getName() + ".tmp");
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(tmp);
            fos.write(data);
            fos.flush();
            try {
                fos.getFD().sync();
            } catch (IOException ignored) {
            }
            fos.close();
            fos = null;
            if (!tmp.renameTo(target)) {
                if (target.exists()) {
                    target.delete();
                }
                if (!tmp.renameTo(target)) {
                    CacheLog.w("cache index rename failed key=" + key + " file=" + target.getName(), null);
                }
            }
        } catch (IOException e) {
            CacheLog.w("cache index write failed key=" + key + " file=" + target.getName(), e);
            if (tmp.exists()) {
                tmp.delete();
            }
        } finally {
            if (fos != null) {
                try {
                    fos.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public void close() {
        closed = true;
        flush();
        closeChannelQuietly();
    }

    void delete() {
        deleted = true;
        closed = true;
        closeChannelQuietly();
        deleteRecursively(dir);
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

    private static String readSmallFile(File file) throws IOException {
        byte[] bytes = readAll(file);
        return bytes == null ? null : new String(bytes, "UTF-8");
    }

    private static byte[] readAll(File file) throws IOException {
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
            }
        }
    }
}
