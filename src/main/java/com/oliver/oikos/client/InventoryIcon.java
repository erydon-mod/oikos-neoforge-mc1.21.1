package com.oliver.oikos.client;

import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.item.ItemDisplayContext;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.resources.model.ModelResourceLocation;
import org.joml.Vector3f;

/** Item-only camera. Fit the visible mesh, including projections outside the block,
 * into roughly 14 of the inventory slot's 16 pixels. Keep the authored hand,
 * ground, head and frame views and any resource pack's custom GUI pose. */
public final class InventoryIcon extends ForwardingBakedModel {
    private final ItemTransforms transforms;

    InventoryIcon(BakedModel model, ItemTransforms transforms) {
        this.wrapped = model;
        this.transforms = transforms;
    }

    public static void register() {
        ModelLoadingPlugin.register(ctx -> ctx.modifyModelAfterBake().register(
                ModelModifier.WRAP_LAST_PHASE, (model, context) -> {
                    var id = context.topLevelId();
                    if (model == null || id == null
                            || !"inventory".equals(id.getVariant()) || !"oikos".equals(id.id().getNamespace())) return model;
                    var original = model.getTransforms();
                    var fitted = fit(id.id().getPath(), original);
                    return fitted == original ? model : new InventoryIcon(model, fitted);
                }));
    }

    @Override
    public ItemTransforms getTransforms() {
        return transforms;
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
        // ForwardingBakedModel normally asks the original model to apply its own camera.
        if (context != ItemDisplayContext.GUI) return super.applyTransform(context, pose, leftHand);
        transforms.gui.apply(leftHand, pose);
        return this;
    }

    static ItemTransforms fit(String path, ItemTransforms original) {
        if (original == null) return null;
        // Most specific suffix first, so e.g. arch layers never use the flooring camera.
        for (int i = 0; i < path.length(); ) {
            Frame frame = FRAMES.get(path.substring(i));
            if (frame != null) {
                if (!frame.stock.equals(original.gui) || !frame.stock.rightRotation.equals(original.gui.rightRotation)) return original;
                return new ItemTransforms(original.thirdPersonLeftHand, original.thirdPersonRightHand,
                        original.firstPersonLeftHand, original.firstPersonRightHand,
                        original.head, frame.gui, original.ground, original.fixed, original.moddedTransforms);
            }
            i = path.indexOf('_', i) + 1;
            if (i == 0) break;
        }
        return original;
    }

    private record Frame(ItemTransform stock, ItemTransform gui) {}

    // Match the model JSON convention, with translation in sixteenths.
    private static ItemTransform pose(float pitch, float yaw, float x, float y, float scale) {
        return pose(pitch, yaw, 0, x, y, scale);
    }

    private static ItemTransform pose(float pitch, float yaw, float roll, float x, float y, float scale) {
        return new ItemTransform(new Vector3f(pitch, yaw, roll), new Vector3f(x / 16, y / 16, 0), new Vector3f(scale));
    }

    // Stock and fitted poses are shared by every finish, looked up only when models bake.
    private static final Map<String, Frame> FRAMES = Map.ofEntries(
            Map.entry("alum_tawed_bookshelf", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.58f))),
            Map.entry("alum_tawed_bookshelf_door", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.679f))),
            Map.entry("blinds", new Frame(pose(15, 205, 0, 0, 0.75f), pose(15, 205, 2.445f, -1.63f, 0.815f))),
            Map.entry("block", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.565f))),
            Map.entry("georgian_alcove", new Frame(pose(15, 205, 0, 0, 0.75f), pose(15, 205, 0, -0.415f, 0.623f))),
            Map.entry("georgian_bath", new Frame(pose(26, 215, 0, 0, 0.83f), pose(26, 215, 0, 0.785f, 1.303f))),
            Map.entry("georgian_bedside_table", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, 0.307f, -0.307f, 1.044f))),
            Map.entry("georgian_cabinet", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.58f))),
            Map.entry("georgian_chair", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, -0.228f, 0.228f, 0.775f))),
            Map.entry("georgian_coffered_ceiling", new Frame(pose(-67, 24, 0, 0, 0.615f), pose(-67, 24, 0, 0, 0.543f))),
            Map.entry("georgian_desk_lamp", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, -1.177f, 0, 0.981f))),
            Map.entry("georgian_dressing_table", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, 0, -0.214f, 0.728f))),
            Map.entry("georgian_light_switch", new Frame(pose(9, 166, 0, 0, 1), pose(9, 166, -1.009f, -0.504f, 1.009f))),
            Map.entry("georgian_mirror", new Frame(pose(8, 195, 0, 0, 0.85f), pose(8, 195, 0, 0, 0.924f))),
            Map.entry("georgian_pendant_light", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, -0.415f, 1.039f))),
            Map.entry("georgian_picture_light", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, -1.682f, 1.009f, 0.841f))),
            Map.entry("georgian_shower_cubicle", new Frame(pose(26, 215, 0, 0, 0.83f), pose(26, 215, 0, 0, 0.733f))),
            Map.entry("georgian_sink", new Frame(pose(26, 215, 0, 0, 0.76f), pose(26, 215, 0.565f, -0.282f, 0.859f))),
            Map.entry("georgian_sofa", new Frame(pose(20, 215, 0, 0, 0.74f), pose(20, 215, -0.47f, 2, 0.86f))),
            Map.entry("georgian_surround", new Frame(pose(15, 205, 0, 0, 0.75f), pose(15, 205, 2.354f, 0.589f, 0.883f))),
            Map.entry("georgian_table_lamp", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.981f))),
            Map.entry("georgian_toilet", new Frame(pose(26, 215, 0, 0, 0.76f), pose(26, 215, 0.757f, -0.504f, 0.767f))),
            Map.entry("georgian_wall", new Frame(pose(20, 45, 0, 2.5f, 1), pose(20, 45, 0, 4.238f, 1.413f))),
            Map.entry("georgian_wall_sconce", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 1.766f, -2.648f, 1.104f))),
            Map.entry("glazed_cabinet", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.58f))),
            Map.entry("gothic_alcove", new Frame(pose(15, 205, 0, 0, 0.75f), pose(15, 205, 0, 0, 0.662f))),
            Map.entry("gothic_arch", new Frame(pose(15, 205, 0, 0, 0.75f), pose(15, 205, -1.218f, 0.731f, 0.731f))),
            Map.entry("gothic_bath", new Frame(pose(26, 215, 0, 0, 0.83f), pose(26, 215, 0, 0.963f, 1.066f))),
            Map.entry("gothic_bedside_table", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, -0.307f, -0.307f, 1.044f))),
            Map.entry("gothic_cabinet", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.58f))),
            Map.entry("gothic_chair", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, -0.471f, 0.471f, 0.8f))),
            Map.entry("gothic_coffered_ceiling", new Frame(pose(-67, 24, 0, 0, 0.615f), pose(-67, 24, 0, 0, 0.543f))),
            Map.entry("gothic_desk_lamp", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, -0.83f, 0.82f, 1.04f))),
            Map.entry("gothic_dressing_table", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, 0, 0, 0.706f))),
            Map.entry("gothic_four_poster_bed", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, 0, 0.228f, 0.775f))),
            Map.entry("gothic_light_switch", new Frame(pose(9, 166, 0, 0, 1), pose(9, 166, -0.731f, -0.487f, 0.974f))),
            Map.entry("gothic_mirror", new Frame(pose(8, 195, 0, 0, 0.85f), pose(8, 195, 0, 0, 0.924f))),
            Map.entry("gothic_pendant_light", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 1.115f, 0.929f))),
            Map.entry("gothic_railing", new Frame(pose(18, 195, 0, 0, 0.84f), pose(18, 195, 0, 0.543f, 0.913f))),
            Map.entry("gothic_shower_cubicle", new Frame(pose(26, 215, 0, 0, 0.83f), pose(26, 215, 0, 0, 0.733f))),
            Map.entry("gothic_sink", new Frame(pose(26, 215, 0, 0, 0.76f), pose(26, 215, 0.565f, -0.282f, 0.859f))),
            Map.entry("gothic_sofa", new Frame(pose(20, 215, 0, -2, 0.62f), pose(20, 215, -0.47f, 0.4f, 0.86f))),
            Map.entry("gothic_surround", new Frame(pose(15, 205, 0, 0, 0.75f), pose(15, 205, 1.926f, 1.284f, 0.963f))),
            Map.entry("gothic_table_lamp", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0.415f, 1.039f))),
            Map.entry("gothic_toilet", new Frame(pose(26, 215, 0, 0, 0.76f), pose(26, 215, 0.252f, -0.504f, 0.767f))),
            Map.entry("gothic_wall_sconce", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, -2.077f, 0.415f, 1.039f))),
            Map.entry("klismos_chair", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, -0.428f, 0.214f, 0.728f))),
            Map.entry("layer", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 3.79f, 0.625f))),
            Map.entry("layer_vertical", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, -3.46f, 1.73f, 0.7f))),
            Map.entry("leather_bookshelf", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.58f))),
            Map.entry("leather_bookshelf_door", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.679f))),
            Map.entry("modern_alcove", new Frame(pose(15, 205, 0, 0, 0.75f), pose(15, 205, 0, 0, 0.662f))),
            Map.entry("modern_bath", new Frame(pose(26, 215, 0, 0, 0.83f), pose(26, 215, 0, 0.963f, 1.066f))),
            Map.entry("modern_bedside_table", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, 0, -0.294f, 1.001f))),
            Map.entry("modern_cabinet", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.58f))),
            Map.entry("modern_coffered_ceiling", new Frame(pose(-67, 24, 0, 0, 0.615f), pose(-67, 24, 0, 0, 0.543f))),
            Map.entry("modern_desk_lamp", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, -0.42f, -0.42f, 1.1f))),
            Map.entry("modern_dressing_table", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, 0, 0, 0.706f))),
            Map.entry("modern_four_poster_bed", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, 0, 0.471f, 0.8f))),
            Map.entry("modern_mirror", new Frame(pose(8, 195, 0, 0, 0.85f), pose(8, 195, 0, 0, 0.924f))),
            Map.entry("modern_pendant_light", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0.48f, 1.395f))),
            Map.entry("modern_picture_light", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, -1.766f, 0.883f, 1.104f))),
            Map.entry("modern_shower_cubicle", new Frame(pose(26, 215, 0, 0, 0.83f), pose(26, 215, 0, 0, 0.733f))),
            Map.entry("modern_sink", new Frame(pose(26, 215, 0, 0, 0.76f), pose(26, 215, 0.543f, -0.543f, 0.826f))),
            Map.entry("modern_sofa", new Frame(pose(20, 215, 0, 0, 0.74f), pose(20, 215, 0, 1.75f, 0.8f))),
            Map.entry("modern_surround", new Frame(pose(15, 205, 0, 0, 0.75f), pose(15, 205, 0.921f, 2.457f, 0.921f))),
            Map.entry("modern_table", new Frame(pose(20, 225, 0, 0, 0.67f), pose(20, 225, 0, -1.25f, 0.67f))),
            Map.entry("modern_table_lamp", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, -0.336f, 0.841f))),
            Map.entry("modern_toilet", new Frame(pose(26, 215, 0, 0, 0.76f), pose(26, 215, 0.504f, -0.504f, 0.767f))),
            Map.entry("modern_wall_sconce", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.883f))),
            Map.entry("shell_chair", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, -0.262f, 1.308f, 0.889f))),
            Map.entry("slice_vertical", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, -9.21f, 0, 0.93f))),
            Map.entry("stairs", new Frame(pose(30, 135, 0, 0, 0.625f), pose(30, 135, 0, 0, 0.565f))),
            Map.entry("stairs_shallow_bottom", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 4, 0.58f))),
            Map.entry("stairs_shallow_top", new Frame(pose(30, 225, 0, 0, 0.625f), pose(30, 225, 0, 0, 0.58f))),
            Map.entry("stairs_spiral_large", new Frame(pose(20, -57, -1.5f, 2.25f, 0.7f), pose(20, -57, -2.119f, 4.238f, 0.989f))),
            Map.entry("thronos_chair", new Frame(pose(20, 215, 0, 0, 0.85f), pose(20, 215, 0.221f, 0, 0.75f))),
            Map.entry("window_french_georgian", new Frame(pose(12, 201, 0, 0, 0.91f), pose(12, 201, 0, 0, 0.857f))),
            Map.entry("window_gothic", new Frame(pose(12, 201, 0, 0, 0.91f), pose(12, 201, 0, 0, 0.857f))),
            Map.entry("window_modern", new Frame(pose(12, 201, 0, 0, 0.91f), pose(12, 201, 0, 0, 0.857f))),
            Map.entry("window_romanesque", new Frame(pose(12, 201, 0, 0, 0.91f), pose(12, 201, 0, 0, 0.857f))),
            Map.entry("window_byzantine", new Frame(pose(12, 201, 0, 0, 0.91f), pose(12, 201, 0, 0, 0.857f))),
            Map.entry("wine_rack", new Frame(pose(20, 155, -1.1f, -0.8f, 0.76f), pose(20, 155, -1.271f, -0.753f, 0.716f)))
    );
}
