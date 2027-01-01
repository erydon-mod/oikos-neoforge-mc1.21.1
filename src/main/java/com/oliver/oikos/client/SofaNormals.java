package com.oliver.oikos.client;

import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;

/** One silk quad, scoped to the worker emitting its vertices. */
public final class SofaNormals {
    private static final ThreadLocal<SofaNormals> CURRENT = new ThreadLocal<>();
    private final int[] ordered = new int[4];
    private QuadView fabric;
    private int count, mask, cursor;

    void emit(QuadEmitter emitter) {
        emit(emitter, false);
    }

    void emitOrdered(QuadEmitter emitter) {
        emit(emitter, true);
    }

    private void emit(QuadEmitter emitter, boolean ordered) {
        // Sodium buffers synchronously. A nested emitter must never inherit the
        // previous quad, even if a transform cancels a draw or throws.
        if (fabric != null) {
            mask = 0;
            emitter.emit();
            return;
        }
        var previous = CURRENT.get();
        fabric = emitter;
        count = mask = cursor = 0;
        try {
            CURRENT.set(this);
            // BlockRenderer.bufferQuad in the gated Sodium version uses
            // ModelQuadOrientation.NORMAL, preserving the supplied order.
            if (ordered) for (int vertex = 0; vertex < 4; vertex++) capture(emitter, vertex);
            emitter.emit();
        } finally {
            fabric = null;
            CURRENT.set(previous);
        }
    }

    public void capture(Object quad, int vertex) {
        if (fabric == null || quad != fabric || count >= 4 || vertex < 0 || vertex >= 4) return;
        if (!fabric.hasNormal(vertex)) return;
        float x = fabric.normalX(vertex), y = fabric.normalY(vertex), z = fabric.normalZ(vertex);
        float length2 = x*x + y*y + z*z;
        if (!(length2 > .9f && length2 < 1.1f)) return;
        // Same signed XYZ byte layout as Iris NormI8. The authoring format
        // already uses signed bytes, so round back to the nearest sample.
        ordered[count++] = (Math.round(x * 127) & 255) | ((Math.round(y * 127) & 255) << 8)
                | ((Math.round(z * 127) & 255) << 16);
        mask |= 1 << vertex;
    }

    /** Missing, incomplete or reordered-by-an-unknown-transform data stays flat. */
    public static int next(int face) {
        var state = CURRENT.get();
        if (state == null || state.mask != 15 || state.cursor >= 4) return face;
        return state.ordered[state.cursor++];
    }

    /** Replace only the octahedral normal, preserving Iris's packed tangent. */
    public static int encodeNext(int face) {
        int xyz = next(-1);
        if (xyz == -1) return face;
        float x = (byte) xyz / 127f, y = (byte) (xyz >> 8) / 127f, z = (byte) (xyz >> 16) / 127f;
        float scale = 1f / (Math.abs(x) + Math.abs(y) + Math.abs(z));
        x *= scale;
        y *= scale;
        if (z < 0) {
            float u = (1 - Math.abs(y)) * (x < 0 ? -1 : 1);
            y = (1 - Math.abs(x)) * (y < 0 ? -1 : 1);
            x = u;
        }
        int u = (int) ((x * .5f + .5f) * 127);
        int v = (int) ((y * .5f + .5f) * 127);
        return (face & 0xffff0000) | (v << 8) | u;
    }
}
