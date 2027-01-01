package com.oliver.oikos.client;

import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.PanellingBlock.Part;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.minecraft.core.Direction;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Bake the visible faces once per profile, sharing the result across all woods. */
final class PanellingMeshes extends FurnitureMeshes {
    // Shorten the field on the fitted side only. The fixed ranges protect
    // the skirting, central star and circular Gothic tracery from distortion.
    enum Head {
        NORMAL(0, 0, 0), HIDDEN(0, 0, 0),
        SINGLE(7.5f, 61, 61), SINGLE_GEORGIAN(7.5f, 58.56f, 58.56f),
        MODERN(3, 61, 61), GEORGIAN(27, 43, 58.56f), GOTHIC(0, 24, 61);

        private final float start, end, crown;

        Head(float start, float end, float crown) {
            this.start = start;
            this.end = end;
            this.crown = crown;
        }

        float fit(float y) {
            if (crown == 0 || y <= start / 64 || y == 1) return y;
            // The frieze begins at 48/64. Keep a narrow bead immediately below it.
            float t = y * 64, drop = crown - 46.5f;
            if (t < end) drop *= (t - start) / (end - start);
            if (t > crown + 1) drop *= (64 - t) / (63 - crown);
            return (t - drop) / 64;
        }
    }

    private record Profile(Mesh source, Direction growth, int layers, Head front, Head back) {}
    private final Map<Profile, Mesh> profiles = new ConcurrentHashMap<>();
    final RenderMaterial timber;

    // Multiface cells can use a different course on each wall. Index the
    // existing carvings once, independently of occupancy, thickness and wood.
    record Bay(Mesh body, Mesh left, Mesh right, Mesh joinLeft, Mesh joinRight, Head fitted) {}
    private final Map<String, Bay[][]> courses = new ConcurrentHashMap<>();

    Bay[][] courses(String style) {
        return courses.computeIfAbsent(style, key -> {
            var bays = new Bay[Part.values().length][4];
            for (var part : Part.values()) {
                var fitted = switch (part) {
                    case SINGLE -> key.equals("georgian") ? Head.SINGLE_GEORGIAN : Head.SINGLE;
                    case TOP, CROWN -> switch (key) {
                        case "georgian" -> Head.GEORGIAN;
                        case "gothic" -> Head.GOTHIC;
                        default -> Head.MODERN;
                    };
                    default -> Head.NORMAL;
                };
                String prefix = key + "/" + part.getSerializedName() + "/";
                for (int i = 0; i < 4; i++) {
                    bays[part.ordinal()][i] = new Bay(group(prefix + "body")[i],
                            group(prefix + "left")[i], group(prefix + "right")[i],
                            group(prefix + "join_left")[i], group(prefix + "join_right")[i], fitted);
                }
            }
            return bays;
        });
    }

    PanellingMeshes(Renderer renderer) {
        super(renderer, "/assets/oikos/panelling/meshes.bin.gz", null);
        timber = renderer.materialFinder().blendMode(BlendMode.SOLID).find();
    }

    Mesh sized(Mesh shape, Direction growth, int layers, Head front, Head back) {
        return profiles.computeIfAbsent(new Profile(shape, growth, layers, front, back), this::size);
    }

    static float woodRecess(float texels, int layers) {
        return PanellingBlock.recess(texels / 64, layers, false);
    }

    private Mesh size(Profile key) {
        var builder = renderer.meshBuilder();
        var out = builder.getEmitter();
        int dx = key.growth.getStepX(), dz = key.growth.getStepZ();
        float thickness = key.layers / 8f;
        float[] depth = new float[4];
        key.source.forEach(q -> {
            int back = 0;
            for (int i = 0; i < 4; i++) {
                depth[i] = .5f + (q.x(i) - .5f) * dx + (q.z(i) - .5f) * dz;
                if (depth[i] == 0) back++;
            }
            if (back == 4) return; // Omit the template's flat backing.
            if (back == 2) {
                // Each return joins the two profiles with one quad. At each
                // rear corner, the adjacent front corner supplies its recess.
                out.copyFrom(q).nominalFace(null);
                for (int i = 0; i < 4; i++) {
                    boolean rear = depth[i] == 0;
                    int corner = rear ? (depth[(i+1)&3] == 0 ? (i+3)&3 : (i+1)&3) : i;
                    float inset = PanellingBlock.recess(.25f - depth[corner], key.layers, false);
                    float target = rear ? (key.back == Head.HIDDEN ? 0 : inset) : thickness - (key.front == Head.HIDDEN ? 0 : inset);
                    shift(q, out, i, i, target - depth[i], dx, dz, rear ? key.back : key.front);
                }
                finishFace(out, true);
                out.emit();
                return;
            }
            if (key.front != Head.HIDDEN) carve(q, out, depth, dx, dz, thickness, key.layers, false, key.front);
            if (key.back != Head.HIDDEN) carve(q, out, depth, dx, dz, thickness, key.layers, true, key.back);
        });
        return builder.build();
    }

    private static void carve(QuadView q, QuadEmitter out, float[] depth, int dx, int dz,
                              float thickness, int layers, boolean rear, Head head) {
        out.copyFrom(q).nominalFace(null);
        for (int i = 0; i < 4; i++) {
            float inset = PanellingBlock.recess(.25f - depth[i], layers, q.tag() == INLAY);
            float target = rear ? inset : thickness - inset;
            // Reverse the winding on reflection so both faces point outwards.
            shift(q, out, i, rear ? 3-i : i, target - depth[i], dx, dz, head);
        }
        finishFace(out, true);
        out.emit();
    }

    private static void shift(QuadView q, QuadEmitter out, int source, int dest, float delta, int dx, int dz, Head head) {
        out.pos(dest, q.x(source) + delta * dx, head.fit(q.y(source)), q.z(source) + delta * dz);
    }
}
