package dev.cat;

import net.minecraft.client.gui.GuiGraphics;

/** Same look as Sixbell Studios: coloured themes, flat cards and a little animated scene behind the panel. */
public final class Theme {
    public static final int NONE = 0, EMBERS = 1, STARS = 2, SNOW = 3, RAIN = 4, FIREFLY = 5, BUBBLES = 6, DRIFT = 7;

    public record Def(String name, int accent, int accent2, int bgTop, int bgBot, int scene) {}

    public static final Def[] THEMES = {
            new Def("Inferno", 0xFFFF7A1A, 0xFFFFC53D, 0xFF2A140A, 0xFF120905, EMBERS),
            new Def("Midnight", 0xFF8B5CF6, 0xFF22D3EE, 0xFF141733, 0xFF090B1A, STARS),
            new Def("Emerald", 0xFF34D399, 0xFFA3E635, 0xFF0C2018, 0xFF06110C, RAIN),
            new Def("Frost", 0xFF38BDF8, 0xFFE0F2FE, 0xFF0F2233, 0xFF08121C, SNOW),
            new Def("Sakura", 0xFFF472B6, 0xFFFBCFE8, 0xFF2A1220, 0xFF150A10, SNOW),
            new Def("Luxe Gold", 0xFFFBBF24, 0xFFFDE68A, 0xFF241C0A, 0xFF110D04, STARS),
            new Def("Synthwave", 0xFFEC4899, 0xFF22D3EE, 0xFF241038, 0xFF0F0618, STARS),
            new Def("Firefly Forest", 0xFFBEF264, 0xFFFDE68A, 0xFF0F1E12, 0xFF060E08, FIREFLY),
            new Def("Ocean Breeze", 0xFF2DD4BF, 0xFF7DD3FC, 0xFF0B2230, 0xFF050F17, BUBBLES),
            new Def("Desert Dune", 0xFFFBBF24, 0xFFFB923C, 0xFF2A2010, 0xFF140F07, DRIFT),
            new Def("Blood Moon", 0xFFEF4444, 0xFFFB923C, 0xFF2A0C0C, 0xFF120505, EMBERS),
            new Def("Noir", 0xFFE5E7EB, 0xFF9CA3AF, 0xFF1A1A1A, 0xFF0A0A0A, NONE),
    };

    public static int ACCENT, ACCENT2, BG_TOP, BG_BOT, PANEL_BORDER, CARD_TOP, CARD_BOT, CARD_BORDER, FIELD, SCENE;

    public static final int TEXT = 0xFFF1F2F8;
    public static final int MUTED = 0xFF9096AE;
    public static final int GREEN = 0xFF34D399;
    public static final int RED = 0xFFF87171;

    static {
        apply(1);
    }

    private Theme() {}

    public static void apply(int idx) {
        Def d = THEMES[Math.floorMod(idx, THEMES.length)];
        ACCENT = d.accent();
        ACCENT2 = d.accent2();
        BG_TOP = d.bgTop();
        BG_BOT = d.bgBot();
        SCENE = d.scene();
        PANEL_BORDER = mix(BG_TOP, ACCENT, 0.3);
        CARD_TOP = mix(BG_TOP, 0xFFFFFFFF, 0.07);
        CARD_BOT = mix(BG_BOT, 0xFFFFFFFF, 0.03);
        CARD_BORDER = mix(BG_TOP, ACCENT, 0.28);
        FIELD = mix(BG_BOT, 0xFF000000, 0.4);
    }

    public static String name(int idx) {
        return THEMES[Math.floorMod(idx, THEMES.length)].name();
    }

    public static int a(int rgb, int alpha) {
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    public static int mix(int c1, int c2, double t) {
        t = Math.max(0, Math.min(1, t));
        int al = (int) (((c1 >>> 24) & 255) * (1 - t) + ((c2 >>> 24) & 255) * t);
        int r = (int) (((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
        int g = (int) (((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
        int b = (int) ((c1 & 255) * (1 - t) + (c2 & 255) * t);
        return (al << 24) | (r << 16) | (g << 8) | b;
    }

    public static void hGradient(GuiGraphics g, int x, int y, int w, int h, int c1, int c2) {
        int seg = Math.max(2, (w + 59) / 60);
        for (int i = 0; i < w; i += seg) {
            int sw = Math.min(seg, w - i);
            g.fill(x + i, y, x + i + sw, y + h, mix(c1, c2, w <= 1 ? 0 : (double) i / (w - 1)));
        }
    }

    /** Rectangle with a 1px border and clipped corners. */
    public static void box(GuiGraphics g, int x, int y, int w, int h, int border, int fill) {
        g.fill(x + 1, y, x + w - 1, y + h, border);
        g.fill(x, y + 1, x + w, y + h - 1, border);
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, fill);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, fill);
    }

    public static void card(GuiGraphics g, int x, int y, int w, int h) {
        box(g, x, y, w, h, CARD_BORDER, CARD_BOT);
        g.fillGradient(x + 2, y + 2, x + w - 2, y + h - 2, CARD_TOP, CARD_BOT);
    }

    /** Animated background scene drawn inside the given rectangle. */
    public static void scene(GuiGraphics g, int x, int y, int w, int h) {
        if (SCENE == NONE || w < 20 || h < 20) return;
        long now = System.currentTimeMillis();
        for (int i = 0; i < 40; i++) {
            double seed = (i * 7919 % 1000) / 1000.0;
            double seed2 = (i * 104729 % 1000) / 1000.0;
            int px = x + 3 + (int) (seed * (w - 6));
            switch (SCENE) {
                case EMBERS -> {
                    double sp = 0.012 + seed2 * 0.02;
                    double prog = ((now * sp / h) + seed * 3) % 1.0;
                    int py = y + h - 3 - (int) (prog * (h - 6));
                    int sway = (int) (Math.sin(now / 900.0 + i) * 4);
                    int al = (int) (0x70 * Math.sin(prog * Math.PI));
                    g.fill(px + sway, py, px + sway + 2, py + 2, a(i % 3 == 0 ? ACCENT2 : ACCENT, Math.max(0, al)));
                }
                case STARS -> {
                    int py = y + 3 + (int) (seed2 * (h - 6));
                    int al = (int) (0x18 + 0x50 * (0.5 + 0.5 * Math.sin(now / 700.0 + i * 1.7)));
                    g.fill(px, py, px + 1, py + 1, a(i % 4 == 0 ? ACCENT2 : 0xFFFFFF, al));
                }
                case SNOW -> {
                    double sp = 0.006 + seed2 * 0.01;
                    double prog = ((now * sp / h) + seed * 5) % 1.0;
                    int py = y + 3 + (int) (prog * (h - 6));
                    int sway = (int) (Math.sin(now / 1200.0 + i) * 5);
                    g.fill(px + sway, py, px + sway + 2, py + 2, a(i % 2 == 0 ? ACCENT2 : 0xFFFFFF, 0x55));
                }
                case RAIN -> {
                    double sp = 0.03 + seed2 * 0.03;
                    double prog = ((now * sp / h) + seed * 7) % 1.0;
                    int py = y + 3 + (int) (prog * (h - 12));
                    g.fillGradient(px, py, px + 1, py + 7, a(ACCENT, 0x00), a(ACCENT, 0x50));
                }
                case FIREFLY -> {
                    int fx = px + (int) (Math.sin(now / 1600.0 + i * 2.1) * 10);
                    int fy = y + 3 + (int) (seed2 * (h - 6) + Math.cos(now / 1900.0 + i) * 8);
                    fx = Math.max(x + 1, Math.min(x + w - 3, fx));
                    fy = Math.max(y + 1, Math.min(y + h - 3, fy));
                    int al = (int) (0x20 + 0x70 * (0.5 + 0.5 * Math.sin(now / 500.0 + i * 1.3)));
                    g.fill(fx, fy, fx + 2, fy + 2, a(i % 3 == 0 ? ACCENT2 : ACCENT, al));
                }
                case BUBBLES -> {
                    double sp = 0.010 + seed2 * 0.014;
                    double prog = ((now * sp / h) + seed * 3) % 1.0;
                    int py = y + h - 4 - (int) (prog * (h - 8));
                    int sway = (int) (Math.sin(now / 1100.0 + i * 1.3) * 6);
                    int al = (int) (0x60 * Math.sin(prog * Math.PI));
                    int sz = 2 + (i % 3);
                    g.fill(px + sway, py, px + sway + sz, py + sz, a(i % 3 == 0 ? ACCENT2 : ACCENT, Math.max(0, al)));
                }
                case DRIFT -> {
                    double sp = 0.008 + seed2 * 0.012;
                    double prog = ((now * sp / w) + seed * 4) % 1.0;
                    int dx = x + 3 + (int) (prog * (w - 6));
                    int py = y + 3 + (int) (seed2 * (h - 6)) + (int) (Math.sin(now / 1400.0 + i) * 4);
                    int al = (int) (0x60 * Math.sin(prog * Math.PI));
                    g.fill(dx, py, dx + 2, py + 1, a(i % 2 == 0 ? ACCENT2 : ACCENT, Math.max(0, al)));
                }
                default -> {
                }
            }
        }
    }
}
