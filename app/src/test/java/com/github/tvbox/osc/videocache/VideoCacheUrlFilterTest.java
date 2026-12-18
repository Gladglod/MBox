package com.github.tvbox.osc.videocache;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * URL 缓存准入规则：只有外部 http(s) 才允许进入视频缓存；
 * 本机/环回地址（尤其是应用自身 RemoteServer 的 /proxy?... 代理地址）必须直连。
 */
public class VideoCacheUrlFilterTest {

    @Test
    public void externalHttpIsCacheable() {
        assertTrue(VideoCacheManager.isCacheableUrl("http://example.com/video.mp4"));
        assertTrue(VideoCacheManager.isCacheableUrl("https://cdn.example.com/a/b.m3u8?token=1"));
        assertTrue(VideoCacheManager.isCacheableUrl("https://例子.测试/video.mp4"));
        assertTrue(VideoCacheManager.isCacheableUrl("http://192.168.1.20:8080/video.mp4"));
        assertTrue(VideoCacheManager.isCacheableUrl("http://127.0.0.1.example.com/video.mp4"));
    }

    @Test
    public void loopbackProxyIsNotCacheable() {
        assertFalse(VideoCacheManager.isCacheableUrl("http://127.0.0.1:9978/proxy?do=m3u8&url=http%3A%2F%2Fa.com"));
        assertFalse(VideoCacheManager.isCacheableUrl("http://127.0.0.1:9978/proxy?do=danmu&url=x"));
        assertFalse(VideoCacheManager.isCacheableUrl("http://127.0.0.1:9978/proxyM3u8"));
        assertFalse(VideoCacheManager.isCacheableUrl("http://localhost:9978/proxy?do=m3u8"));
        assertFalse(VideoCacheManager.isCacheableUrl("http://[::1]:9978/proxy?do=m3u8"));
        assertFalse(VideoCacheManager.isCacheableUrl("http://0.0.0.0:9978/proxy?do=m3u8"));
        assertFalse(VideoCacheManager.isCacheableUrl("http://127.0.0.1:12345/video/abc/video.mp4"));
        assertFalse(VideoCacheManager.isCacheableUrl("http://user:pass@127.0.0.1:9978/proxy"));
        assertFalse(VideoCacheManager.isCacheableUrl("http://127.1.2.3/proxy?do=m3u8"));
        assertTrue(VideoCacheManager.isCacheableUrl("http://127.0.0.1:12345/test.mp4"));
    }

    @Test
    public void nonHttpIsNotCacheable() {
        assertFalse(VideoCacheManager.isCacheableUrl("file:///sdcard/a.mp4"));
        assertFalse(VideoCacheManager.isCacheableUrl("rtsp://example.com/live"));
        assertFalse(VideoCacheManager.isCacheableUrl("content://media/1"));
        assertFalse(VideoCacheManager.isCacheableUrl(null));
        assertFalse(VideoCacheManager.isCacheableUrl(""));
        assertFalse(VideoCacheManager.isHttpUrl("rtmp://example.com/live"));
    }

    @Test
    public void loopbackDetectionDoesNotMisclassify() {
        assertTrue(VideoCacheManager.isLoopbackUrl("http://127.0.0.1:9978/proxy"));
        assertFalse(VideoCacheManager.isLoopbackUrl("http://127.0.0.1.evil.com/proxy"));
        assertFalse(VideoCacheManager.isLoopbackUrl("http://127.999.1.1/x"));
        assertFalse(VideoCacheManager.isLoopbackUrl("http://example.com/127.0.0.1"));
    }
}
