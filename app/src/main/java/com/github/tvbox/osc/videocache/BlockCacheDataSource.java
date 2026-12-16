package com.github.tvbox.osc.videocache;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 分块缓存数据源实现：缓存优先，未命中按块回源网络（HTTP Range 206），边接收边写入磁盘。
 * <p>
 * 并发控制：
 * - 同一缓存块使用块级锁，多个连接同时请求同一块时只有一个连接回源，其余等待后直接读盘；
 * - 不同块可并发下载；
 * - 服务器不支持 Range（对 Range 请求返回 200）时自动降级为顺序流模式：从 0 跳过到目标块，
 *   复用同一条连接顺序填充后续块，并缓存已读取的块。
 */
public final class BlockCacheDataSource implements VideoCacheDataSource {

    private final OkHttpClient client;
    private final BlockCacheStorage storage;
    private final VideoCacheConfig config;
    private final VideoCacheStats stats;
    private final int blockSize;

    public BlockCacheDataSource(OkHttpClient client, BlockCacheStorage storage,
                                VideoCacheConfig config, VideoCacheStats stats) {
        this.client = client;
        this.storage = storage;
        this.config = config;
        this.stats = stats;
        this.blockSize = config.getBlockSize();
    }

    public BlockCacheStorage getStorage() {
        return storage;
    }

    public BlockCacheEntry getOrCreateEntry(String url, Map<String, String> headers, String cacheKey,
                                            String contentType) {
        BlockCacheEntry entry = storage.getOrCreate(cacheKey, VideoCacheKey.sanitizeUrl(url), contentType);
        if (contentType != null && !contentType.isEmpty()) {
            entry.setContentType(contentType);
        }
        return entry;
    }

    @Override
    public InputStream open(ReadRequest request) throws IOException {
        BlockCacheEntry entry = getOrCreateEntry(request.url, request.headers, request.cacheKey, null);
        ensureMetadata(entry, request.url, request.headers);
        return new BlockCacheInputStream(this, entry, request);
    }

    @Override
    public long resolveTotalLength(String url, Map<String, String> headers, String cacheKey) throws IOException {
        BlockCacheEntry entry = getOrCreateEntry(url, headers, cacheKey, null);
        return ensureMetadata(entry, url, headers);
    }

    /**
     * 确保条目元数据（总长度、Content-Type、是否支持 Range）可用。
     * 通过一次 Range: bytes=0-0 探测；服务器返回 200 则标记为不支持 Range。
     */
    public long ensureMetadata(BlockCacheEntry entry, String url, Map<String, String> headers) {
        long known = entry.getTotalLength();
        if (known >= 0) {
            return known;
        }
        synchronized (entry) {
            known = entry.getTotalLength();
            if (known >= 0) {
                return known;
            }
            Response response = null;
            Call call = null;
            try {
                Request.Builder rb = new Request.Builder()
                        .url(url)
                        .header("Accept-Encoding", "identity")
                        .header("Range", "bytes=0-0");
                applyHeaders(rb, headers);
                call = client.newCall(rb.build());
                response = call.execute();
                int code = response.code();
                String contentType = response.header("Content-Type");
                if (contentType != null) {
                    entry.setContentType(stripContentTypeParams(contentType));
                }
                String etag = response.header("ETag");
                if (etag != null) {
                    entry.setEtag(etag);
                }
                if (code == 206) {
                    long[] range = parseContentRange(response.header("Content-Range"));
                    if (range != null && range[2] >= 0) {
                        entry.setTotalLength(range[2]);
                        entry.setRangeSupported(true);
                        return range[2];
                    }
                    long contentLength = parseLong(response.header("Content-Length"), -1);
                    if (contentLength > 0) {
                        entry.setTotalLength(contentLength);
                        entry.setRangeSupported(true);
                        return contentLength;
                    }
                } else if (code == 200) {
                    long contentLength = parseLong(response.header("Content-Length"), -1);
                    entry.setRangeSupported(false);
                    if (contentLength >= 0) {
                        entry.setTotalLength(contentLength);
                        return contentLength;
                    }
                } else if (code == 416) {
                    long[] range = parseContentRange(response.header("Content-Range"));
                    if (range != null && range[2] >= 0) {
                        entry.setTotalLength(range[2]);
                        entry.setRangeSupported(true);
                        return range[2];
                    }
                } else {
                    CacheLog.w("cache probe failed key=" + entry.getKey() + " code=" + code, null);
                }
            } catch (Throwable th) {
                CacheLog.w("cache probe error key=" + entry.getKey(), th);
            } finally {
                closeQuietly(response);
            }
        }
        return -1;
    }

    static void applyHeaders(Request.Builder rb, Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return;
        }
        for (Map.Entry<String, String> e : headers.entrySet()) {
            String name = e.getKey();
            String value = e.getValue();
            if (name == null || value == null || name.trim().isEmpty()) {
                continue;
            }
            String lower = name.trim().toLowerCase(Locale.US);
            if ("range".equals(lower) || "if-range".equals(lower) || "host".equals(lower)
                    || "connection".equals(lower) || "accept-encoding".equals(lower)
                    || "content-length".equals(lower)) {
                continue;
            }
            try {
                rb.header(name.trim(), value);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    static void closeQuietly(Response response) {
        if (response == null) {
            return;
        }
        try {
            ResponseBody body = response.body();
            if (body != null) {
                body.close();
            }
        } catch (Throwable ignored) {
        }
        try {
            response.close();
        } catch (Throwable ignored) {
        }
    }

    static long parseLong(String value, long fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** 解析 Content-Range，返回 {start, end, total}；total 未知为 -1，格式错误返回 null。 */
    static long[] parseContentRange(String header) {
        if (header == null) {
            return null;
        }
        String value = header.trim();
        if (!value.toLowerCase(Locale.US).startsWith("bytes ")) {
            return null;
        }
        String spec = value.substring(6).trim();
        int slash = spec.indexOf('/');
        if (slash < 0) {
            return null;
        }
        String rangePart = spec.substring(0, slash).trim();
        String totalPart = spec.substring(slash + 1).trim();
        long total = "*".equals(totalPart) ? -1 : parseLong(totalPart, -1);
        if ("*".equals(rangePart)) {
            return new long[]{-1, -1, total};
        }
        int dash = rangePart.indexOf('-');
        if (dash < 0) {
            return null;
        }
        long start = parseLong(rangePart.substring(0, dash).trim(), -1);
        long end = parseLong(rangePart.substring(dash + 1).trim(), -1);
        if (start < 0 || end < start) {
            return null;
        }
        return new long[]{start, end, total};
    }

    static String stripContentTypeParams(String contentType) {
        if (contentType == null) {
            return null;
        }
        int semi = contentType.indexOf(';');
        return (semi >= 0 ? contentType.substring(0, semi) : contentType).trim();
    }

    public VideoCacheConfig getConfig() {
        return config;
    }

    public OkHttpClient getClient() {
        return client;
    }

    public VideoCacheStats getStats() {
        return stats;
    }

    @Override
    public void close() {
        // OkHttpClient 由 VideoCacheManager 统一管理生命周期
    }

    // ---------------------------------------------------------------------------------------------

    private static final class BlockCacheInputStream extends InputStream {

        private final BlockCacheDataSource owner;
        private final BlockCacheEntry entry;
        private final ReadRequest req;
        private final int blockSize;
        private final OkHttpClient client;
        private final VideoCacheStats stats;
        private final int maxRetries;
        private final int connectTimeoutMs;
        private final int readTimeoutMs;

        private long position;
        private long endExclusive;
        private int lastCountedBlock = -1;
        private volatile boolean closed;

        // 不支持 Range 时的顺序流
        private Response seqResponse;
        private InputStream seqStream;
        private Call seqCall;
        private long seqPos;
        private long seqTotal = -1;

        // 当前 Range 请求，用于 close() 时取消阻塞
        private volatile Call rangeCall;
        private volatile Response rangeResponse;

        BlockCacheInputStream(BlockCacheDataSource owner, BlockCacheEntry entry, ReadRequest req) {
            this.owner = owner;
            this.entry = entry;
            this.req = req;
            this.blockSize = owner.blockSize;
            this.client = owner.client;
            this.stats = owner.stats;
            this.maxRetries = owner.config.getMaxRetries();
            this.connectTimeoutMs = owner.config.getConnectTimeoutMs();
            this.readTimeoutMs = owner.config.getReadTimeoutMs();
            this.position = req.start;
            long total = entry.getTotalLength();
            if (total >= 0) {
                long end = req.length >= 0 ? Math.min(total, req.start + req.length) : total;
                this.endExclusive = Math.max(req.start, end);
            } else {
                this.endExclusive = req.length >= 0 ? req.start + req.length : Long.MAX_VALUE;
            }
            entry.acquireStream();
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n <= 0 ? -1 : (one[0] & 0xFF);
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (closed) {
                throw new IOException("cache stream closed");
            }
            if (b == null) {
                throw new NullPointerException();
            }
            if (off < 0 || len < 0 || off + len > b.length) {
                throw new IndexOutOfBoundsException();
            }
            if (len == 0) {
                return 0;
            }
            if (position >= endExclusive) {
                return -1;
            }
            long total = entry.getTotalLength();
            if (total >= 0 && position >= total) {
                return -1;
            }
            int blockIndex = (int) (position / blockSize);
            int offsetInBlock = (int) (position % blockSize);
            boolean wasCached = entry.isBlockCached(blockIndex);
            if (!wasCached) {
                fetchBlock(blockIndex);
                if (closed) {
                    throw new IOException("cache stream closed");
                }
                total = entry.getTotalLength();
                if (total >= 0 && position >= total) {
                    return -1;
                }
            }
            int blockLen = entry.blockLength(blockIndex);
            if (blockLen <= 0) {
                return -1;
            }
            int maxInBlock = blockLen - offsetInBlock;
            long remaining = endExclusive - position;
            int toRead = (int) Math.min(len, Math.min(maxInBlock, remaining));
            if (toRead <= 0) {
                return -1;
            }
            int n = entry.readBlockBytes(blockIndex, offsetInBlock, b, off, toRead);
            if (n <= 0) {
                // 位图与数据不一致：作废该块并重新拉取一次
                entry.invalidateBlock(blockIndex);
                fetchBlock(blockIndex);
                n = entry.readBlockBytes(blockIndex, offsetInBlock, b, off, toRead);
                if (n <= 0) {
                    throw new IOException("cache read failed key=" + entry.getKey() + " block=" + blockIndex);
                }
                wasCached = false;
            }
            if (lastCountedBlock != blockIndex) {
                lastCountedBlock = blockIndex;
                if (wasCached) {
                    stats.recordHit(entry.blockLength(blockIndex));
                } else {
                    stats.recordMiss();
                }
            }
            if (wasCached) {
                stats.recordCacheBytes(n);
            }
            position += n;
            return n;
        }

        private void fetchBlock(int blockIndex) throws IOException {
            ReentrantLock lock = entry.getBlockLock(blockIndex);
            lock.lock();
            try {
                if (closed) {
                    throw new IOException("cache stream closed");
                }
                if (entry.isBlockCached(blockIndex)) {
                    return;
                }
                long blockStart = (long) blockIndex * blockSize;
                long total = entry.getTotalLength();
                if (total >= 0 && blockStart >= total) {
                    return;
                }
                IOException lastError = null;
                int attempts = maxRetries + 1;
                for (int attempt = 0; attempt < attempts; attempt++) {
                    if (closed) {
                        throw new IOException("cache stream closed");
                    }
                    try {
                        fetchBlockOnce(blockIndex, blockStart);
                        return;
                    } catch (IOException e) {
                        lastError = e;
                        if (closed) {
                            break;
                        }
                        closeSequential();
                        if (attempt < attempts - 1) {
                            CacheLog.w("cache block retry key=" + entry.getKey() + " block=" + blockIndex
                                    + " attempt=" + (attempt + 1), e);
                        }
                    }
                }
                if (lastError != null) {
                    throw lastError;
                }
                throw new IOException("fetch block failed key=" + entry.getKey());
            } finally {
                lock.unlock();
            }
        }

        private void fetchBlockOnce(int blockIndex, long blockStart) throws IOException {
            if (!entry.isRangeSupported()) {
                fetchBlockSequential(blockIndex, blockStart);
                return;
            }
            long total = entry.getTotalLength();
            long wantEndExclusive = total >= 0 ? Math.min(blockStart + blockSize, total) : blockStart + blockSize;
            int want = (int) (wantEndExclusive - blockStart);
            if (want <= 0) {
                return;
            }
            Request.Builder rb = new Request.Builder()
                    .url(req.url)
                    .header("Accept-Encoding", "identity")
                    .header("Range", "bytes=" + blockStart + "-" + (blockStart + want - 1));
            applyHeaders(rb, req.headers);
            Call call = client.newCall(rb.build());
            rangeCall = call;
            Response response = null;
            try {
                response = call.execute();
                rangeResponse = response;
                int code = response.code();
                if (code == 206) {
                    long[] range = parseContentRange(response.header("Content-Range"));
                    if (range == null) {
                        throw new IOException("invalid Content-Range: " + response.header("Content-Range"));
                    }
                    long rangeStart = range[0];
                    long rangeTotal = range[2];
                    String contentType = response.header("Content-Type");
                    if (contentType != null) {
                        entry.setContentType(stripContentTypeParams(contentType));
                    }
                    String etag = response.header("ETag");
                    if (etag != null) {
                        entry.setEtag(etag);
                    }
                    if (rangeTotal >= 0 && entry.getTotalLength() < 0) {
                        entry.setTotalLength(rangeTotal);
                    }
                    total = entry.getTotalLength();
                    long expectedBlockLen = total >= 0 ? entry.blockLength(blockIndex)
                            : Math.min(blockSize, want);
                    if (rangeStart > blockStart) {
                        throw new IOException("unexpected range start " + rangeStart + " > " + blockStart);
                    }
                    ResponseBody body = response.body();
                    if (body == null) {
                        throw new IOException("empty body");
                    }
                    InputStream in = body.byteStream();
                    long skip = blockStart - rangeStart;
                    int received = 0;
                    int target = total >= 0 ? (int) expectedBlockLen : blockSize;
                    byte[] buffer = new byte[64 * 1024];
                    long toSkip = skip;
                    while (toSkip > 0) {
                        int n = in.read(buffer, 0, (int) Math.min(buffer.length, toSkip));
                        if (n < 0) {
                            break;
                        }
                        toSkip -= n;
                        stats.recordNetworkBytes(n);
                    }
                    if (toSkip > 0) {
                        // 服务器返回的范围比请求短，未到达目标块：触发重试
                        throw new IOException("range response ended before block start");
                    }
                    while (received < target) {
                        if (closed) {
                            throw new IOException("cache stream closed");
                        }
                        int n = in.read(buffer, 0, Math.min(buffer.length, target - received));
                        if (n < 0) {
                            break;
                        }
                        if (n == 0) {
                            continue;
                        }
                        entry.writeBlockData(blockIndex, buffer, 0, n, received);
                        received += n;
                        stats.recordNetworkBytes(n);
                    }
                    if (received <= 0) {
                        return;
                    }
                    boolean eof = received < target;
                    if (total < 0) {
                        if (eof) {
                            total = blockStart + received;
                            entry.setTotalLength(total);
                            entry.commitBlock(blockIndex, received, true);
                        } else {
                            entry.commitBlock(blockIndex, received, false);
                        }
                    } else {
                        int expected = entry.blockLength(blockIndex);
                        if (received < expected) {
                            throw new IOException("short block read " + received + "/" + expected);
                        }
                        boolean last = blockStart + expected >= total;
                        entry.commitBlock(blockIndex, expected, last);
                    }
                } else if (code == 200) {
                    // 服务器忽略 Range：降级为顺序流，复用该连接
                    long contentLength = parseLong(response.header("Content-Length"), -1);
                    String contentType = response.header("Content-Type");
                    if (contentType != null) {
                        entry.setContentType(stripContentTypeParams(contentType));
                    }
                    String etag = response.header("ETag");
                    if (etag != null) {
                        entry.setEtag(etag);
                    }
                    entry.setRangeSupported(false);
                    if (contentLength >= 0) {
                        seqTotal = contentLength;
                        if (entry.getTotalLength() < 0) {
                            entry.setTotalLength(contentLength);
                        }
                    }
                    ResponseBody body = response.body();
                    if (body == null) {
                        throw new IOException("empty body");
                    }
                    seqResponse = response;
                    seqStream = body.byteStream();
                    seqCall = call;
                    seqPos = 0;
                    // 该 response 由顺序流接管，不在 finally 中关闭
                    response = null;
                    fetchBlockSequential(blockIndex, blockStart);
                } else if (code == 416) {
                    long[] range = parseContentRange(response.header("Content-Range"));
                    if (range != null && range[2] >= 0 && entry.getTotalLength() < 0) {
                        entry.setTotalLength(range[2]);
                    }
                    long knownTotal = entry.getTotalLength();
                    if (knownTotal >= 0 && blockStart >= knownTotal) {
                        return;
                    }
                    throw new IOException("http 416 for block " + blockIndex);
                } else {
                    throw new IOException("http " + code + " for block " + blockIndex);
                }
            } finally {
                rangeCall = null;
                rangeResponse = null;
                closeQuietly(response);
            }
        }

        private void fetchBlockSequential(int blockIndex, long blockStart) throws IOException {
            if (seqStream != null && seqPos > blockStart) {
                closeSequential();
            }
            if (seqStream == null) {
                Request.Builder rb = new Request.Builder()
                        .url(req.url)
                        .header("Accept-Encoding", "identity");
                applyHeaders(rb, req.headers);
                Call call = client.newCall(rb.build());
                Response response = null;
                try {
                    response = call.execute();
                    int code = response.code();
                    if (code != 200) {
                        throw new IOException("sequential open http " + code);
                    }
                    long contentLength = parseLong(response.header("Content-Length"), -1);
                    String contentType = response.header("Content-Type");
                    if (contentType != null) {
                        entry.setContentType(stripContentTypeParams(contentType));
                    }
                    String etag = response.header("ETag");
                    if (etag != null) {
                        entry.setEtag(etag);
                    }
                    if (contentLength >= 0) {
                        seqTotal = contentLength;
                        if (entry.getTotalLength() < 0) {
                            entry.setTotalLength(contentLength);
                        }
                    }
                    ResponseBody body = response.body();
                    if (body == null) {
                        throw new IOException("empty body");
                    }
                    seqResponse = response;
                    seqStream = body.byteStream();
                    seqCall = call;
                    seqPos = 0;
                    response = null;
                } finally {
                    closeQuietly(response);
                }
            }
            // 跳过到目标块起始位置
            byte[] buffer = new byte[64 * 1024];
            while (seqPos < blockStart) {
                if (closed) {
                    throw new IOException("cache stream closed");
                }
                int want = (int) Math.min(buffer.length, blockStart - seqPos);
                int n = seqStream.read(buffer, 0, want);
                if (n < 0) {
                    if (entry.getTotalLength() < 0) {
                        entry.setTotalLength(seqPos);
                    }
                    closeSequential();
                    return;
                }
                if (n == 0) {
                    continue;
                }
                seqPos += n;
                stats.recordNetworkBytes(n);
            }
            long total = entry.getTotalLength();
            int target = total >= 0 ? entry.blockLength(blockIndex) : blockSize;
            if (target <= 0) {
                return;
            }
            int received = 0;
            while (received < target) {
                if (closed) {
                    throw new IOException("cache stream closed");
                }
                int n = seqStream.read(buffer, 0, Math.min(buffer.length, target - received));
                if (n < 0) {
                    break;
                }
                if (n == 0) {
                    continue;
                }
                entry.writeBlockData(blockIndex, buffer, 0, n, received);
                received += n;
                seqPos += n;
                stats.recordNetworkBytes(n);
            }
            if (received <= 0) {
                closeSequential();
                return;
            }
            if (received < target) {
                // EOF：这是最后一块
                total = blockStart + received;
                entry.setTotalLength(total);
                entry.commitBlock(blockIndex, received, true);
                closeSequential();
            } else {
                boolean last = total >= 0 && blockStart + received >= total;
                entry.commitBlock(blockIndex, received, last);
                if (last) {
                    closeSequential();
                }
            }
        }

        private void closeSequential() {
            Response response = seqResponse;
            seqResponse = null;
            seqStream = null;
            Call call = seqCall;
            seqCall = null;
            if (response != null) {
                closeQuietly(response);
            }
            if (call != null) {
                try {
                    call.cancel();
                } catch (Throwable ignored) {
                }
            }
            seqPos = 0;
        }

        @Override
        public int available() {
            long total = entry.getTotalLength();
            if (total >= 0) {
                return (int) Math.min(Integer.MAX_VALUE, Math.max(0, total - position));
            }
            return 0;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            Call rc = rangeCall;
            if (rc != null) {
                try {
                    rc.cancel();
                } catch (Throwable ignored) {
                }
            }
            Response rr = rangeResponse;
            if (rr != null) {
                closeQuietly(rr);
            }
            closeSequential();
            entry.releaseStream();
        }
    }

    /** 仅用于测试/诊断：返回用于构建 OkHttpClient 的默认超时配置。 */
    public static OkHttpClient buildClient(VideoCacheConfig config) {
        return new OkHttpClient.Builder()
                .connectTimeout(config.getConnectTimeoutMs(), TimeUnit.MILLISECONDS)
                .readTimeout(config.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .writeTimeout(config.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .build();
    }

    static Map<String, String> emptyHeaders() {
        return new LinkedHashMap<>();
    }
}
