package dev.cat;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

/**
 * One sitting / lying style. Angles are in degrees as [x, y, z]; a part that is left out (null) is not touched.
 * "y" lowers the whole model in pixels (16 px = 1 block) and is ignored when the server has the player seated on a seat entity.
 * Loaded from config/cat-poses.json, built in, or sent by the Cat server plugin.
 */
public class PoseDef {
    public String id = "";
    public String name = "";
    public boolean lay;
    public float y;
    public float[] head, body, rightArm, leftArm, rightLeg, leftLeg;

    public PoseDef() {}

    public PoseDef(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String label() {
        return name == null || name.isBlank() ? id : name;
    }

    /** Bends the model into this pose. Called after the normal animation, so it wins. */
    public void apply(HumanoidModel<?> m, boolean mounted) {
        if (lay) return; // lying uses the vanilla sleeping pose
        set(m.rightArm, rightArm);
        set(m.leftArm, leftArm);
        set(m.rightLeg, rightLeg);
        set(m.leftLeg, leftLeg);
        set(m.body, body);
        if (head != null && head.length >= 3) {
            // the head keeps looking where you look; the angles here are added on top
            m.head.xRot += rad(head[0]);
            m.head.yRot += rad(head[1]);
            m.head.zRot += rad(head[2]);
            m.hat.xRot = m.head.xRot;
            m.hat.yRot = m.head.yRot;
            m.hat.zRot = m.head.zRot;
        }
        if (y != 0f && !mounted) m.root().y += y;
    }

    private static void set(ModelPart p, float[] r) {
        if (r == null || r.length < 3) return;
        p.xRot = rad(r[0]);
        p.yRot = rad(r[1]);
        p.zRot = rad(r[2]);
    }

    private static float rad(float deg) {
        return deg * ((float) Math.PI / 180f);
    }

    /** Keeps numbers sane (used for poses that come from the network or a hand-edited file). */
    public PoseDef sanitized() {
        PoseDef d = new PoseDef(id == null ? "" : id.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_\\-]", ""),
                name == null ? "" : (name.length() > 32 ? name.substring(0, 32) : name));
        d.lay = lay;
        d.y = Math.max(-16f, Math.min(16f, y));
        d.head = clean(head);
        d.body = clean(body);
        d.rightArm = clean(rightArm);
        d.leftArm = clean(leftArm);
        d.rightLeg = clean(rightLeg);
        d.leftLeg = clean(leftLeg);
        return d;
    }

    private static float[] clean(float[] a) {
        if (a == null || a.length < 3) return null;
        float[] o = new float[3];
        for (int i = 0; i < 3; i++) {
            float v = a[i];
            o[i] = Float.isFinite(v) ? Math.max(-360f, Math.min(360f, v)) : 0f;
        }
        return o;
    }
}
