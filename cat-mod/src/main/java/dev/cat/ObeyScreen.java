package dev.cat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The Obey panel: Friends / Commands / Settings tabs in the Sixbell Studios style. */
public class ObeyScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private static final String[] TABS = {"Friends", "Commands", "Settings"};
    private static int tab = 0;

    private final Screen parent;
    private final List<Hit> hits = new ArrayList<>();
    private int px, py, pw, ph, cx, cy, cw, ch;

    private EditBox addBox, phraseBox, argBox, prefixBox, sitBox, layBox, standBox;
    private String addText = "", phraseText = "", argText = "";
    private Action newAction = Action.COMMAND;
    private int onlineScroll, friendScroll, ruleScroll;

    public ObeyScreen(Screen parent) {
        super(Component.literal("Cat"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        pw = Math.min(460, width - 16);
        ph = Math.min(290, height - 16);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        cx = px + 10;
        cy = py + 58;
        cw = pw - 20;
        ch = ph - 58 - 28;

        int colW = (cw - 10) / 2;
        addBox = field(cx + colW + 10 + 8, cy + ch - 20, colW - 62, "Friend's name", addText, s -> addText = s);
        phraseBox = field(cx + 8, cy + ch - 20, 100, "when they say", phraseText, s -> phraseText = s);
        argBox = field(cx + 8 + 100 + 8 + 74 + 8, cy + ch - 20, Math.max(40, cw - 8 - 100 - 8 - 74 - 8 - 8 - 44 - 8), "command / text", argText, s -> argText = s);
        prefixBox = field(cx + cw - 8 - 120, cy + 8 + 20 * 3 + 5, 120, "none", ObeyConfig.prefix, s -> {
            ObeyConfig.prefix = s;
            ObeyConfig.save();
        });
        int bw = (cw - 16 - 16) / 3;
        int by = cy + 8 + 20 * 5 + 5;
        sitBox = field(cx + 8 + 8, by, bw - 16, "sit command", ObeyConfig.sitCmd, v -> {
            ObeyConfig.sitCmd = v;
            ObeyConfig.save();
        });
        layBox = field(cx + 8 + bw + 8 + 8, by, bw - 16, "lay command", ObeyConfig.layCmd, v -> {
            ObeyConfig.layCmd = v;
            ObeyConfig.save();
        });
        standBox = field(cx + 8 + 2 * (bw + 8) + 8, by, bw - 16, "stand command", ObeyConfig.standCmd, v -> {
            ObeyConfig.standCmd = v;
            ObeyConfig.save();
        });
        updateBoxes();
    }

    private EditBox field(int x, int y, int w, String hint, String value, java.util.function.Consumer<String> onChange) {
        EditBox b = new EditBox(font, x, y, w, 12, Component.literal(hint));
        b.setBordered(false);
        b.setMaxLength(60);
        b.setHint(Component.literal(hint).withColor(0x707690));
        b.setValue(value);
        b.setResponder(onChange);
        addRenderableWidget(b);
        return b;
    }

    private void updateBoxes() {
        addBox.visible = tab == 0;
        phraseBox.visible = tab == 1;
        argBox.visible = tab == 1 && newAction.needsArg;
        prefixBox.visible = tab == 2;
        sitBox.visible = tab == 2;
        layBox.visible = tab == 2;
        standBox.visible = tab == 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        // drawn by hand in render()
    }

    // ---- drawing helpers ----

    private void text(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(font, s, x, y, color);
    }

    private String fit(String s, int w) {
        return font.width(s) <= w ? s : font.plainSubstrByWidth(s, Math.max(0, w - font.width("..."))) + "...";
    }

    private boolean over(int x, int y, int w, int h, int mx, int my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, boolean selected, boolean accent, int mx, int my, Runnable run) {
        boolean hover = over(x, y, w, h, mx, my);
        int border, fill, color;
        if (accent) {
            border = Theme.mix(Theme.ACCENT, 0xFFFFFFFF, hover ? 0.25 : 0.0);
            fill = Theme.mix(Theme.BG_TOP, Theme.ACCENT, hover ? 0.75 : 0.6);
            color = 0xFFFFFFFF;
        } else if (selected) {
            border = Theme.ACCENT;
            fill = Theme.mix(Theme.BG_TOP, Theme.ACCENT, 0.45);
            color = 0xFFFFFFFF;
        } else {
            border = hover ? Theme.mix(Theme.CARD_BORDER, Theme.ACCENT, 0.7) : Theme.CARD_BORDER;
            fill = hover ? Theme.mix(Theme.BG_TOP, Theme.ACCENT, 0.16) : Theme.mix(Theme.BG_TOP, Theme.BG_BOT, 0.5);
            color = Theme.TEXT;
        }
        Theme.box(g, x, y, w, h, border, fill);
        String s = fit(label, w - 4);
        text(g, s, x + (w - font.width(s)) / 2, y + (h - 8) / 2, color);
        hits.add(new Hit(x, y, w, h, run));
    }

    /** ON / OFF pill. */
    private void toggle(GuiGraphics g, int x, int y, boolean on, int mx, int my, Runnable run) {
        boolean hover = over(x, y, 34, 14, mx, my);
        int border = on ? Theme.GREEN : Theme.CARD_BORDER;
        int fill = on ? Theme.mix(Theme.BG_BOT, Theme.GREEN, 0.35) : Theme.mix(Theme.BG_TOP, Theme.BG_BOT, 0.5);
        if (hover) border = Theme.mix(border, 0xFFFFFFFF, 0.3);
        Theme.box(g, x, y, 34, 14, border, fill);
        text(g, on ? "ON" : "OFF", x + (34 - font.width(on ? "ON" : "OFF")) / 2, y + 3, on ? 0xFFFFFFFF : Theme.MUTED);
        hits.add(new Hit(x, y, 34, 14, run));
    }

    private void fieldBg(GuiGraphics g, EditBox b) {
        if (!b.visible) return;
        Theme.box(g, b.getX() - 6, b.getY() - 3, b.getWidth() + 12, 18, b.isFocused() ? Theme.ACCENT : Theme.CARD_BORDER, Theme.FIELD);
    }

    // ---- main render ----

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        hits.clear();
        g.fill(0, 0, width, height, 0xA0000000);

        Theme.box(g, px, py, pw, ph, Theme.PANEL_BORDER, Theme.BG_BOT);
        g.fillGradient(px + 2, py + 2, px + pw - 2, py + ph - 2, Theme.BG_TOP, Theme.BG_BOT);
        Theme.scene(g, px + 2, py + 2, pw - 4, ph - 4);

        // header
        text(g, "CAT", px + 12, py + 9, Theme.ACCENT2);
        text(g, "Your friends say it, you do it", px + 12 + font.width("CAT") + 8, py + 9, Theme.MUTED);
        Theme.hGradient(g, px + 10, py + 24, pw - 20, 2, Theme.ACCENT, Theme.a(Theme.ACCENT2, 0x20));
        toggle(g, px + pw - 10 - 34, py + 8, ObeyConfig.enabled, mx, my, () -> {
            ObeyConfig.enabled = !ObeyConfig.enabled;
            ObeyConfig.save();
        });
        text(g, "Obeying", px + pw - 10 - 34 - 6 - font.width("Obeying"), py + 11, Theme.MUTED);

        // tabs
        int tx = px + 10;
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            int w = 78;
            button(g, tx, py + 32, w, 18, TABS[i], tab == i, false, mx, my, () -> {
                tab = idx;
                updateBoxes();
            });
            tx += w + 6;
        }

        Theme.card(g, cx, cy, cw, ch);
        switch (tab) {
            case 0 -> drawFriends(g, mx, my);
            case 1 -> drawRules(g, mx, my);
            default -> drawSettings(g, mx, my);
        }

        // footer
        text(g, fit("Last: " + Obeyer.last, pw - 100), px + 12, py + ph - 17, Theme.MUTED);
        button(g, px + pw - 10 - 60, py + ph - 24, 60, 16, "Done", false, true, mx, my, this::onClose);

        fieldBg(g, addBox);
        fieldBg(g, phraseBox);
        fieldBg(g, argBox);
        fieldBg(g, prefixBox);
        fieldBg(g, sitBox);
        fieldBg(g, layBox);
        fieldBg(g, standBox);
        super.render(g, mx, my, delta);
    }

    // ---- Friends ----

    private List<String> onlinePlayers() {
        List<String> names = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null || mc.player == null) return names;
        String me = mc.player.getName().getString();
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            String n = info.getProfile().name();
            if (n != null && !n.equalsIgnoreCase(me)) names.add(n);
        }
        names.sort(Comparator.comparing(String::toLowerCase));
        return names;
    }

    private void drawFriends(GuiGraphics g, int mx, int my) {
        int colW = (cw - 10) / 2;
        int lx = cx + 8, rx = cx + colW + 10 + 8;
        int innerW = colW - 16;
        int rowsTop = cy + 24;
        int rowsH = ch - 24 - 28;
        int visible = Math.max(1, rowsH / 18);

        // left: players on the server
        text(g, "Players online", lx, cy + 8, Theme.ACCENT2);
        List<String> online = onlinePlayers();
        onlineScroll = Math.max(0, Math.min(onlineScroll, Math.max(0, online.size() - visible)));
        if (online.isEmpty()) {
            text(g, "Nobody else is online.", lx, rowsTop + 4, Theme.MUTED);
            text(g, "Join a server, or type a", lx, rowsTop + 18, Theme.MUTED);
            text(g, "name on the right.", lx, rowsTop + 28, Theme.MUTED);
        }
        for (int i = 0; i < visible && i + onlineScroll < online.size(); i++) {
            String n = online.get(i + onlineScroll);
            int y = rowsTop + i * 18;
            boolean picked = ObeyConfig.isFriend(n);
            Theme.box(g, lx, y, innerW, 16, picked ? Theme.ACCENT : Theme.CARD_BORDER,
                    picked ? Theme.mix(Theme.BG_TOP, Theme.ACCENT, 0.3) : Theme.mix(Theme.BG_TOP, Theme.BG_BOT, 0.5));
            text(g, fit(n, innerW - 50), lx + 6, y + 4, Theme.TEXT);
            String tag = picked ? "Picked" : "Pick";
            text(g, tag, lx + innerW - 6 - font.width(tag), y + 4, picked ? Theme.GREEN : Theme.MUTED);
            hits.add(new Hit(lx, y, innerW, 16, () -> {
                if (picked) ObeyConfig.removeFriend(n);
                else ObeyConfig.addFriend(n);
            }));
        }
        if (online.size() > visible) {
            text(g, (onlineScroll + 1) + "-" + Math.min(online.size(), onlineScroll + visible) + " of " + online.size() + " (scroll)",
                    lx, cy + ch - 24, Theme.MUTED);
        }

        // right: picked friends
        text(g, "Obeying (" + ObeyConfig.friends.size() + ")", rx, cy + 8, Theme.ACCENT2);
        List<String> fr = new ArrayList<>(ObeyConfig.friends);
        friendScroll = Math.max(0, Math.min(friendScroll, Math.max(0, fr.size() - visible)));
        if (fr.isEmpty()) {
            text(g, "Nobody picked yet.", rx, rowsTop + 4, Theme.MUTED);
            text(g, "Click a player on the left.", rx, rowsTop + 18, Theme.MUTED);
        }
        for (int i = 0; i < visible && i + friendScroll < fr.size(); i++) {
            String n = fr.get(i + friendScroll);
            int y = rowsTop + i * 18;
            Theme.box(g, rx, y, innerW, 16, Theme.CARD_BORDER, Theme.mix(Theme.BG_TOP, Theme.BG_BOT, 0.5));
            text(g, fit(n, innerW - 30), rx + 6, y + 4, Theme.TEXT);
            button(g, rx + innerW - 16, y, 16, 16, "x", false, false, mx, my, () -> ObeyConfig.removeFriend(n));
        }

        // add by name
        button(g, rx + colW - 16 - 50, cy + ch - 22, 50, 16, "Add", false, true, mx, my, () -> {
            ObeyConfig.addFriend(addBox.getValue());
            addBox.setValue("");
        });
    }

    // ---- Commands ----

    private void drawRules(GuiGraphics g, int mx, int my) {
        int rowsTop = cy + 24;
        int rowsH = ch - 24 - 30;
        int visible = Math.max(1, rowsH / 18);
        List<Rule> rules = ObeyConfig.rules;
        ruleScroll = Math.max(0, Math.min(ruleScroll, Math.max(0, rules.size() - visible)));

        text(g, "When a picked friend says...", cx + 8, cy + 8, Theme.ACCENT2);
        String reset = "Reset";
        button(g, cx + cw - 8 - 44, cy + 5, 44, 14, reset, false, false, mx, my, () -> {
            ObeyConfig.rules = ObeyConfig.defaultRules();
            ObeyConfig.save();
        });

        int rw = cw - 16;
        int actionX = cx + 8 + 30 + (int) ((rw - 30) * 0.38);
        for (int i = 0; i < visible && i + ruleScroll < rules.size(); i++) {
            final Rule r = rules.get(i + ruleScroll);
            int y = rowsTop + i * 18;
            Theme.box(g, cx + 8, y, rw, 16, Theme.CARD_BORDER, Theme.mix(Theme.BG_TOP, Theme.BG_BOT, 0.5));
            toggle(g, cx + 10, y + 1, r.on, mx, my, () -> {
                r.on = !r.on;
                ObeyConfig.save();
            });
            text(g, fit(r.phrase, actionX - (cx + 8 + 40) - 6), cx + 8 + 40, y + 4, r.on ? Theme.TEXT : Theme.MUTED);
            text(g, fit(Obeyer.describe(r), cx + 8 + rw - 70 - actionX), actionX, y + 4, Theme.ACCENT2);
            button(g, cx + 8 + rw - 62, y, 40, 16, "Test", false, false, mx, my, () -> Obeyer.run(r, null));
            button(g, cx + 8 + rw - 18, y, 16, 16, "x", false, false, mx, my, () -> {
                ObeyConfig.rules.remove(r);
                ObeyConfig.save();
            });
        }
        if (rules.size() > visible) {
            text(g, "(scroll for more)", cx + cw - 8 - font.width("(scroll for more)"), cy + ch - 40 + 2, Theme.MUTED);
        }

        // add a rule
        int fy = cy + ch - 22;
        int actionBtnX = phraseBox.getX() + 100 + 8;
        button(g, actionBtnX, fy, 74, 16, newAction.label, false, false, mx, my, () -> {
            newAction = newAction.next();
            updateBoxes();
        });
        button(g, cx + cw - 8 - 44, fy, 44, 16, "Add", false, true, mx, my, () -> {
            String p = phraseBox.getValue().trim();
            if (p.isEmpty()) return;
            if (newAction.needsArg && argBox.getValue().isBlank()) return;
            ObeyConfig.rules.add(new Rule(p, newAction, newAction.needsArg ? argBox.getValue().trim() : ""));
            ObeyConfig.save();
            phraseBox.setValue("");
            argBox.setValue("");
        });
    }

    // ---- Settings ----

    private void drawSettings(GuiGraphics g, int mx, int my) {
        int x = cx + 8, right = cx + cw - 8;
        int y = cy + 8;

        text(g, "Read chat formatted by server plugins", x, y + 3, Theme.TEXT);
        toggle(g, right - 34, y, ObeyConfig.pluginChat, mx, my, () -> {
            ObeyConfig.pluginChat = !ObeyConfig.pluginChat;
            ObeyConfig.save();
        });
        y += 20;

        text(g, "Show a message above the hotbar when I obey", x, y + 3, Theme.TEXT);
        toggle(g, right - 34, y, ObeyConfig.notice, mx, my, () -> {
            ObeyConfig.notice = !ObeyConfig.notice;
            ObeyConfig.save();
        });
        y += 20;

        text(g, "Wait between orders", x, y + 3, Theme.TEXT);
        button(g, right - 120, y, 20, 14, "-", false, false, mx, my, () -> {
            ObeyConfig.cooldownMs = Math.max(0, ObeyConfig.cooldownMs - 500);
            ObeyConfig.save();
        });
        String cd = String.format("%.1fs", ObeyConfig.cooldownMs / 1000.0);
        text(g, cd, right - 96 + (52 - font.width(cd)) / 2, y + 3, Theme.ACCENT2);
        button(g, right - 20, y, 20, 14, "+", false, false, mx, my, () -> {
            ObeyConfig.cooldownMs = Math.min(10000, ObeyConfig.cooldownMs + 500);
            ObeyConfig.save();
        });
        y += 20;

        text(g, "Only obey messages starting with", x, y + 3, Theme.TEXT);
        y += 20;

        text(g, "Theme", x, y + 3, Theme.TEXT);
        button(g, right - 150, y, 20, 14, "<", false, false, mx, my, () -> setTheme(ObeyConfig.theme - 1));
        String tn = Theme.name(ObeyConfig.theme);
        text(g, tn, right - 126 + (106 - font.width(tn)) / 2, y + 3, Theme.ACCENT2);
        button(g, right - 20, y, 20, 14, ">", false, false, mx, my, () -> setTheme(ObeyConfig.theme + 1));
        y += 20;

        text(g, "Server commands (optional)", x, y + 3, Theme.ACCENT2);
        y += 20 + 20;

        text(g, "/sit, /lay and /stand also work when YOU type them. Server commands above are optional.", x, y, Theme.MUTED);
        text(g, "Other Cat users see you sit / lay too (F5 to see yourself). Everyone else sees a crouch.", x, y + 11, Theme.MUTED);
    }

    private void setTheme(int idx) {
        ObeyConfig.theme = Math.floorMod(idx, Theme.THEMES.length);
        Theme.apply(ObeyConfig.theme);
        ObeyConfig.save();
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            double mx = event.x(), my = event.y();
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (mx >= h.x() && mx < h.x() + h.w() && my >= h.y() && my < h.y() + h.h()) {
                    h.run().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int d = sy > 0 ? -1 : 1;
        if (tab == 0) {
            int colW = (cw - 10) / 2;
            if (mx < cx + colW + 5) onlineScroll = Math.max(0, onlineScroll + d);
            else friendScroll = Math.max(0, friendScroll + d);
            return true;
        }
        if (tab == 1) {
            ruleScroll = Math.max(0, ruleScroll + d);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public void onClose() {
        ObeyConfig.save();
        minecraft.setScreen(parent);
    }
}
