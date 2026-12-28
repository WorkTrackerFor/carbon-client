package com.lunarrs.ui;

/** What a Minecraft port provides. All coordinates are real screen pixels. */
public interface Canvas {
    /** The atlas is carbonui/atlas.png on the classpath. */
    int ATLAS_W = 1024, ATLAS_H = 2048;

    void fill(int x1, int y1, int x2, int y2, int argb);

    /** Draws the w*h atlas region at (u, v), unscaled, tinted by argb. */
    void image(int x, int y, int u, int v, int w, int h, int argb);
}
