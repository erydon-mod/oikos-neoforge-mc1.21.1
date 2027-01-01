package com.oliver.oikos.client;

import com.oliver.oikos.PictureLightBlock;
import com.oliver.oikos.SwitchBlock;
import com.oliver.oikos.SwitchBlockEntity;
import com.oliver.oikos.SwitchLayout;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

/** Only the inscription uses an entity draw. The cast plaque and key stay in terrain. */
final class SwitchLabelRenderer implements BlockEntityRenderer<SwitchBlockEntity> {
    private final Font font;
    private final Map<String, Inscription> names = new LinkedHashMap<>(64, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Inscription> eldest) {
            return size() > 256;
        }
    };

    SwitchLabelRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    record Inscription(String first, String second, float scale) {
        // Keep words whole where possible. A very long unbroken name
        // can fill both lines without breaking a surrogate pair.
        static Inscription fit(String name, ToIntFunction<String> width) {
            int longest = width.applyAsInt(name);
            String first = name, second = "";
            if (longest > 61) {
                for (int i = 1; i < name.length()-1; i++) {
                    if (!Character.isWhitespace(name.charAt(i))) continue;
                    var a = name.substring(0, i).stripTrailing();
                    var b = name.substring(i+1).stripLeading();
                    int span = Math.max(width.applyAsInt(a), width.applyAsInt(b));
                    if (span < longest) {
                        longest = span;
                        first = a;
                        second = b;
                    }
                }
            }
            if (longest > 92 && second.isEmpty()) {
                for (int i = 1; i < name.length(); i++) {
                    if (Character.isLowSurrogate(name.charAt(i))) continue;
                    int span = Math.max(width.applyAsInt(name.substring(0, i)), width.applyAsInt(name.substring(i)));
                    if (span < longest) {
                        longest = span;
                        first = name.substring(0, i);
                        second = name.substring(i);
                    }
                }
            }
            float scale = Math.min(second.isEmpty() ? .46f : .268f, 18f / Math.max(1, longest));
            return new Inscription(first, second, scale / 64);
        }
    }

    @Override public int getViewDistance() { return 20; }

    @Override public void render(SwitchBlockEntity plate, float tickDelta, PoseStack matrices,
                                 MultiBufferSource consumers, int light, int overlay) {
        var state = plate.getBlockState();
        var world = plate.getLevel();
        if (world == null || !(state.getBlock() instanceof SwitchBlock)) return;
        var front = state.getValue(SwitchBlock.FACING);
        int count = state.getValue(SwitchBlock.COUNT);
        double seat = PictureLightBlock.inset(world, plate.getBlockPos(), state);
        matrices.pushPose();
        matrices.translate(.5, .5, .5);
        matrices.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        for (int key = 0; key < count; key++) {
            String name = plate.label(key);
            if (name == null) continue;
            var text = names.computeIfAbsent(name, n -> Inscription.fit(n, font::width));
            matrices.pushPose();
            matrices.translate(SwitchLayout.x(count, key)/64d, (SwitchLayout.y(count, key)+SwitchLayout.LABEL_Y)/64d,
                    -.5 - seat + (SwitchLayout.LABEL_DEPTH + .075)/64d);
            matrices.scale(text.scale, -text.scale, text.scale);
            boolean pair = !text.second.isEmpty();
            line(text.first, pair ? -9 : -4, matrices, consumers, light);
            if (pair) line(text.second, 1, matrices, consumers, light);
            matrices.popPose();
        }
        matrices.popPose();
    }

    private void line(String name, int y, PoseStack matrices, MultiBufferSource consumers, int light) {
        font.drawInBatch(name, -font.width(name)/2f, y, 0xff28180e, false, matrices.last().pose(),
                consumers, Font.DisplayMode.NORMAL, 0, light);
    }
}
