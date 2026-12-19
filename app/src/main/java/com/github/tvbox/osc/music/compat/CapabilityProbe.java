package com.github.tvbox.osc.music.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 能力探测执行器：只根据运行时证据下结论，不内置任何「某品牌一定支持」的判断。
 */
public final class CapabilityProbe {

    private CapabilityProbe() {
    }

    public static ProbeResult evaluate(ProbeSpec spec, ProbeEnvironment env) {
        if (spec == null) {
            return new ProbeResult("", "", ProbeResult.State.UNVERIFIED,
                    null, null, "empty_spec");
        }
        if (env == null) {
            return new ProbeResult(spec.id, spec.label, ProbeResult.State.UNVERIFIED,
                    null, null, "empty_env");
        }

        int sdk;
        try {
            sdk = env.sdkInt();
        } catch (Throwable t) {
            return new ProbeResult(spec.id, spec.label, ProbeResult.State.UNVERIFIED,
                    null, null, "sdk_int_failed");
        }
        if (sdk < spec.minApi) {
            return new ProbeResult(spec.id, spec.label, ProbeResult.State.UNVERIFIED,
                    null, null, "requires_api_" + spec.minApi);
        }

        List<String> evidence = new ArrayList<>();
        List<String> resolved = new ArrayList<>();
        boolean hadError = false;

        for (String feature : spec.features) {
            if (feature == null || feature.isEmpty()) continue;
            try {
                if (env.hasSystemFeature(feature)) {
                    evidence.add("feature:" + feature);
                }
            } catch (Throwable t) {
                hadError = true;
            }
        }
        for (String action : spec.intentActions) {
            if (action == null || action.isEmpty()) continue;
            try {
                if (env.canResolveAction(action)) {
                    evidence.add("intent:" + action);
                    resolved.add(action);
                }
            } catch (Throwable t) {
                hadError = true;
            }
        }

        ProbeResult.State state;
        String note;
        if (!evidence.isEmpty()) {
            state = ProbeResult.State.DETECTED;
            note = hadError ? "partial_evidence_with_error" : "evidence_found";
        } else if (hadError) {
            state = ProbeResult.State.UNVERIFIED;
            note = "probe_error";
        } else {
            state = ProbeResult.State.NOT_FOUND;
            note = "no_evidence";
        }
        return new ProbeResult(spec.id, spec.label, state, evidence, resolved, note);
    }

    public static List<ProbeResult> evaluateAll(List<ProbeSpec> specs, ProbeEnvironment env) {
        if (specs == null || specs.isEmpty()) return Collections.emptyList();
        List<ProbeResult> out = new ArrayList<>(specs.size());
        for (ProbeSpec spec : specs) {
            out.add(evaluate(spec, env));
        }
        return Collections.unmodifiableList(out);
    }
}
