package com.oliver.oikos.client;

import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.List;

/** Route NeoForge's extended draw calls through the Oikos mesh instead of the JSON fallback. */
// Declare the renderer contract directly. The NeoForge headless worker does not augment vanilla BakedModel.
abstract class FurnitureModel extends ForwardingBakedModel implements FabricBakedModel {
    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                     ModelData data, RenderType type) {
        return getQuads(state, side, random);
    }

    @Override
    public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
        var passes = wrapped.getRenderPasses(stack, fabulous);
        if (passes.size() == 1 && passes.getFirst() == wrapped) return List.of(this);
        // Keep additional passes and any replacement model supplied by another renderer.
        return passes.stream().map(model -> model == wrapped ? this : model).toList();
    }
}
