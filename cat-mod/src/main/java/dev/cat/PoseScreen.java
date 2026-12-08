package dev.cat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * /cat config - see a pose on your own player while you edit it, and make your own poses.
 * Saved poses go to config/cat-poses.json. A pose with the same id as a built-in one (sit, cross...) replaces it.
 */
public class PoseScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private record Slider(int x, int y, int w, float min, float max, Consumer<Float> set) {}

    private static final String[] PARTS = {"Head", "Body", "R arm", "L arm", "R leg", "L leg"};

    private final Screen parent;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Slider> sliders = new ArrayList<>();
    private Slider active;

    private int px, py, pw, ph, cx, cy, cw, ch;
    private int listScroll;
    private int part = 4;

    private PoseDef cur;
    private EditBox nameBox, idBox;
    private String status = "";

    // what the preview replaced, so closing the screen puts everything back
    private PoseDef oldSelf;
    private boolean oldMounted;

    public PoseScreen(Screen parent) {
        super(Component.literal("Cat poses"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        pw = Math.min(540, width - 16);
        ph = Math.min(320, height - 16);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        cx = px + 10;
        cy = py + 34;
        cw = pw - 20;
        ch = ph - 34 - 30;

        if (cur == null) {
            oldSelf = Poses.selfDef;
            oldMounted = Poses.selfMounted;
            PoseDef start = Poses.get("sit");
            cur = start != null ? Poses.copyOf(start) : blank("custom1");
        }

        int ex = editX();
        int ew = editW();
        nameBox = field(ex + 6, cy + 11, ew / 2 - 14, "Name", cur.name, s -> cur.name = s);
        idBox = field(ex + ew / 2 + 6, cy + 11, ew / 2 - 14, "id (no spaces)", cur.id, s -> cur.id = s);
        refreshPreview();
    }

    private EditBox field(int x, int y, int w, String hint, String value, Consumer<String> onChange) {
        EditBox b = new EditBox(font, x, y, w, 12, Component.literal(hint));
        b.setBordered(false);
        b.setMaxLength(32);
        b.setHint(Component.literal(hint).withColor(0x707690));
        b.setValue(value == null ? "" : value);
        b.setResponder(onChange);
        addRenderableWidget(b);
        return b;
    }

    private int listX() {
        return cx + 8;
    }

    private int listW() {
        return 112;
    }

    private int previewX() {
        return listX() + listW() + 8;
    }

    private int previewW() {
        return 130;
    }

    private int editX() {
        return previewX() + previewW() + 8;
    }

    private int editW() {
        return cx + cw - 8 - editX();
    }

    private static PoseDef blank(String id) {
        PoseDef d = new PoseDef(id, "My pose");
        d.y = 10f;
        d.rightLeg = new float[]{-81, 18, 4.5f};
        d.leftLeg = new float[]{-81, -18, -4.5f};
        d.rightArm = new float[]{-36, 0, 0};
        d.leftArm = new float[]{-36, 0, 0};
        return d;
    }

    // ---- preview ----

    /** Shows the pose on your own player (in this screen, and in third person while it is open). */
    private void refreshPreview() {
        Poses.selfMounted = false;
        Poses.selfDef = cur.lay ? null : cur.sanitized();
    }

    @Override
    public void removed() {
        Poses.selfDef = oldSelf;
        Poses.selfMounted = oldMounted;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        // drawn by hand in render()
    }

    // ---- parts ----

    private float[] getPart(int i) {
        return switch (i) {
            case 0 -> cur.head;
            case 1 -> cur.body;
            case 2 -> cur.rightArm;
            case 3 -> cur.leftArm;
            case 4 -> cur.rightLeg;
            default -> cur.leftLeg;
        };
    }

    private void setPart(int i, float[] v) {
        switch (i) {
            case 0 -> cur.head = v;
            case 1 -> cur.body = v;
            case 2 -> cur.rightArm = v;
            case 3 -> cur.leftArm = v;
            case 4 -> cur.rightLeg = v;
            default -> cur.leftLeg = v;
        }
        refreshPreview();
    }

    private void setAxis(int i, int axis, float v) {
        float[] a = getPart(i);
        if (a == null) return;
        float[] n = a.clone();
        n[axis] = Math.round(Math.max(-180f, Math.min(180f, v)) * 2f) / 2f;
        setPart(i, n);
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

    /** A row: label, draggable bar, - and + buttons and the number. */
    private void sliderRow(GuiGraphics g, int x, int y, int w, String label, float min, float max, float value, float step,
                           int mx, int my, Consumer<Float> set) {
        text(g, label, x, y + 4, Theme.ACCENT2);
        int tx = x + 14;
        int tw = w - 14 - 16 - 40 - 16 - 8;
        Theme.box(g, tx, y + 5, tw, 6, Theme.CARD_BORDER, Theme.FIELD);
        float t = (value - min) / (max - min);
        t = Math.max(0f, Math.min(1f, t));
        int knob = tx + Math.round(t * (tw - 6));
        g.fill(tx + 1, y + 6, knob + 3, y + 10, Theme.a(Theme.ACCENT, 0xB0));
        Theme.box(g, knob, y + 2, 6, 12, Theme.ACCENT2, Theme.mix(Theme.BG_TOP, Theme.ACCENT, 0.6));
        Slider sl = new Slider(tx, y, tw, min, max, set);
        sliders.add(sl);
        hits.add(new Hit(tx - 2, y, tw + 4, 16, () -> {
            active = sl;
            dragTo(sl, mx);
        }));
        int bx = tx + tw + 4;
        button(g, bx, y, 16, 16, "-", false, false, mx, my, () -> set.accept(Math.max(min, value - step)));
        String v = fmt(value);
        text(g, v, bx + 16 + (40 - font.width(v)) / 2, y + 4, Theme.TEXT);
        button(g, bx + 16 + 40, y, 16, 16, "+", false, false, mx, my, () -> set.accept(Math.min(max, value + step)));
    }

    private void dragTo(Slider sl, double mx) {
        float t = (float) ((mx - sl.x() - 3) / Math.max(1, sl.w() - 6));
        t = Math.max(0f, Math.min(1f, t));
        sl.set().accept(sl.min() + t * (sl.max() - sl.min()));
    }

    private static String fmt(float v) {
        return v == Math.rint(v) ? String.valueOf((int) v) : String.format(Locale.ROOT, "%.1f", v);
    }

    // ---- main render ----

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        hits.clear();
        sliders.clear();

        // keep dragging a bar while the mouse button is held
        if (active != null) {
            if (minecraft.mouseHandler.isLeftPressed()) dragTo(active, mx);
            else active = null;
        }

        g.fill(0, 0, width, height, 0xA0000000);
        Theme.box(g, px, py, pw, ph, Theme.PANEL_BORDER, Theme.BG_BOT);
        g.fillGradient(px + 2, py + 2, px + pw - 2, py + ph - 2, Theme.BG_TOP, Theme.BG_BOT);
        Theme.scene(g, px + 2, py + 2, pw - 4, ph - 4);

        text(g, "CAT", px + 12, py + 9, Theme.ACCENT2);
        text(g, "Pose editor - see it on you while you edit", px + 12 + font.width("CAT") + 8, py + 9, Theme.MUTED);
        Theme.hGradient(g, px + 10, py + 24, pw - 20, 2, Theme.ACCENT, Theme.a(Theme.ACCENT2, 0x20));

        Theme.card(g, cx, cy, cw, ch);
        drawList(g, mx, my);
        drawPreview(g, mx, my);
        drawEditor(g, mx, my);

        // footer
        int by = py + ph - 24;
        int right = px + pw - 10;
        button(g, right - 60, by, 60, 16, "Done", false, false, mx, my, this::onClose);
        button(g, right - 60 - 6 - 70, by, 70, 16, "Save & use", false, true, mx, my, () -> save(true));
        button(g, right - 60 - 6 - 70 - 6 - 50, by, 50, 16, "Save", false, true, mx, my, () -> save(false));
        button(g, right - 60 - 6 - 70 - 6 - 50 - 6 - 80, by, 80, 16, "Copy YAML", false, false, mx, my, this::copyYaml);
        text(g, fit(status, right - 60 - 6 - 70 - 6 - 50 - 6 - 80 - 12 - (px + 12)), px + 12, by + 4, Theme.MUTED);

        fieldBg(g, nameBox);
        fieldBg(g, idBox);
        super.render(g, mx, my, delta);
    }

    // ---- left: list of poses ----

    private void drawList(GuiGraphics g, int mx, int my) {
        int x = listX(), w = listW();
        text(g, "Poses", x, cy + 8, Theme.ACCENT2);
        List<String> ids = Poses.ids();
        int top = cy + 22;
        int visible = Math.max(1, (ch - 22 - 26) / 17);
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, ids.size() - visible)));
        String curId = cur.id == null ? "" : cur.id.toLowerCase(Locale.ROOT);
        for (int i = 0; i < visible && i + listScroll < ids.size(); i++) {
            String id = ids.get(i + listScroll);
            int y = top + i * 17;
            boolean sel = id.equals(curId);
            String tag = Poses.isServerPose(id) ? "srv" : Poses.isLocal(id) ? "mine" : "";
            Theme.box(g, x, y, w, 15, sel ? Theme.ACCENT : Theme.CARD_BORDER,
                    sel ? Theme.mix(Theme.BG_TOP, Theme.ACCENT, 0.4) : Theme.mix(Theme.BG_TOP, Theme.BG_BOT, 0.5));
            text(g, fit(id, w - 8 - (tag.isEmpty() ? 0 : font.width(tag) + 4)), x + 4, y + 4, Theme.TEXT);
            if (!tag.isEmpty()) text(g, tag, x + w - 4 - font.width(tag), y + 4, Theme.MUTED);
            hits.add(new Hit(x, y, w, 15, () -> select(id)));
        }
        if (ids.size() > visible) text(g, "(scroll)", x, cy + ch - 36, Theme.MUTED);

        int by = cy + ch - 20;
        button(g, x, by, 52, 16, "New", false, false, mx, my, this::newPose);
        boolean canRemove = Poses.isLocal(curId);
        String lbl = Poses.isBuiltIn(curId) ? "Reset" : "Delete";
        button(g, x + 58, by, 54, 16, lbl, false, false, mx, my, () -> {
            if (!canRemove) {
                status = "Nothing of yours to " + lbl.toLowerCase(Locale.ROOT) + ".";
                return;
            }
            Poses.removeLocal(curId);
            Poses.saveLocal();
            status = lbl.equals("Reset") ? "Back to the built-in " + curId + "." : "Deleted " + curId + ".";
            PoseDef again = Poses.get(curId);
            if (again != null) select(curId);
            else select("sit");
        });
    }

    private void select(String id) {
        PoseDef d = Poses.get(id);
        if (d == null) return;
        cur = Poses.copyOf(d);
        nameBox.setValue(cur.name == null ? "" : cur.name);
        idBox.setValue(cur.id == null ? "" : cur.id);
        // setValue triggers the responders, which write back the same text
        refreshPreview();
        status = Poses.isServerPose(id) ? "This pose comes from the server. The server's version wins while you are on it." : "";
    }

    private void newPose() {
        int n = 1;
        while (Poses.get("custom" + n) != null) n++;
        cur = blank("custom" + n);
        nameBox.setValue(cur.name);
        idBox.setValue(cur.id);
        refreshPreview();
        status = "New pose. Change it, then press Save.";
    }

    // ---- middle: preview ----

    private void drawPreview(GuiGraphics g, int mx, int my) {
        int x = previewX(), w = previewW();
        text(g, "Preview", x, cy + 8, Theme.ACCENT2);
        int top = cy + 22, h = ch - 22 - 8;
        Theme.box(g, x, top, w, h, Theme.CARD_BORDER, Theme.FIELD);
        if (cur.lay) {
            text(g, "Lay down uses the", x + 8, top + 12, Theme.MUTED);
            text(g, "normal sleeping pose.", x + 8, top + 22, Theme.MUTED);
            text(g, "Press Save & use to", x + 8, top + 40, Theme.MUTED);
            text(g, "try it in the world.", x + 8, top + 50, Theme.MUTED);
        } else if (minecraft.player != null) {
            int scale = Math.max(20, Math.min(56, h / 3));
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + 2, top + 2, x + w - 2, top + h - 2,
                    scale, 0.0625f, mx, my, minecraft.player);
        } else {
            text(g, "Join a world to", x + 8, top + 12, Theme.MUTED);
            text(g, "see the preview.", x + 8, top + 22, Theme.MUTED);
        }
    }

    // ---- right: editor ----

    private void drawEditor(GuiGraphics g, int mx, int my) {
        int ex = editX(), ew = editW();
        int y = cy + 8;
        text(g, "Name", ex + 2, y - 1 + 0, Theme.ACCENT2);
        text(g, "Id", ex + ew / 2 + 2, y - 1 + 0, Theme.ACCENT2);
        y = cy + 30;

        text(g, "Lay down (flat)", ex + 2, y + 3, Theme.TEXT);
        toggle(g, ex + ew - 34, y, cur.lay, mx, my, () -> {
            cur.lay = !cur.lay;
            refreshPreview();
        });
        y += 20;
        if (cur.lay) {
            text(g, "Lay poses can't be bent - the game's sleeping pose is used.", ex + 2, y + 2, Theme.MUTED);
            return;
        }

        sliderRow(g, ex + 2, y, ew - 4, "Y", 0f, 16f, Math.max(0f, cur.y), 1f, mx, my, v -> {
            cur.y = Math.round(v);
            refreshPreview();
        });
        text(g, "lower body (px)", ex + 2 + 14, y + 17, Theme.MUTED);
        y += 28;

        // part picker: two rows of three
        int bw = (ew - 4 - 8) / 3;
        for (int i = 0; i < PARTS.length; i++) {
            final int idx = i;
            int bx = ex + 2 + (i % 3) * (bw + 4);
            int byy = y + (i / 3) * 18;
            String label = PARTS[i] + (getPart(i) != null ? " *" : "");
            button(g, bx, byy, bw, 16, label, part == i, false, mx, my, () -> part = idx);
        }
        y += 40;

        float[] a = getPart(part);
        text(g, PARTS[part] + (part == 0 ? " (added to where you look)" : ""), ex + 2, y + 3, Theme.ACCENT2);
        toggle(g, ex + ew - 34, y, a != null, mx, my, () -> setPart(part, a != null ? null : new float[]{0, 0, 0}));
        y += 20;
        if (a == null) {
            text(g, "OFF = the game's normal animation is used.", ex + 2, y + 2, Theme.MUTED);
            return;
        }
        String[] axes = {"X", "Y", "Z"};
        for (int k = 0; k < 3; k++) {
            final int axis = k;
            sliderRow(g, ex + 2, y, ew - 4, axes[k], -180f, 180f, a[k], 1f, mx, my, v -> setAxis(part, axis, v));
            y += 19;
        }
    }

    // ---- save / copy ----

    private boolean checkId() {
        String id = cur.id == null ? "" : cur.id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "");
        if (id.isEmpty()) {
            status = "Give the pose an id first (letters and numbers).";
            return false;
        }
        cur.id = id;
        if (!idBox.getValue().equals(id)) idBox.setValue(id);
        return true;
    }

    private void save(boolean use) {
        if (!checkId()) return;
        Poses.putLocal(cur);
        Poses.saveLocal();
        status = "Saved " + cur.id + (Poses.isServerPose(cur.id) ? " (the server's own version still wins while you are on it)." : ".");
        if (use) {
            Poses.selfDef = oldSelf;
            Poses.selfMounted = oldMounted;
            Minecraft mc = Minecraft.getInstance();
            String id = cur.id;
            onClose();
            mc.execute(() -> Obeyer.poseById(id));
        }
    }

    private void copyYaml() {
        if (!checkId()) return;
        StringBuilder sb = new StringBuilder();
        sb.append("  ").append(cur.id).append(":\n");
        sb.append("    name: ").append(cur.name == null || cur.name.isBlank() ? cur.id : cur.name).append('\n');
        if (cur.lay) {
            sb.append("    lay: true\n");
        } else {
            if (cur.y != 0f) sb.append("    y: ").append(fmt(cur.y)).append('\n');
            yaml(sb, "head", cur.head);
            yaml(sb, "body", cur.body);
            yaml(sb, "right-arm", cur.rightArm);
            yaml(sb, "left-arm", cur.leftArm);
            yaml(sb, "right-leg", cur.rightLeg);
            yaml(sb, "left-leg", cur.leftLeg);
        }
        minecraft.keyboardHandler.setClipboard(sb.toString());
        status = "Copied. Paste it under 'poses:' in the plugin's config.yml.";
    }

    private static void yaml(StringBuilder sb, String key, float[] v) {
        if (v == null || v.length < 3) return;
        sb.append("    ").append(key).append(": [").append(fmt(v[0])).append(", ").append(fmt(v[1])).append(", ").append(fmt(v[2])).append("]\n");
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
        if (mx < previewX()) {
            listScroll = Math.max(0, listScroll + (sy > 0 ? -1 : 1));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
