package com.github.tvbox.osc.music.compat;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ProbeSpecTest {

    @Test
    public void parsesValidTable() {
        String json = "{\"version\":1,\"note\":\"candidate\",\"probes\":["
                + "{\"id\":\"a\",\"label\":\"候选A\",\"minApi\":23,"
                + "\"features\":[\"f.one\"],\"intentActions\":[\"act.one\",\"act.two\"]},"
                + "{\"id\":\"b\",\"features\":[]}"
                + "]}";
        List<ProbeSpec> specs = ProbeSpec.parseList(json);
        assertEquals(2, specs.size());
        assertEquals("a", specs.get(0).id);
        assertEquals("候选A", specs.get(0).label);
        assertEquals(1, specs.get(0).features.size());
        assertEquals(2, specs.get(0).intentActions.size());
        // 缺 label / minApi 时使用兜底值
        assertEquals("b", specs.get(1).id);
        assertEquals("b", specs.get(1).label);
        assertEquals(23, specs.get(1).minApi);
    }

    @Test
    public void skipsEntriesWithoutIdAndHandlesBrokenJson() {
        String json = "{\"probes\":[{\"label\":\"no id\"},{\"id\":\"ok\"}]}";
        List<ProbeSpec> specs = ProbeSpec.parseList(json);
        assertEquals(1, specs.size());
        assertEquals("ok", specs.get(0).id);

        assertTrue(ProbeSpec.parseList(null).isEmpty());
        assertTrue(ProbeSpec.parseList("").isEmpty());
        assertTrue(ProbeSpec.parseList("{not json").isEmpty());
        assertTrue(ProbeSpec.parseList("{\"probes\":[]}").isEmpty());
    }
}
