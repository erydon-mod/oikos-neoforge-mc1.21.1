package com.oliver.oikos.client;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Function;

/** Fixtures specify each permitted bake. A new top-level or uncached request is a test failure. */
abstract class TestModelBaker implements ModelBaker {
    @Override public UnbakedModel getTopLevelModel(ModelResourceLocation location) {
        throw new AssertionError(location);
    }

    @Override public BakedModel bake(ResourceLocation location, ModelState state,
                                     Function<Material, TextureAtlasSprite> sprites) {
        return bake(location, state);
    }

    @Override public BakedModel bakeUncached(UnbakedModel model, ModelState state,
                                             Function<Material, TextureAtlasSprite> sprites) {
        throw new AssertionError(model);
    }

    @Override public Function<Material, TextureAtlasSprite> getModelTextureGetter() {
        throw new AssertionError("Unexpected texture lookup outside fixture");
    }
}
