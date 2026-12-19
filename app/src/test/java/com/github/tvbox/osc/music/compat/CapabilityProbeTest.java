package com.github.tvbox.osc.music.compat;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CapabilityProbeTest {

    private static final class FakeEnv implements ProbeEnvironment {
        int sdk = 34;
        final Set<String> features = new HashSet<>();
        final Set<String> actions = new HashSet<>();
        boolean throwOnFeature;
        boolean throwOnAction;

        @Override
        public int sdkInt() {
            return sdk;
        }

        @Override
        public boolean hasSystemFeature(String feature) {
            if (throwOnFeature) throw new IllegalStateException("boom");
            return features.contains(feature);
        }

        @Override
        public boolean canResolveAction(String action) {
            if (throwOnAction) throw new SecurityException("boom");
            return actions.contains(action);
        }
    }

    @Test
    public void detectedByFeatureEvidence() {
        FakeEnv env = new FakeEnv();
        env.features.add("f.audio");
        ProbeSpec spec = new ProbeSpec("x", "候选X", 23,
                Arrays.asList("f.audio", "f.other"), Collections.<String>emptyList());
        ProbeResult r = CapabilityProbe.evaluate(spec, env);
        assertEquals(ProbeResult.State.DETECTED, r.state);
        assertTrue(r.isDetected());
        assertEquals(Collections.singletonList("feature:f.audio"), r.evidence);
        assertTrue(r.resolvedActions.isEmpty());
    }

    @Test
    public void detectedByResolvableIntentAndCollectsActions() {
        FakeEnv env = new FakeEnv();
        env.actions.add("act.two");
        ProbeSpec spec = new ProbeSpec("x", "候选X", 23,
                Collections.<String>emptyList(), Arrays.asList("act.one", "act.two"));
        ProbeResult r = CapabilityProbe.evaluate(spec, env);
        assertEquals(ProbeResult.State.DETECTED, r.state);
        assertEquals(Collections.singletonList("intent:act.two"), r.evidence);
        assertEquals(Collections.singletonList("act.two"), r.resolvedActions);
    }

    @Test
    public void notFoundWhenNoEvidence() {
        FakeEnv env = new FakeEnv();
        ProbeSpec spec = new ProbeSpec("x", "候选X", 23,
                Collections.singletonList("f.none"), Collections.singletonList("act.none"));
        ProbeResult r = CapabilityProbe.evaluate(spec, env);
        assertEquals(ProbeResult.State.NOT_FOUND, r.state);
        assertFalse(r.isDetected());
        assertTrue(r.evidence.isEmpty());
    }

    @Test
    public void probeErrorBecomesUnverifiedNotNotFound() {
        FakeEnv env = new FakeEnv();
        env.throwOnAction = true;
        ProbeSpec spec = new ProbeSpec("x", "候选X", 23,
                Collections.<String>emptyList(), Collections.singletonList("act.one"));
        ProbeResult r = CapabilityProbe.evaluate(spec, env);
        assertEquals(ProbeResult.State.UNVERIFIED, r.state);
    }

    @Test
    public void evidenceWinsEvenIfAnotherProbeThrows() {
        FakeEnv env = new FakeEnv();
        env.actions.add("act.ok");
        env.throwOnFeature = true;
        ProbeSpec spec = new ProbeSpec("x", "候选X", 23,
                Collections.singletonList("f.one"), Collections.singletonList("act.ok"));
        ProbeResult r = CapabilityProbe.evaluate(spec, env);
        assertEquals(ProbeResult.State.DETECTED, r.state);
        assertEquals("partial_evidence_with_error", r.note);
    }

    @Test
    public void belowMinApiIsUnverified() {
        FakeEnv env = new FakeEnv();
        env.sdk = 22;
        ProbeSpec spec = new ProbeSpec("x", "候选X", 23,
                Collections.singletonList("f.one"), Collections.singletonList("act.one"));
        ProbeResult r = CapabilityProbe.evaluate(spec, env);
        assertEquals(ProbeResult.State.UNVERIFIED, r.state);
        assertEquals("requires_api_23", r.note);
    }

    @Test
    public void nullSpecOrEnvIsUnverified() {
        assertEquals(ProbeResult.State.UNVERIFIED,
                CapabilityProbe.evaluate(null, new FakeEnv()).state);
        assertEquals(ProbeResult.State.UNVERIFIED,
                CapabilityProbe.evaluate(new ProbeSpec("x", "x", 23, null, null), null).state);
    }

    @Test
    public void evaluateAllKeepsOrder() {
        FakeEnv env = new FakeEnv();
        ProbeSpec a = new ProbeSpec("a", "A", 23, Collections.<String>emptyList(),
                Collections.singletonList("act.a"));
        ProbeSpec b = new ProbeSpec("b", "B", 23, Collections.<String>emptyList(),
                Collections.singletonList("act.b"));
        env.actions.add("act.b");
        java.util.List<ProbeResult> results = CapabilityProbe.evaluateAll(Arrays.asList(a, b), env);
        assertEquals(2, results.size());
        assertEquals("a", results.get(0).id);
        assertEquals(ProbeResult.State.NOT_FOUND, results.get(0).state);
        assertEquals("b", results.get(1).id);
        assertEquals(ProbeResult.State.DETECTED, results.get(1).state);
    }
}
