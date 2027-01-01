package com.oliver.oikos.client;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import java.util.List;
import net.minecraft.client.renderer.block.model.ItemTransform;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InventoryIconTest {
    @Test void onlyTheGuiSlotUsesTheCentredPose() {
        var stock = new ItemTransform(new Vector3f(30, 225, 0), new Vector3f(), new Vector3f(.625f));
        var extra = ImmutableMap.of(ItemDisplayContext.NONE, stock);
        var model = new ItemTransforms(stock, stock, stock, stock, stock, stock, stock, stock, extra);
        var layer = InventoryIcon.fit("oak_polished_layer", model);
        var step = InventoryIcon.fit("oak_polished_stairs_shallow_bottom", model);
        assertEquals(3.79f / 16, layer.gui.translation.y);
        assertEquals(4f / 16, step.gui.translation.y);
        assertEquals(.58f, step.gui.scale.x);
        assertSame(stock, step.firstPersonRightHand);
        assertSame(stock, layer.thirdPersonLeftHand);
        assertSame(stock, layer.ground);
        assertSame(stock, layer.fixed);
        assertSame(extra, layer.moddedTransforms);
        var custom = new ItemTransform(stock.rotation, stock.translation, stock.scale, new Vector3f(0, 30, 0));
        var customised = new ItemTransforms(stock, stock, stock, stock, stock, custom, stock, stock, extra);
        assertSame(customised, InventoryIcon.fit("oak_polished_layer", customised));
        var icon = new InventoryIcon(mock(BakedModel.class), layer);
        var actual = new PoseStack();
        var expected = new PoseStack();
        layer.gui.apply(false, expected);
        assertSame(icon, icon.applyTransform(ItemDisplayContext.GUI, actual, false));
        assertEquals(expected.last().pose(), actual.last().pose());
        assertEquals(0f, stock.translation.y);
        assertSame(model, InventoryIcon.fit("unmapped", model));
        assertSame(ItemTransforms.NO_TRANSFORMS, InventoryIcon.fit("oak_polished_layer", ItemTransforms.NO_TRANSFORMS));
        assertSame(layer, InventoryIcon.fit("oak_polished_layer", layer));
    }

    @Test void neoForgeUsesTheFurnitureMeshAndRetainsAdditionalPasses() {
        var original = mock(BakedModel.class);
        var extra = mock(BakedModel.class);
        var mesh = List.of(mock(BakedQuad.class));
        BakedModel model = new FurnitureModel() {
            { wrapped = original; }

            @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
                return mesh;
            }
        };
        when(original.getRenderPasses(ItemStack.EMPTY, false)).thenReturn(List.of(original));
        when(original.getRenderPasses(ItemStack.EMPTY, true)).thenReturn(List.of(original, extra));
        assertEquals(List.of(model), model.getRenderPasses(ItemStack.EMPTY, false));
        assertEquals(List.of(model, extra), model.getRenderPasses(ItemStack.EMPTY, true));
        assertSame(mesh, model.getQuads(null, null, RandomSource.create(1), ModelData.EMPTY, null));
    }
}
