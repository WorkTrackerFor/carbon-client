package com.lunarrs.glide.perf;

import com.lunarrs.glide.Glide;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.text.Text;

/**
 * CarbonBoost Autotune — the "autoTune" module.
 *
 * Samples FPS once per second (frames counted by AutoTuneFrameMixin) and
 * walks client-side settings down until the target FPS is held:
 *
 *   L0  everything as the player set it
 *   L1  particles decreased
 *   L2  L1 + rain/snow hidden + clouds fast
 *   L3  L2 + particles minimal
 *
 * Deliberately NO view/simulation-distance changes: those reload chunks and
 * stutter mid-game. Escalation is instant; recovery needs three consecutive
 * good samples so it does not oscillate. Original values are restored when
 * the player leaves the world. Config: glide.json module autoTune
 * (key targetFps, default 240).
 */
public final class AutoTune {
    /** Incremented by AutoTuneFrameMixin on every rendered frame. */
    public static volatile long frames = 0;
    /** Read by AutoTuneWeatherMixin every frame; true hides rain and snow. */
    public static volatile boolean weatherHidden = false;

    private static long lastSampleNanos = 0;
    private static int level = 0;
    private static int stableAbove = 0;

    private static boolean saved = false;
    private static ParticlesMode origParticles = ParticlesMode.ALL;
    private static CloudRenderMode origClouds = CloudRenderMode.FANCY;

    private AutoTune() {}

    public static void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.options == null) {
            if (saved) restore(client);
            level = 0;
            stableAbove = 0;
            lastSampleNanos = 0;
            frames = 0;
            return;
        }
        long now = System.nanoTime();
        if (lastSampleNanos == 0) {
            lastSampleNanos = now;
            return;
        }
        double elapsed = (now - lastSampleNanos) / 1_000_000_000.0;
        if (elapsed < 1.0) return;
        int fps = (int) (frames / elapsed);
        frames = 0;
        lastSampleNanos = now;

        Glide.State cfg = Glide.State.CURRENT;
        if (!cfg.enabled || !cfg.on("autoTune") || fps <= 1) return;

        int target = Math.max(30, (int) cfg.setting("autoTune", "targetFps", 240));
        int desired = 0;
        if (fps < target * 0.50) desired = 3;
        else if (fps < target * 0.75) desired = 2;
        else if (fps < target * 0.90) desired = 1;

        if (desired == 0 && level > 0) {
            // require three stable samples before giving anything back
            if (++stableAbove < 3) return;
            stableAbove = 0;
        } else {
            stableAbove = 0;
        }

        if (desired != level) {
            level = desired;
            apply(client, cfg);
            notifyChange(client, fps, target);
        }
    }

    private static void apply(MinecraftClient client, Glide.State cfg) {
        var options = client.options;
        if (!saved) {
            origParticles = options.getParticles().getValue();
            origClouds = options.getCloudRenderMode().getValue();
            saved = true;
        }
        options.getParticles().setValue(level >= 3 ? ParticlesMode.MINIMAL
                : level >= 2 ? ParticlesMode.DECREASED : origParticles);
        options.getCloudRenderMode().setValue(level >= 2 ? CloudRenderMode.FAST : origClouds);
        weatherHidden = level >= 2;
    }

    private static void restore(MinecraftClient client) {
        var options = client.options;
        options.getParticles().setValue(origParticles);
        options.getCloudRenderMode().setValue(origClouds);
        weatherHidden = false;
        saved = false;
    }

    private static void notifyChange(MinecraftClient client, int fps, int target) {
        if (client.player == null) return;
        String msg = level == 0
                ? String.format("CarbonBoost: back to normal (%d FPS)", fps)
                : String.format("CarbonBoost L%d: trimmed settings to hold %d FPS", level, target);
        client.player.sendMessage(Text.literal(msg), true);
    }
}