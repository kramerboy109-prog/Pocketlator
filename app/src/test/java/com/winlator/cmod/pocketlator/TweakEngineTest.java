package com.winlator.cmod.pocketlator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import com.winlator.cmod.core.EnvVars;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TweakEngineTest {
    private static TweakEngine.Tweak renderMode() {
        TweakEngine.Tweak t = new TweakEngine.Tweak();
        t.id = "tu_render";
        TweakEngine.Option gmem = new TweakEngine.Option();
        gmem.value = "gmem";
        gmem.list.put("TU_DEBUG", "gmem");
        gmem.exclusive.put("TU_DEBUG", Arrays.asList("sysmem", "gmem"));
        t.options.add(gmem);
        TweakEngine.Option auto = new TweakEngine.Option();
        auto.value = "auto";
        auto.list.put("TU_DEBUG", "");
        auto.exclusive.put("TU_DEBUG", Arrays.asList("sysmem", "gmem"));
        t.options.add(auto);
        return t;
    }

    @Test
    public void exclusiveListTokensAreReplaced() {
        EnvVars env = new EnvVars("TU_DEBUG=noconform,sysmem");
        TweakEngine.apply(Collections.singletonList(renderMode()), Collections.singletonMap("tu_render", "gmem"), env);
        assertEquals("noconform,gmem", env.get("TU_DEBUG"));
    }

    @Test
    public void emptyListValueRemovesTokensOnly() {
        EnvVars env = new EnvVars("TU_DEBUG=sysmem");
        TweakEngine.apply(Collections.singletonList(renderMode()), Collections.singletonMap("tu_render", "auto"), env);
        assertFalse(env.has("TU_DEBUG"));
    }

    @Test
    public void unselectedTweaksChangeNothing() {
        EnvVars env = new EnvVars("TU_DEBUG=noconform,sysmem");
        TweakEngine.apply(Collections.singletonList(renderMode()), new HashMap<>(), env);
        assertEquals("noconform,sysmem", env.get("TU_DEBUG"));
    }

    @Test
    public void toggleAndDxvkConfigMerge() {
        TweakEngine.Tweak relaxed = new TweakEngine.Tweak();
        relaxed.id = "relaxed";
        relaxed.type = "toggle";
        relaxed.on = new TweakEngine.Option();
        relaxed.on.value = "1";
        relaxed.on.dxvkconf.put("d3d11.relaxedBarriers", "True");
        TweakEngine.Tweak latency = new TweakEngine.Tweak();
        latency.id = "latency";
        TweakEngine.Option one = new TweakEngine.Option();
        one.value = "1";
        one.dxvkconf.put("dxgi.maxFrameLatency", "1");
        latency.options.add(one);
        List<TweakEngine.Tweak> catalog = Arrays.asList(relaxed, latency);
        Map<String, String> selected = new HashMap<>();
        selected.put("relaxed", "1");
        selected.put("latency", "1");
        EnvVars env = new EnvVars();
        env.put("DXVK_CONFIG", "dxgi.maxFrameRate = 60; dxgi.maxFrameLatency = 3");
        TweakEngine.apply(catalog, selected, env);
        assertEquals("dxgi.maxFrameRate = 60; dxgi.maxFrameLatency = 1; d3d11.relaxedBarriers = True", env.get("DXVK_CONFIG"));
    }
}
