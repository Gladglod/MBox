package com.github.tvbox.osc.music.qr;

import com.github.tvbox.osc.music.MusicTrack;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * 歌单二维码清单编解码（纯 Java，无 Android 依赖）。
 *
 * <p>外层字符串帧（全部落在 QR ALPHANUMERIC 字符集内，保证 Base45 走高效模式）：</p>
 * <pre>{@code MZ1-<batch6>-<seq>OF<total>:<Base45 分片>. }</pre>
 * <ul>
 *     <li>固定前缀 MZ1 与结尾哨兵 '.' 都不含空格，防止扫码器 trim 掉 Base45 首尾空格字符；</li>
 *     <li>头部全大写/数字/符号，避免小写触发 ZXing 整段退回 BYTE 模式；</li>
 *     <li>分片只按字符串长度切分 Base45，解码端拼回完整 Base45 后再统一解码，切点无需 3 字符对齐。</li>
 * </ul>
 *
 * <p>二进制信封（Base45 解码后）：magic 'M','Z' + version(1) + flags(bit0=是否 zlib 压缩, bit1=是否为歌单引用) + payload。</p>
 * <p>未压缩流 = body + CRC32(body, 4B 大端)。</p>
 * <p>曲目清单 body（bit1=0）= varint(段数) + 连续同平台段列表。
 * 每段 = varint(平台码) + varint(编码类型) + varint(条数) + ID 序列：
 * 类型 0 = 无符号正整数 varint（仅限无前导零规范十进制串）；类型 1 = 32 位 hex 解成的 16 字节；类型 2 = varint 长度 + UTF-8。</p>
 * <p>歌单引用 body（bit1=1）= varint(平台码) + varint(编码类型) + 单条 ID + varint 长度 + UTF-8 歌单名
 * + varint 长度 + UTF-8 作者 + varint 长度 + UTF-8 封面 URL + varint 曲目数 + varint 播放量
 * + varint 长度 + UTF-8 原始平台歌单链接。</p>
 */
public final class MusicQrCodec {
    /**
     * 协议层安全上限（仅用于解码时防御损坏/恶意载荷无限扩张，编码端不再按 500 首截断）。
     * 编码端实际容量由分片上限 {@link #MAX_SHARDS} 与单帧容量决定，超出时自动保留能容纳的最大前缀并标记 truncated。
     */
    public static final int MAX_TRACKS = 20000;
    public static final int MAX_SHARDS = 64;
    /** 单片 Base45 目标长度：让分片落在 V25 附近，截图缩放后也能轻松识别 */
    public static final int TARGET_SHARD_CHARS = 2000;

    private static final byte MAGIC_0 = 0x4D; // 'M'
    private static final byte MAGIC_1 = 0x5A; // 'Z'
    private static final byte FORMAT_VERSION = 1;
    private static final int FLAG_COMPRESSED = 0x01;
    private static final int FLAG_PLAYLIST_REF = 0x02;

    private static final String FRAME_PREFIX = "MZ1-";
    private static final int MAX_UNCOMPRESSED_BYTES = 512 * 1024;
    private static final int MAX_COMPRESSED_BYTES = 256 * 1024;
    private static final int MAX_ID_UTF8_BYTES = 512;

    public static final String[] PLATFORMS = {"kg", "kw", "tx", "wy", "mg"};

    private static final String B45_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:";
    private static final char[] B45_CHARS = B45_ALPHABET.toCharArray();
    private static final int[] B45_VALUES = new int[128];
    private static final char[] BATCH_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray();
    private static final Random RANDOM = new Random();

    static {
        for (int i = 0; i < B45_VALUES.length; i++) B45_VALUES[i] = -1;
        for (int i = 0; i < B45_CHARS.length; i++) {
            B45_VALUES[B45_CHARS[i]] = i;
        }
    }

    private MusicQrCodec() {
    }

    /** 编码结果：二维码字符串列表与截断信息 */
    public static final class EncodeResult {
        public final List<String> frames;
        /** 过滤并去重后的有效曲目总数（未截断前） */
        public final int totalValidTracks;
        /** 实际写入二维码的曲目数（<= 500） */
        public final int encodedTracks;
        /** 是否因 500 上限发生截断 */
        public final boolean truncated;
        /** 信封是否采用了 zlib 压缩 */
        public final boolean compressed;
        /** Base45 总字符数（不含各片头部） */
        public final int base45Length;

        EncodeResult(List<String> frames, int totalValidTracks, int encodedTracks,
                     boolean compressed, int base45Length) {
            this.frames = frames;
            this.totalValidTracks = totalValidTracks;
            this.encodedTracks = encodedTracks;
            this.truncated = encodedTracks < totalValidTracks;
            this.compressed = compressed;
            this.base45Length = base45Length;
        }

        public int shardCount() {
            return frames.size();
        }
    }

    /** 平台官方歌单引用（只编码平台 + ID + 展示元信息 + 原始链接，接收端按平台接口拉起整张歌单） */
    public static final class PlaylistRef {
        public final String platform;
        public final String id;
        public final String name;
        public final String author;
        public final String cover;
        public final int total;
        public final long playCount;
        public final String url;

        public PlaylistRef(String platform, String id, String name, String author,
                           String cover, int total, long playCount, String url) {
            this.platform = platform;
            this.id = id;
            this.name = name;
            this.author = author;
            this.cover = cover;
            this.total = total;
            this.playCount = playCount;
            this.url = url;
        }
    }

    /** 解析后的分片帧 */
    public static final class Frame {
        public final String batch;
        /** 0 基序号 */
        public final int index;
        public final int total;
        public final String base45Part;

        Frame(String batch, int index, int total, String base45Part) {
            this.batch = batch;
            this.index = index;
            this.total = total;
            this.base45Part = base45Part;
        }
    }

    /** 判断一段文本是否是本协议的二维码帧（容错，不抛异常） */
    public static boolean isShardFrame(String text) {
        try {
            parseFrame(text);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** 将曲目列表编码成二维码字符串列表（保留原始顺序；不再按曲目数截断，容量由分片上限决定）。 */
    public static EncodeResult encode(List<MusicTrack> sourceTracks) {
        return encode(sourceTracks, TARGET_SHARD_CHARS, 0);
    }

    /**
     * 自定义分片参数编码：
     * @param targetShardChars 单片 Base45 正文目标长度（<=0 时取默认 {@link #TARGET_SHARD_CHARS}）
     * @param maxQrDim 若 >0，要求每片在 QR 纠错 H 下编码出的矩阵边长不超过该值（隐形海报固定网格 Profile 用）
     */
    public static EncodeResult encode(List<MusicTrack> sourceTracks, int targetShardChars, int maxQrDim) {
        if (sourceTracks == null) throw new IllegalArgumentException("tracks == null");
        // 过滤非平台曲目并按 (source, id) 去重（保留首次出现顺序）
        List<MusicTrack> valid = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (MusicTrack track : sourceTracks) {
            if (track == null || track.isLocal() || track.id == null || track.id.isEmpty()) continue;
            if (platformCode(track.source) < 0) continue;
            byte[] idBytes = track.id.getBytes(StandardCharsets.UTF_8);
            if (idBytes.length > MAX_ID_UTF8_BYTES) continue;
            String key = track.source + "\n" + track.id;
            if (seen.add(key)) valid.add(track);
        }
        if (valid.isEmpty()) throw new IllegalArgumentException("no encodable tracks");

        String batch = randomBatch(6);
        int target = targetShardChars > 0 ? targetShardChars : TARGET_SHARD_CHARS;
        // 协议安全上限内全部尝试编码；实际容量由 MAX_SHARDS（64 片）与单帧容量决定
        int cap = Math.min(valid.size(), MAX_TRACKS);
        Built built = buildFramesFor(valid.subList(0, cap), target, maxQrDim, batch);
        int encodedTracks = cap;
        if (built == null) {
            // 歌单过大（超过 64 片或单帧超维度）：二分查找能完整容纳的最大前缀，优雅截断并标记 truncated
            int lo = 1, hi = cap - 1, best = -1;
            Built bestBuilt = null;
            while (lo <= hi) {
                int mid = (lo + hi) >>> 1;
                Built b = buildFramesFor(valid.subList(0, mid), target, maxQrDim, batch);
                if (b != null) {
                    best = mid;
                    bestBuilt = b;
                    lo = mid + 1;
                } else {
                    hi = mid - 1;
                }
            }
            if (bestBuilt == null) {
                throw new IllegalArgumentException("cannot fit tracks into " + MAX_SHARDS + " shards");
            }
            encodedTracks = best;
            built = bestBuilt;
        }
        return new EncodeResult(Collections.unmodifiableList(built.frames), valid.size(),
                encodedTracks, built.compressed, built.base45Length);
    }

    /** 将平台官方歌单引用编码成二维码分片帧（通常仅 1 片；接收端按 platform+id 走平台接口拉整张歌单）。 */
    public static EncodeResult encodePlaylistRef(PlaylistRef ref, int targetShardChars, int maxQrDim) {
        if (ref == null || ref.platform == null || ref.id == null || ref.id.isEmpty()) {
            throw new IllegalArgumentException("invalid playlist ref");
        }
        int pfCode = platformCode(ref.platform);
        if (pfCode < 0) throw new IllegalArgumentException("unsupported platform: " + ref.platform);
        byte[] idBytes = ref.id.getBytes(StandardCharsets.UTF_8);
        if (idBytes.length > MAX_ID_UTF8_BYTES) throw new IllegalArgumentException("playlist id too long");

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writeVarLong(body, pfCode);
        if (isCanonicalNumericId(ref.id)) {
            writeVarLong(body, KIND_NUMERIC);
            writeVarLong(body, Long.parseLong(ref.id));
        } else if (isHex32(ref.id)) {
            writeVarLong(body, KIND_HEX16);
            writeHex16(body, ref.id);
        } else {
            writeVarLong(body, KIND_UTF8);
            writeVarLong(body, idBytes.length);
            body.write(idBytes, 0, idBytes.length);
        }
        writeText(body, ref.name);
        writeText(body, ref.author);
        writeText(body, ref.cover);
        writeVarLong(body, Math.max(0, ref.total));
        writeVarLong(body, Math.max(0L, ref.playCount));
        writeText(body, ref.url);

        String batch = randomBatch(6);
        int target = targetShardChars > 0 ? targetShardChars : TARGET_SHARD_CHARS;
        Built built = packEnvelope(body.toByteArray(), FLAG_PLAYLIST_REF, target, maxQrDim, batch);
        if (built == null) throw new IllegalArgumentException("cannot fit playlist ref into shards");
        return new EncodeResult(Collections.unmodifiableList(built.frames), ref.total, ref.total,
                built.compressed, built.base45Length);
    }

    private static void writeText(ByteArrayOutputStream out, String text) {
        byte[] raw = text == null ? new byte[0] : text.getBytes(StandardCharsets.UTF_8);
        if (raw.length > 0xFFFF) throw new IllegalArgumentException("text field too long");
        writeVarLong(out, raw.length);
        out.write(raw, 0, raw.length);
    }

    private static final class Built {
        final List<String> frames;
        final boolean compressed;
        final int base45Length;

        Built(List<String> frames, boolean compressed, int base45Length) {
            this.frames = frames;
            this.compressed = compressed;
            this.base45Length = base45Length;
        }
    }

    /** 尝试把给定前缀曲目编码为分片帧；超过 64 片或无法满足 maxQrDim 时返回 null（供上层优雅截断） */
    private static Built buildFramesFor(List<MusicTrack> use, int target, int maxQrDim, String batch) {
        // 按「连续同平台」切段：既保留跨平台顺序，又避免每条都重复存平台名
        List<Run> runs = new ArrayList<>();
        for (MusicTrack track : use) {
            Run last = runs.isEmpty() ? null : runs.get(runs.size() - 1);
            if (last == null || last.platformCode != platformCode(track.source)) {
                last = new Run(platformCode(track.source));
                runs.add(last);
            }
            last.ids.add(track.id);
        }

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writeVarLong(body, runs.size());
        for (Run run : runs) {
            int kind = chooseKind(run);
            writeVarLong(body, run.platformCode);
            writeVarLong(body, kind);
            writeVarLong(body, run.ids.size());
            for (String id : run.ids) {
                if (kind == KIND_HEX16) {
                    writeHex16(body, id);
                } else if (kind == KIND_NUMERIC) {
                    writeVarLong(body, Long.parseLong(id));
                } else {
                    byte[] raw = id.getBytes(StandardCharsets.UTF_8);
                    writeVarLong(body, raw.length);
                    body.write(raw, 0, raw.length);
                }
            }
        }

        return packEnvelope(body.toByteArray(), 0, target, maxQrDim, batch);
    }

    /** 将 body 封成 CRC32 + 可选 zlib + magic/version/flags 信封，再 Base45 + 分片 + EC H 维度自检 */
    private static Built packEnvelope(byte[] bodyBytes, int extraFlag, int target, int maxQrDim, String batch) {
        CRC32 crc = new CRC32();
        crc.update(bodyBytes);
        long crcValue = crc.getValue();
        ByteArrayOutputStream plain = new ByteArrayOutputStream(bodyBytes.length + 4);
        plain.write(bodyBytes, 0, bodyBytes.length);
        plain.write((int) ((crcValue >>> 24) & 0xFF));
        plain.write((int) ((crcValue >>> 16) & 0xFF));
        plain.write((int) ((crcValue >>> 8) & 0xFF));
        plain.write((int) (crcValue & 0xFF));
        byte[] plainBytes = plain.toByteArray();
        if (plainBytes.length > MAX_UNCOMPRESSED_BYTES) return null;

        byte[] compressedBytes = deflate(plainBytes);
        boolean useCompressed = compressedBytes.length < plainBytes.length;
        byte[] payload = useCompressed ? compressedBytes : plainBytes;
        if (payload.length > MAX_COMPRESSED_BYTES) return null;

        ByteArrayOutputStream envelope = new ByteArrayOutputStream(payload.length + 4);
        envelope.write(MAGIC_0);
        envelope.write(MAGIC_1);
        envelope.write(FORMAT_VERSION);
        envelope.write((useCompressed ? FLAG_COMPRESSED : 0) | extraFlag);
        envelope.write(payload, 0, payload.length);

        String b45 = base45Encode(envelope.toByteArray());
        int shardCount = Math.max(1, (b45.length() + target - 1) / target);
        if (shardCount > MAX_SHARDS) return null;
        List<String> frames = buildFrames(b45, batch, shardCount);
        if (maxQrDim > 0) {
            while (shardCount < MAX_SHARDS && !fitsEcHDimensions(frames, maxQrDim)) {
                shardCount++;
                frames = buildFrames(b45, batch, shardCount);
            }
            if (!fitsEcHDimensions(frames, maxQrDim)) return null;
        }
        return new Built(frames, useCompressed, b45.length());
    }

    private static List<String> buildFrames(String b45, String batch, int shardCount) {
        // 均衡分片长度，避免出现最后一片特别短
        int chunkSize = (b45.length() + shardCount - 1) / shardCount;
        List<String> chunks = new ArrayList<>(shardCount);
        for (int from = 0; from < b45.length(); from += chunkSize) {
            int to = Math.min(b45.length(), from + chunkSize);
            chunks.add(b45.substring(from, to));
        }
        int totalChunks = chunks.size();
        List<String> frames = new ArrayList<>(totalChunks);
        for (int i = 0; i < totalChunks; i++) {
            frames.add(FRAME_PREFIX + batch + "-" + (i + 1) + "OF" + totalChunks + ":" + chunks.get(i) + ".");
        }
        return frames;
    }

    private static boolean fitsEcHDimensions(List<String> frames, int maxQrDim) {
        com.google.zxing.qrcode.QRCodeWriter writer = new com.google.zxing.qrcode.QRCodeWriter();
        java.util.Map<com.google.zxing.EncodeHintType, Object> hints =
                new java.util.EnumMap<>(com.google.zxing.EncodeHintType.class);
        hints.put(com.google.zxing.EncodeHintType.ERROR_CORRECTION,
                com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.H);
        hints.put(com.google.zxing.EncodeHintType.MARGIN, 0);
        for (String frame : frames) {
            try {
                int dim = writer.encode(frame, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0, hints).getWidth();
                if (dim > maxQrDim) return false;
            } catch (Throwable t) {
                return false;
            }
        }
        return true;
    }

    /** 解析单帧（不校验是否凑齐） */
    public static Frame parseFrame(String text) throws IllegalArgumentException {
        if (text == null) throw new IllegalArgumentException("frame == null");
        // 帧首字符恒为 'M'、末字符恒为 '.'，trim 不会伤到 Base45 数据字符
        String s = text.trim();
        if (!s.startsWith(FRAME_PREFIX)) throw new IllegalArgumentException("bad prefix");
        int dash2 = s.indexOf('-', FRAME_PREFIX.length());
        if (dash2 < 0) throw new IllegalArgumentException("missing batch separator");
        String batch = s.substring(FRAME_PREFIX.length(), dash2);
        if (batch.length() < 4 || batch.length() > 12) throw new IllegalArgumentException("bad batch");
        for (int i = 0; i < batch.length(); i++) {
            char c = batch.charAt(i);
            if (c < 128 && B45_VALUES[c] >= 0 && c != ' ') continue;
            throw new IllegalArgumentException("bad batch char");
        }
        int colon = s.indexOf(':', dash2 + 1);
        if (colon <= dash2 + 4) throw new IllegalArgumentException("missing colon");
        String range = s.substring(dash2 + 1, colon);
        int of = range.indexOf("OF");
        if (of <= 0 || of + 2 >= range.length()) throw new IllegalArgumentException("bad range");
        int seq, total;
        try {
            seq = Integer.parseInt(range.substring(0, of));
            total = Integer.parseInt(range.substring(of + 2));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("bad range number", e);
        }
        if (total < 1 || total > MAX_SHARDS || seq < 1 || seq > total) {
            throw new IllegalArgumentException("range out of bounds");
        }
        String part = s.substring(colon + 1);
        // 必须有结尾哨兵 '.'；只剥掉最后 1 个哨兵，Base45 自身末尾的 '.' 不受影响
        if (!part.endsWith(".") || part.length() < 2) {
            throw new IllegalArgumentException("missing sentinel");
        }
        part = part.substring(0, part.length() - 1);
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (c >= 128 || B45_VALUES[c] < 0) {
                throw new IllegalArgumentException("non-base45 char at " + i);
            }
        }
        return new Frame(batch, seq - 1, total, part);
    }

    /** 拼接一批已凑齐的 Base45 字符串片段并解码出曲目列表（标题暂以 id 占位）。 */
    public static List<MusicTrack> decodeBase45Parts(List<String> partsInOrder) {
        StringBuilder sb = new StringBuilder();
        for (String p : partsInOrder) {
            if (p == null) throw new IllegalArgumentException("null part");
            sb.append(p);
        }
        return decodeEnvelopeBase45(sb.toString());
    }

    /** 解出信封 flags 与去除 CRC32 后的 body（纯 Java，供曲目清单/歌单引用两条解码路径共用） */
    private static Unpacked unpackEnvelope(String base45) {
        if (base45 == null || base45.length() % 3 == 1) {
            throw new IllegalArgumentException("bad base45 length");
        }
        byte[] envelope = base45Decode(base45);
        if (envelope.length < 8 || envelope.length > MAX_COMPRESSED_BYTES
                || envelope[0] != MAGIC_0 || envelope[1] != MAGIC_1) {
            throw new IllegalArgumentException("bad magic or size");
        }
        if (envelope[2] != FORMAT_VERSION) {
            throw new IllegalArgumentException("unsupported version: " + envelope[2]);
        }
        int flags = envelope[3] & 0xFF;
        if ((flags & ~(FLAG_COMPRESSED | FLAG_PLAYLIST_REF)) != 0) {
            throw new IllegalArgumentException("unknown flags");
        }
        byte[] uncompressed;
        if ((flags & FLAG_COMPRESSED) != 0) {
            uncompressed = inflateBounded(envelope, 4, envelope.length - 4, MAX_UNCOMPRESSED_BYTES);
        } else {
            uncompressed = new byte[envelope.length - 4];
            System.arraycopy(envelope, 4, uncompressed, 0, uncompressed.length);
        }
        if (uncompressed.length < 5) throw new IllegalArgumentException("payload too short");

        int bodyLen = uncompressed.length - 4;
        CRC32 crc = new CRC32();
        crc.update(uncompressed, 0, bodyLen);
        long expected = ((long) (uncompressed[bodyLen] & 0xFF) << 24)
                | ((long) (uncompressed[bodyLen + 1] & 0xFF) << 16)
                | ((long) (uncompressed[bodyLen + 2] & 0xFF) << 8)
                | (long) (uncompressed[bodyLen + 3] & 0xFF);
        if (crc.getValue() != expected) {
            throw new IllegalArgumentException("crc mismatch");
        }
        return new Unpacked(flags, uncompressed, bodyLen);
    }

    private static final class Unpacked {
        final int flags;
        final byte[] data;
        final int bodyLen;
        Unpacked(int flags, byte[] data, int bodyLen) {
            this.flags = flags;
            this.data = data;
            this.bodyLen = bodyLen;
        }
        boolean isPlaylistRef() {
            return (flags & FLAG_PLAYLIST_REF) != 0;
        }
    }

    /** 解码平台官方歌单引用（只接受 bit1=1 的引用信封） */
    public static PlaylistRef decodeEnvelopePlaylistRef(String base45) {
        Unpacked u = unpackEnvelope(base45);
        if (!u.isPlaylistRef()) throw new IllegalArgumentException("not a playlist ref payload");
        Cursor cur = new Cursor(u.data, u.bodyLen);
        long pfCode = cur.varLong();
        if (pfCode < 0 || pfCode >= PLATFORMS.length) throw new IllegalArgumentException("bad platform code");
        String platform = PLATFORMS[(int) pfCode];
        long kind = cur.varLong();
        if (kind < 0 || kind > 2) throw new IllegalArgumentException("bad id kind");
        String id;
        if (kind == KIND_NUMERIC) {
            long value = cur.varLong();
            if (value < 0) throw new IllegalArgumentException("negative numeric id");
            id = Long.toString(value);
        } else if (kind == KIND_HEX16) {
            id = hexToString(cur.bytes(16));
        } else {
            long len = cur.varLong();
            if (len < 1 || len > MAX_ID_UTF8_BYTES) throw new IllegalArgumentException("bad id byte length");
            id = new String(cur.bytes((int) len), StandardCharsets.UTF_8);
        }
        String name = readText(cur);
        String author = readText(cur);
        String cover = readText(cur);
        long total = cur.varLong();
        long playCount = cur.varLong();
        String url = readText(cur);
        if (cur.pos != u.bodyLen) throw new IllegalArgumentException("trailing bytes in payload");
        return new PlaylistRef(platform, id, name, author, cover,
                total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total, playCount, url);
    }

    private static String readText(Cursor cur) {
        long len = cur.varLong();
        if (len < 0 || len > 0xFFFF) throw new IllegalArgumentException("bad text length");
        return new String(cur.bytes((int) len), StandardCharsets.UTF_8);
    }

    public static List<MusicTrack> decodeEnvelopeBase45(String base45) {
        Unpacked u = unpackEnvelope(base45);
        if (u.isPlaylistRef()) throw new IllegalArgumentException("playlist ref payload, not a track list");
        Cursor cur = new Cursor(u.data, u.bodyLen);
        long runCountLong = cur.varLong();
        if (runCountLong < 1 || runCountLong > MAX_TRACKS) {
            throw new IllegalArgumentException("bad run count");
        }
        List<MusicTrack> tracks = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int r = 0; r < (int) runCountLong; r++) {
            long pfCode = cur.varLong();
            long kind = cur.varLong();
            long count = cur.varLong();
            if (pfCode < 0 || pfCode >= PLATFORMS.length) {
                throw new IllegalArgumentException("bad platform code");
            }
            if (kind < 0 || kind > 2) throw new IllegalArgumentException("bad id kind");
            if (count < 1 || count > MAX_TRACKS || tracks.size() + count > MAX_TRACKS) {
                throw new IllegalArgumentException("track count exceeds limit");
            }
            String source = PLATFORMS[(int) pfCode];
            for (int i = 0; i < (int) count; i++) {
                String id;
                if (kind == KIND_NUMERIC) {
                    long value = cur.varLong();
                    if (value < 0) throw new IllegalArgumentException("negative numeric id");
                    id = Long.toString(value);
                } else if (kind == KIND_HEX16) {
                    byte[] raw16 = cur.bytes(16);
                    id = hexToString(raw16);
                } else {
                    long len = cur.varLong();
                    if (len < 1 || len > MAX_ID_UTF8_BYTES) {
                        throw new IllegalArgumentException("bad id byte length");
                    }
                    byte[] raw = cur.bytes((int) len);
                    id = new String(raw, StandardCharsets.UTF_8);
                    if (id.isEmpty()) throw new IllegalArgumentException("empty id");
                }
                String key = source + "\n" + id;
                if (seen.add(key)) {
                    // 占位标题先填 id（非空，且与 id 相等便于后台识别出待补全项）
                    tracks.add(MusicTrack.platform(id, id, "", "", source));
                }
            }
        }
        if (cur.pos != u.bodyLen) {
            throw new IllegalArgumentException("trailing bytes in payload");
        }
        return tracks;
    }

    /** 单批次乱序分片收集器（线程安全，跨多张相册图片累积也可以）。 */
    public static final class ShardAssembler {
        private String batch;
        private int total;
        private final Map<Integer, String> parts = new HashMap<>();

        public String batch() {
            return batch;
        }

        public int expectedTotal() {
            return total;
        }

        public int collectedCount() {
            return parts.size();
        }

        /** 加入一个二维码文本；返回是否属于当前批次且被接受 */
        public boolean add(String qrText) {
            Frame frame;
            try {
                frame = parseFrame(qrText);
            } catch (RuntimeException e) {
                return false;
            }
            return addFrame(frame);
        }

        public boolean addFrame(Frame frame) {
            if (frame == null) return false;
            if (batch == null) {
                batch = frame.batch;
                total = frame.total;
            } else if (!batch.equals(frame.batch) || total != frame.total) {
                return false;
            }
            parts.put(frame.index, frame.base45Part);
            return true;
        }

        public boolean isComplete() {
            return batch != null && total > 0 && parts.size() == total;
        }

        /** 缺失的 1 基分片序号 */
        public List<Integer> missingIndices() {
            List<Integer> missing = new ArrayList<>();
            if (total <= 0) return missing;
            for (int i = 0; i < total; i++) {
                if (!parts.containsKey(i)) missing.add(i + 1);
            }
            return missing;
        }

        private String joinedBase45() {
            if (!isComplete()) throw new IllegalStateException("shards incomplete");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < total; i++) sb.append(parts.get(i));
            return sb.toString();
        }

        public List<MusicTrack> decodeTracks() {
            return decodeEnvelopeBase45(joinedBase45());
        }

        /** 该批次是否为歌单引用（凑齐后探测 flags，不抛异常） */
        public boolean isPlaylistRef() {
            if (!isComplete()) return false;
            try {
                return unpackEnvelope(joinedBase45()).isPlaylistRef();
            } catch (RuntimeException e) {
                return false;
            }
        }

        public PlaylistRef decodePlaylistRef() {
            return decodeEnvelopePlaylistRef(joinedBase45());
        }
    }

    /* ============================ Base45 ============================ */

    public static String base45Encode(byte[] data) {
        if (data == null || data.length == 0) return "";
        StringBuilder out = new StringBuilder(((data.length + 1) / 2) * 3);
        int i = 0;
        while (i + 1 < data.length) {
            int x = (data[i] & 0xFF) * 256 + (data[i + 1] & 0xFF);
            char c1 = B45_CHARS[x % 45]; x /= 45;
            char c2 = B45_CHARS[x % 45]; x /= 45;
            char c3 = B45_CHARS[x];
            out.append(c1).append(c2).append(c3);
            i += 2;
        }
        if (i < data.length) {
            int x = data[i] & 0xFF;
            out.append(B45_CHARS[x % 45]).append(B45_CHARS[x / 45]);
        }
        return out.toString();
    }

    public static byte[] base45Decode(String text) {
        if (text == null || text.length() % 3 == 1) {
            throw new IllegalArgumentException("invalid base45 length");
        }
        int fullGroups = text.length() / 3;
        int remainder = text.length() % 3; // 0 或 2
        ByteArrayOutputStream out = new ByteArrayOutputStream(fullGroups * 2 + (remainder > 0 ? 1 : 0));
        for (int i = 0; i < fullGroups * 3; i += 3) {
            int v1 = valueOf(text.charAt(i));
            int v2 = valueOf(text.charAt(i + 1));
            int v3 = valueOf(text.charAt(i + 2));
            int x = v1 + v2 * 45 + v3 * 2025;
            if (x > 0xFFFF) throw new IllegalArgumentException("base45 group overflow");
            out.write((x >> 8) & 0xFF);
            out.write(x & 0xFF);
        }
        if (remainder == 2) {
            int offset = fullGroups * 3;
            int v1 = valueOf(text.charAt(offset));
            int v2 = valueOf(text.charAt(offset + 1));
            int x = v1 + v2 * 45;
            if (x > 0xFF) throw new IllegalArgumentException("base45 tail overflow");
            out.write(x);
        }
        return out.toByteArray();
    }

    private static int valueOf(char c) {
        if (c >= 128) throw new IllegalArgumentException("non-ascii in base45");
        int v = B45_VALUES[c];
        if (v < 0) throw new IllegalArgumentException("invalid base45 char: " + c);
        return v;
    }

    /* ============================ 内部工具 ============================ */

    private static final int KIND_NUMERIC = 0;
    private static final int KIND_HEX16 = 1;
    private static final int KIND_UTF8 = 2;

    private static final class Run {
        final int platformCode;
        final List<String> ids = new ArrayList<>();
        Run(int platformCode) { this.platformCode = platformCode; }
    }

    private static int platformCode(String source) {
        if (source == null) return -1;
        for (int i = 0; i < PLATFORMS.length; i++) {
            if (PLATFORMS[i].equals(source)) return i;
        }
        return -1;
    }

    private static int chooseKind(Run run) {
        boolean allHex = true, allNumeric = true;
        for (String id : run.ids) {
            if (!isHex32(id)) allHex = false;
            if (!isCanonicalNumericId(id)) allNumeric = false;
        }
        if (allHex) return KIND_HEX16;
        if (allNumeric) return KIND_NUMERIC;
        return KIND_UTF8;
    }

    private static boolean isHex32(String s) {
        if (s == null || s.length() != 32) return false;
        for (int i = 0; i < 32; i++) {
            char c = s.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!ok) return false;
        }
        return true;
    }

    /** 无前导零的正整数规范十进制串，1~18 位（严格小于 Long.MAX_VALUE，避免身份字符串被改写） */
    private static boolean isCanonicalNumericId(String s) {
        if (s == null || s.isEmpty() || s.length() > 18) return false;
        if (s.charAt(0) < '1' || s.charAt(0) > '9') return false;
        for (int i = 1; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static void writeHex16(ByteArrayOutputStream out, String hex) {
        String lower = hex.toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < 32; i += 2) {
            int hi = Character.digit(lower.charAt(i), 16);
            int lo = Character.digit(lower.charAt(i + 1), 16);
            out.write((hi << 4) | lo);
        }
    }

    private static String hexToString(byte[] bytes) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = digits[v >>> 4];
            out[i * 2 + 1] = digits[v & 0x0F];
        }
        return new String(out);
    }

    private static void writeVarLong(ByteArrayOutputStream out, long value) {
        if (value < 0) throw new IllegalArgumentException("negative varlong");
        while ((value & ~0x7FL) != 0) {
            out.write((int) ((value & 0x7F) | 0x80));
            value >>>= 7;
        }
        out.write((int) value);
    }

    private static byte[] deflate(byte[] input) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, false);
        deflater.setInput(input);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream(input.length / 2 + 32);
        byte[] buf = new byte[4096];
        try {
            while (!deflater.finished()) {
                int n = deflater.deflate(buf);
                out.write(buf, 0, n);
            }
        } finally {
            deflater.end();
        }
        return out.toByteArray();
    }

    private static byte[] inflateBounded(byte[] src, int offset, int len, int maxBytes) {
        Inflater inflater = new Inflater();
        inflater.setInput(src, offset, len);
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(len * 4, maxBytes));
        byte[] buf = new byte[4096];
        try {
            while (!inflater.finished()) {
                int n = inflater.inflate(buf);
                if (n == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) {
                        throw new IllegalArgumentException("incomplete zlib stream");
                    }
                }
                out.write(buf, 0, n);
                if (out.size() > maxBytes) {
                    throw new IllegalArgumentException("uncompressed payload too large");
                }
            }
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("corrupt zlib stream", e);
        } finally {
            inflater.end();
        }
        return out.toByteArray();
    }

    private static String randomBatch(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) sb.append(BATCH_ALPHABET[RANDOM.nextInt(BATCH_ALPHABET.length)]);
        return sb.toString();
    }

    private static final class Cursor {
        final byte[] data;
        final int end;
        int pos;

        Cursor(byte[] data, int end) {
            this.data = data;
            this.end = end;
        }

        long varLong() {
            long result = 0;
            for (int shift = 0; shift < 63; shift += 7) {
                int b = nextByte();
                result |= ((long) (b & 0x7F)) << shift;
                if ((b & 0x80) == 0) return result;
            }
            throw new IllegalArgumentException("varint too long");
        }

        int nextByte() {
            if (pos >= end) throw new IllegalArgumentException("unexpected end of payload");
            return data[pos++] & 0xFF;
        }

        byte[] bytes(int count) {
            if (count < 0 || pos + count > end) {
                throw new IllegalArgumentException("unexpected end of payload bytes");
            }
            byte[] out = new byte[count];
            System.arraycopy(data, pos, out, 0, count);
            pos += count;
            return out;
        }
    }
}
