package com.github.tvbox.osc.music.compat;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CompatStateAndNavigatorTest {

    @Test
    public void stateAggregatesDetectedEntries() {
        ProbeResult detected = new ProbeResult("a", "候选A", ProbeResult.State.DETECTED,
                Collections.singletonList("intent:act.a"),
                Collections.singletonList("act.a"), "evidence_found");
        ProbeResult notFound = new ProbeResult("b", "候选B", ProbeResult.State.NOT_FOUND,
                null, null, "no_evidence");
        CompatState state = new CompatState(true, true, true, 100, "app_session",
                false, true, Arrays.asList(detected, notFound), "", 1L);
        assertTrue(state.vendorEntryDetected);
        assertEquals("候选A", state.detectedLabels());
        assertEquals(CompatState.VENDOR_EFFECT_ACTIVE_UNKNOWN, state.vendorEffectActive);
    }

    @Test
    public void stateWithoutDetectedHasNoVendorEntry() {
        ProbeResult notFound = new ProbeResult("b", "候选B", ProbeResult.State.NOT_FOUND,
                null, null, "no_evidence");
        CompatState state = new CompatState(true, false, false, 0, "idle",
                false, false, Collections.singletonList(notFound), "", 1L);
        assertFalse(state.vendorEntryDetected);
        assertEquals("", state.detectedLabels());
    }

    @Test
    public void navigatorPlansDetectedActionsBeforeStandardFallback() {
        ProbeResult detected = new ProbeResult("a", "候选A", ProbeResult.State.DETECTED,
                Collections.singletonList("intent:vendor.action"),
                Arrays.asList("vendor.action", "vendor.action"), "evidence_found");
        ProbeResult notFound = new ProbeResult("b", "候选B", ProbeResult.State.NOT_FOUND,
                null, Collections.singletonList("should.not.be.used"), "no_evidence");
        List<String> plan = SystemSettingsNavigator.planActions(
                Arrays.asList(detected, notFound), true);
        assertEquals(Arrays.asList("vendor.action", "android.settings.SOUND_SETTINGS"), plan);
    }

    @Test
    public void navigatorSkipsStandardWhenNotResolvable() {
        ProbeResult detected = new ProbeResult("a", "候选A", ProbeResult.State.DETECTED,
                Collections.singletonList("intent:vendor.action"),
                Collections.singletonList("vendor.action"), "evidence_found");
        List<String> plan = SystemSettingsNavigator.planActions(
                Collections.singletonList(detected), false);
        assertEquals(Collections.singletonList("vendor.action"), plan);
        assertTrue(SystemSettingsNavigator.planActions(null, false).isEmpty());
    }
}
