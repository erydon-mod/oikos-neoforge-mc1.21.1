package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NbtOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.SilkColour.*;
import static org.junit.jupiter.api.Assertions.*;

class SilkColourTest {
    @BeforeAll static void register() { BookshelfBlockTest.registerFurniture(); }

    @Test void everyDyeAndBorderIsFlatAndMatchesThePalette() throws IOException {
        assertEquals(List.of(DUCK_EGG, BURGUNDY, IVORY, WHITE, LIGHT_GREY, DARK_BLUE, MOSS), List.of(values()));
        for (SilkColour colour : values()) for (boolean border : new boolean[]{false, true}) {
            String path = "/assets/oikos/textures/block/" + colour.path(border);
            for (var suffix : List.of("", "_n", "_s")) {
                try (var stream = getClass().getResourceAsStream(path + suffix + ".png")) {
                    assertNotNull(stream, path);
                    var image = ImageIO.read(stream);
                    assertEquals(16, image.getHeight());
                    assertEquals(16, image.getWidth());
                    int pixel = switch (suffix) {
                        case "_n" -> 0xff8080ff;
                        case "_s" -> 0xff2a0800;
                        default -> 0xff000000 | colour.dye(border);
                    };
                    for (int x = 0; x < 16; ++x) for (int y = 0; y < 16; ++y) {
                        assertEquals(pixel, image.getRGB(x, y), path);
                    }
                }
            }
        }
    }

    @Test void retiredColoursLoadInSavesAndStructuresButDoNotReappearInTheSelector() {
        for (var piece : Oikos.BEDROOM) if (piece instanceof FourPosterBedBlock bed) {
            var state = bed.defaultBlockState().setValue(FourPosterBedBlock.SECTION, 2);
            check(state, FourPosterBedBlock.BEDDING, Map.of("sage", MOSS, "blue", DARK_BLUE, "wine", BURGUNDY,
                    "blush", BURGUNDY, "charcoal", LIGHT_GREY, "ochre", IVORY));
        }
        for (var block : Oikos.LIGHTS) if (block.fixture().tableLamp()) {
            var state = block.defaultBlockState().setValue(PictureLightBlock.SIZE, PictureLightBlock.Size.LARGE);
            var property = PictureLightBlock.silkProperty(block.fixture());
            if (block.fixture() == LightFixture.GOTHIC_TABLE) {
                check(state, property, Map.of("warm_grey", LIGHT_GREY));
            } else {
                check(state, property, Map.of());
                var legacy = NbtUtils.writeBlockState(state);
                legacy.getCompound("Properties").remove("silk");
                assertSame(state, BlockState.CODEC.parse(NbtOps.INSTANCE, legacy).getOrThrow());
            }
        }
    }

    private static void check(BlockState state, EnumProperty<SilkColour> property,
                              Map<String, SilkColour> legacy) {
        assertEquals(EnumSet.allOf(SilkColour.class), EnumSet.copyOf(property.getPossibleValues()));
        var inputs = new java.util.HashMap<>(legacy);
        for (var option : values()) inputs.put(option.getSerializedName(), option);
        inputs.forEach((id, dye) -> {
            var tag = NbtUtils.writeBlockState(state);
            tag.getCompound("Properties").putString(property.getName(), id);
            var expected = state.setValue(property, dye);
            assertSame(expected, NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag));
            var decoded = BlockState.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
            assertSame(expected, decoded);
            assertEquals(dye.getSerializedName(), NbtUtils.writeBlockState(decoded).getCompound("Properties").getString(property.getName()));
        });
    }
}
