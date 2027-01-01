package com.oliver.oikos;

import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.util.StringRepresentable;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** The two solid dyes and the reflected cross-thread colour, in sRGB. */
public enum SilkColour implements StringRepresentable {
    DUCK_EGG  (0xc3d7d5, 0x628b88, 0x87a1ff),
    BURGUNDY  (0x3a1222, 0xac6667, 0xf06646),
    IVORY     (0xf1e8e0, 0xb49a76, 0xffc578),
    WHITE     (0xf7f6f2, 0xcbc8c1, 0xbddafa),
    LIGHT_GREY(0xcecfd1, 0x858888, 0xbc98eb),
    DARK_BLUE (0x01071e, 0x627d99, 0x6e81f8),
    MOSS      (0x747869, 0x99a178, 0xf5bc57);

    private final int dye, trim, weft;
    private final String id;

    SilkColour(int dye, int trim, int weft) {
        this.dye = dye;
        this.trim = trim;
        this.weft = weft;
        this.id = name().toLowerCase(Locale.ROOT);
    }

    @Override public String getSerializedName() { return id; }
    public int dye(boolean border) { return border ? trim : dye; }
    public int weftTint() { return weft; }
    public String path(boolean border) { return "silk/" + id + (border ? "_border" : ""); }

    public static SilkColour forStyle(String style) {
        return switch (style) {
            case "modern" -> MOSS;
            case "georgian" -> DARK_BLUE;
            case "gothic" -> BURGUNDY;
            default -> throw new IllegalArgumentException("Unknown furniture style " + style);
        };
    }

    /** Old saves can still read retired dyes without adding extra options to the debug stick. */
    static EnumProperty<SilkColour> legacyProperty(String name) {
        return new EnumProperty<SilkColour>(name, SilkColour.class, List.of(values())) {
            @Override public Optional<SilkColour> getValue(String value) {
                if ("shade".equals(getName())) {
                    return "warm_grey".equals(value) ? Optional.of(LIGHT_GREY) : super.getValue(value);
                }
                return switch (value) {
                    case "sage" -> Optional.of(MOSS);
                    case "blue" -> Optional.of(DARK_BLUE);
                    case "wine", "blush" -> Optional.of(BURGUNDY);
                    case "charcoal" -> Optional.of(LIGHT_GREY);
                    case "ochre" -> Optional.of(IVORY);
                    default -> super.getValue(value);
                };
            }
        };
    }
}
