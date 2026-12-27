package com.lunarrs.carbon;

/** The only drawing calls the shared UI needs; each Minecraft port implements them. */
public interface Painter {
    void fill(int x1, int y1, int x2, int y2, int argb);
    void text(String s, int x, int y, int argb);
    int width(String s);
}
