package com.github.tvbox.osc.videocache;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 统一缓存 Key 生成器。
 * <p>
 * Key = SHA-256(版本 + 规范化 URL + 鉴权/请求头)。URL 的 query 参数、视频版本（通过 version 或 URL 体现）、
 * 以及 Authorization/Cookie/Referer 等请求头都会参与哈希，因此不同视频、不同清晰度、不同鉴权身份不会互相命中。
 * 索引与日志只保存哈希后的 Key 与脱敏 URL，不落盘、不输出任何明文鉴权信息。
 */
public final class VideoCacheKey {

    /** Key 算法版本；修改生成规则时递增，使旧缓存自然失效。 */
    public static final String VERSION = "v1";

    private static final String[] IGNORED_HEADERS = {
            "range", "if-range", "connection", "host", "accept-encoding",
            "content-length", "content-type", "transfer-encoding"
    };

    private VideoCacheKey() {
    }

    public static String generate(String url, Map<String, String> headers) {
        return generate(url, headers, VERSION);
    }

    public static String generate(String url, Map<String, String> headers, String version) {
        String normalized = normalizeUrl(url);
        StringBuilder sb = new StringBuilder(128);
        sb.append(version == null ? VERSION : version).append('\n');
        sb.append(normalized).append('\n');
        if (headers != null && !headers.isEmpty()) {
            TreeMap<String, String> sorted = new TreeMap<>();
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                String name = entry.getKey();
                String value = entry.getValue();
                if (name == null || value == null) {
                    continue;
                }
                String lower = name.trim().toLowerCase(Locale.US);
                if (lower.isEmpty() || isIgnoredHeader(lower)) {
                    continue;
                }
                sorted.put(lower, value.trim());
            }
            for (Map.Entry<String, String> entry : sorted.entrySet()) {
                sb.append(entry.getKey()).append(':').append(entry.getValue()).append('\n');
            }
        }
        return sha256(sb.toString());
    }

    private static boolean isIgnoredHeader(String lowerName) {
        for (String ignored : IGNORED_HEADERS) {
            if (ignored.equals(lowerName)) {
                return true;
            }
        }
        return false;
    }

    /** 去掉 fragment 并 trim；保留 query（query 中的参数影响资源版本/鉴权）。 */
    public static String normalizeUrl(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        int hash = trimmed.indexOf('#');
        if (hash >= 0) {
            trimmed = trimmed.substring(0, hash);
        }
        return trimmed;
    }

    /**
     * 日志/索引展示用脱敏 URL：仅保留 scheme://host/path，去掉 userinfo、query、fragment。
     */
    public static String sanitizeUrl(String url) {
        if (url == null || url.isEmpty()) {
            return "";
        }
        try {
            URI uri = URI.create(normalizeUrl(url));
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) {
                return stripQuery(url);
            }
            String path = uri.getRawPath();
            if (path == null) {
                path = "";
            }
            int port = uri.getPort();
            StringBuilder sb = new StringBuilder();
            sb.append(scheme).append("://").append(host);
            if (port > 0) {
                sb.append(':').append(port);
            }
            sb.append(path);
            return sb.toString();
        } catch (Throwable ignored) {
            return stripQuery(url);
        }
    }

    private static String stripQuery(String url) {
        String result = normalizeUrl(url);
        int schemeEnd = result.indexOf("://");
        int query = result.indexOf('?');
        if (query >= 0 && (schemeEnd < 0 || query > schemeEnd + 3)) {
            result = result.substring(0, query);
        }
        int at = result.indexOf('@');
        if (at > 0 && schemeEnd >= 0 && at > schemeEnd) {
            int slash = result.indexOf('/', schemeEnd + 3);
            if (slash < 0 || at < slash) {
                result = result.substring(0, schemeEnd + 3) + result.substring(at + 1);
            }
        }
        return result;
    }

    public static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes;
            try {
                bytes = text.getBytes("UTF-8");
            } catch (UnsupportedEncodingException e) {
                bytes = text.getBytes();
            }
            byte[] hash = digest.digest(bytes);
            char[] hex = new char[hash.length * 2];
            final char[] digits = "0123456789abcdef".toCharArray();
            for (int i = 0; i < hash.length; i++) {
                int v = hash[i] & 0xFF;
                hex[i * 2] = digits[v >>> 4];
                hex[i * 2 + 1] = digits[v & 0x0F];
            }
            return new String(hex);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
