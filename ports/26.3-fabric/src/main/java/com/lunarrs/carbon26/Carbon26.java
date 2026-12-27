package com.lunarrs.carbon26;

import com.lunarrs.carbon.Config;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/** Carbon for Minecraft 26.3 (Fabric, Mojang names, SDL input). */
public class Carbon26 implements ClientModInitializer {
    /** The config holds GLFW codes; 26.x input uses SDL scancodes. */
    public static int toSdlKey(int glfw) {
        return switch (glfw) {
            case 345 -> 228; // right ctrl
            case 347, 260 -> 73; // insert
            case 96 -> 53;   // backquote
            case 290, 298 -> 66; // F9
            case 320 -> 98;  // numpad 0
            default -> 229;  // right shift
        };
    }

    @Override
    public void onInitializeClient() {
        Config.load(FabricLoader.getInstance().getGameDir().resolve("config").toFile());
    }
}
