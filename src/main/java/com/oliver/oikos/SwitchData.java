package com.oliver.oikos;

import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Each switch owns its own addresses. No reverse index or persistent power bit. */
public record SwitchData(String name, List<BlockPos> lights, ResourceLocation dimension) {
    public static final int MAX_LIGHTS = 64;
    public static final int MAX_NAME = 28;
    private static final String KEY = "OikosSwitch";

    public SwitchData {
        if (dimension == null || dimension.getPath().isEmpty() || !validName(name) || lights.isEmpty() || lights.size() > MAX_LIGHTS) {
            throw new IllegalArgumentException("Invalid light switch");
        }
        name = name.strip();
        lights = lights.stream().map(BlockPos::immutable).distinct().toList();
    }

    public static boolean validName(String name) {
        return name != null && !name.isBlank() && name.length() <= MAX_NAME
                && name.codePoints().noneMatch(c -> Character.isISOControl(c) || c == 0xa7);
    }

    public CompoundTag toNbt() {
        var result = new CompoundTag();
        result.putString("Name", name);
        result.putString("Dimension", dimension.toString());
        result.putLongArray("Lights", lights.stream().mapToLong(BlockPos::asLong).toArray());
        return result;
    }

    @Nullable
    public static SwitchData fromNbt(@Nullable CompoundTag nbt) {
        if (nbt == null || !nbt.contains("Lights", Tag.TAG_LONG_ARRAY)) return null;
        var values = nbt.getLongArray("Lights");
        if (values.length == 0 || values.length > MAX_LIGHTS) return null;
        String name = nbt.getString("Name");
        var key = ResourceLocation.tryParse(nbt.getString("Dimension"));
        if (!validName(name) || key == null || key.getPath().isEmpty()) return null;
        var lights = new ArrayList<BlockPos>(values.length);
        for (long value : values) lights.add(BlockPos.of(value));
        return new SwitchData(name, lights, key);
    }

    public void write(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(KEY, toNbt()));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
    }

    @Nullable
    public static SwitchData read(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : fromNbt(data.copyTag().getCompound(KEY));
    }
}
