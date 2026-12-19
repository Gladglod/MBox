package com.github.tvbox.osc.music.compat;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AudioSessionBridgeTest {

    @Test
    public void disabledUsesDefaultSession() {
        AudioSessionBridge bridge = new AudioSessionBridge();
        final AtomicInteger received = new AtomicInteger(-1);
        AudioSessionBridge.Attachment att = bridge.attach(false,
                () -> 1234, received::set);
        assertFalse(att.attached);
        assertFalse(att.appOwned);
        assertEquals(0, att.sessionId);
        assertEquals(-1, received.get());
        assertEquals("compat_disabled", att.detail);
        assertFalse(bridge.isAttached());
    }

    @Test
    public void enabledBindsGeneratedSession() {
        AudioSessionBridge bridge = new AudioSessionBridge();
        final AtomicInteger received = new AtomicInteger(-1);
        AudioSessionBridge.Attachment att = bridge.attach(true,
                () -> 4321, received::set);
        assertTrue(att.attached);
        assertTrue(att.appOwned);
        assertEquals(4321, att.sessionId);
        assertEquals(4321, received.get());
        assertEquals(4321, bridge.sessionId());
        assertTrue(bridge.isAppOwned());
        assertEquals("app_session", bridge.lastDetail());
    }

    @Test
    public void generatorReturningZeroFallsBack() {
        AudioSessionBridge bridge = new AudioSessionBridge();
        final AtomicInteger received = new AtomicInteger(-1);
        AudioSessionBridge.Attachment att = bridge.attach(true,
                () -> 0, received::set);
        assertFalse(att.attached);
        assertEquals(0, att.sessionId);
        assertEquals(-1, received.get());
        assertEquals("generate_returned_0", bridge.lastDetail());
    }

    @Test
    public void generatorExceptionFallsBack() {
        AudioSessionBridge bridge = new AudioSessionBridge();
        final AtomicInteger received = new AtomicInteger(-1);
        AudioSessionBridge.Attachment att = bridge.attach(true,
                () -> {
                    throw new IllegalStateException("no audio service");
                }, received::set);
        assertFalse(att.attached);
        assertEquals(-1, received.get());
        assertEquals("bind_failed:IllegalStateException", bridge.lastDetail());
    }

    @Test
    public void consumerExceptionFallsBackAndClearsState() {
        AudioSessionBridge bridge = new AudioSessionBridge();
        AudioSessionBridge.Attachment att = bridge.attach(true,
                () -> 777, id -> {
                    throw new IllegalArgumentException("player released");
                });
        assertFalse(att.attached);
        assertEquals(0, bridge.sessionId());
        assertFalse(bridge.isAttached());
        assertEquals("bind_failed:IllegalArgumentException", bridge.lastDetail());
    }

    @Test
    public void resetClearsPreviousAttachment() {
        AudioSessionBridge bridge = new AudioSessionBridge();
        bridge.attach(true, () -> 888, id -> {
        });
        assertTrue(bridge.isAttached());
        bridge.reset("player_released");
        assertFalse(bridge.isAttached());
        assertFalse(bridge.isAppOwned());
        assertEquals(0, bridge.sessionId());
        assertEquals("player_released", bridge.lastDetail());
    }
}
