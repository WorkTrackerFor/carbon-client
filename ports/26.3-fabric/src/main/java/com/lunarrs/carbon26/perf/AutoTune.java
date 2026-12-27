package com.lunarrs.carbon26.perf;

import com.lunarrs.carbon.Config;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ParticleStatus;

/**
 * CarbonBoost Autotune for 26.3 - the "autoTune" module.
 *
 * Samples FPS once per second (frames counted in GameRendererMixin) and walks
 * client-side settings down until the target FPS is held:
 *
 *   L0  everything as the player set it
 *   L1  particles decreased
 *   L2  L1 + rain/snow hidden + clouds fast
 *   L3  L2 + particles minimal
 *
 * Deliberately NO view/simulation-distance changes: those reload chunks and
 * stutter mid-game. Escalation is instant; recovery needs three consecutive
 * good samples so it does not oscillate. Original values are restored when
 * the module is switched off or the player leaves the world.
 */
public final class AutoTune {
    /** Incremented by GameRendererMixin on every rendered frame. */
    public static volatile long frames = 0;
    /** Read by WeatherEffectRendererMixin every frame; true hides rain and snow. */
    public static volatile boolean weatherHidden = false;

    private static long lastSampleNanos = 0;
    private static int level = 0;
    private static int stableAbove = 0;

    private static boolean saved = false;
    private static ParticleStatus origParticles = ParticleStatus.ALL;
    private static CloudStatus origClouds = CloudStatus.FANCY;

    private AutoTune() {}

    public static void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) return;
        if (mc.level == null || mc.player == null) {
            if (saved) restore(mc);
            reset();
            return;
        }
        Config cfg = Config.CURRENT;
        if (!cfg.enabled() || !cfg.on("autoTune")) {
            if (saved) restore(mc);
            reset();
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
        if (fps <= 1) return;

        int target = Math.max(60, Math.min(2000, (int) cfg.setting("autoTune", "targetFps", 240)));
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
            apply(mc);
            notifyChange(mc, fps, target);
        }
    }

    private static void reset() {
        level = 0;
        stableAbove = 0;
        lastSampleNanos = 0;
        frames = 0;
        weatherHidden = false;
    }

    private static void apply(Minecraft mc) {
        var options = mc.options;
        if (!saved) {
            origParticles = options.particles().get();
            origClouds = options.cloudStatus().get();
            saved = true;
        }
        options.particles().set(level >= 3 ? ParticleStatus.MINIMAL
                : level >= 2 ? ParticleStatus.DECREASED : origParticles);
        options.cloudStatus().set(level >= 2 ? CloudStatus.FAST : origClouds);
        weatherHidden = level >= 2;
    }

    private static void restore(Minecraft mc) {
        var options = mc.options;
        options.particles().set(origParticles);
        options.cloudStatus().set(origClouds);
        weatherHidden = false;
        saved = false;
    }

    private static void notifyChange(Minecraft mc, int fps, int target) {
        if (mc.player == null) return;
        String msg = level == 0
                ? String.format("CarbonBoost: back to normal (%d FPS)", fps)
                : String.format("CarbonBoost L%d: trimmed settings to hold %d FPS", level, target);
        mc.player.sendOverlayMessage(Component.literal(msg));
    }
}
