package com.oliver.oikos.client;

import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class SofaNormalsTest {
    private static final int FACE = 0x007f00;
    // Four distinct, unit-length signed byte normals, all on the upper hemisphere.
    private static final int[] XYZ = {0x00654d, 0x4d6500, 0x0065b3, 0xb36500};

    private QuadEmitter emitter(Consumer<QuadEmitter> draw) {
        return (QuadEmitter) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{QuadEmitter.class},
                (object, method, args) -> switch (method.getName()) {
                    case "emit" -> { draw.accept((QuadEmitter) object); yield object; }
                    case "hasNormal" -> true;
                    case "normalX", "normalY", "normalZ" -> {
                        int shift = (method.getName().charAt(6) - 'X') * 8;
                        yield (byte) (XYZ[(int) args[0]] >> shift) / 127f;
                    }
                    default -> throw new AssertionError(method.getName());
                });
    }

    @Test void preservesNormalAndFlippedOrdersWithoutLeakingIntoOtherDraws() {
        var normals = new SofaNormals();
        for (int rotation : new int[]{0, 1}) {
            normals.emit(emitter(q -> {
                for (int i = 0; i < 4; i++) normals.capture(q, (i + rotation) % 4);
                assertEquals(FACE, CompletableFuture.supplyAsync(() -> SofaNormals.next(FACE)).join());
                for (int i = 0; i < 4; i++) assertEquals(XYZ[(i + rotation) % 4], SofaNormals.next(FACE));
                assertEquals(FACE, SofaNormals.next(FACE));
            }));
            assertEquals(FACE, SofaNormals.next(FACE));
        }
    }

    @Test void terrainEncodingPreservesTheTangentAndStopsAfterFourVertices() {
        int face = 0xa55a0000, tangent = 0xffff0000;
        new SofaNormals().emitOrdered(emitter(q -> {
            for (int vertex = 0; vertex < 4; vertex++) {
                int encoded = SofaNormals.encodeNext(face);
                assertEquals(face & tangent, encoded & tangent);
                assertNotEquals(face, encoded);
            }
            assertEquals(face, SofaNormals.encodeNext(face));
        }));
        assertEquals(face, SofaNormals.encodeNext(face));
    }

    // Invoked by NativeBindingsTest when running with real Iris and Sodium.
    void compareIrisPacking() throws ReflectiveOperationException {
        var helper = Class.forName("net.irisshaders.iris.vertices.NormalHelper");
        var oct = helper.getMethod("octahedronEncode", org.joml.Vector2f.class, float.class, float.class, float.class);
        var pack = Class.forName("net.irisshaders.iris.vertices.NormI8")
                .getMethod("pack", float.class, float.class, float.class, float.class);
        var expected = new int[XYZ.length];
        for (int i = 0; i < expected.length; i++) {
            float x = (byte) XYZ[i] / 127f;
            float y = (byte) (XYZ[i] >> 8) / 127f;
            float z = (byte) (XYZ[i] >> 16) / 127f;
            var normal = new org.joml.Vector2f();
            oct.invoke(null, normal, x, y, z);
            expected[i] = (int) pack.invoke(null, normal.x, normal.y, 0f, 0f);
        }
        new SofaNormals().emitOrdered(emitter(q -> {
            for (int value : expected) assertEquals(value, SofaNormals.encodeNext(0));
        }));
    }

    @Test void incompleteCancelledOrReplacedQuadsAndExceptionsFallBackToTheOriginalNormal() {
        var normals = new SofaNormals();
        normals.emit(emitter(q -> {
            for (int i = 0; i < 4; ++i) normals.capture(new Object(), i);
            assertEquals(FACE, SofaNormals.next(FACE));
            for (int i : new int[]{0, 1, 1, 3}) normals.capture(q, i);
            assertEquals(FACE, SofaNormals.next(FACE));
        }));
        assertThrows(IllegalStateException.class, () -> normals.emit(emitter(q -> {
            for (int i = 0; i < 4; ++i) normals.capture(q, i);
            throw new IllegalStateException("cancelled");
        })));
        assertEquals(FACE, SofaNormals.next(FACE));
        normals.emit(emitter(q -> assertEquals(FACE, SofaNormals.next(FACE))));
    }
}
