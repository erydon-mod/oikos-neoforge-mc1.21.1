package com.oliver.oikos;

import org.jetbrains.annotations.Nullable;

/**
 * The local front axis controls the direction of shaded fittings. The model origin is measured
 * up from the floor of the cell. Aperture offsets use the artists' 64 units per block.
 */
public enum LightFixture {
    // ID, support, pivot Y, aperture delta Y and Z, forward slope, half angle, width/depth, aim.
    GEORGIAN_PICTURE("georgian_picture_light", Mount.WALL, 46, -10, 30.5, -.45, 31, 1.44, Aim.DOWN),
    GEORGIAN_DESK("georgian_desk_lamp", Mount.DESK, 0, 27.558, 4.019, .2493, 38, 1.41, Aim.DOWN),
    GEORGIAN_TABLE("georgian_table_lamp", Mount.DESK, 0, 44.84, 0, 0, 56, 1, Aim.DOWN),
    GEORGIAN_WALL("georgian_wall_sconce", Mount.WALL, 42, 5.47, 6.37, -.08, 49, 1.26, Aim.UP),
    GEORGIAN_FLUSH("georgian_flush_ceiling_light", Mount.CEILING, 64, -16.762, 0, 0, 57, 1, Aim.DOWN),
    GEORGIAN_PENDANT("georgian_pendant_light", Mount.CEILING, 64, -37.87, 0, 0, 56, 1, Aim.UP),

    MODERN_PICTURE("modern_picture_light", Mount.WALL, 46, -9.672, 21.425, -.5317, 28, 1.76, Aim.DOWN),
    MODERN_DESK("modern_desk_lamp", Mount.DESK, 0, 18.238, 11.647, .2131, 42, 1.12, Aim.DOWN),
    MODERN_TABLE("modern_table_lamp", Mount.DESK, 0, 28.94, 0, 0, 61, 1, Aim.DOWN),
    MODERN_WALL("modern_wall_sconce", Mount.WALL, 46, -18.284, 9.302, -.0751, 34, 1.06, Aim.DOWN),
    MODERN_FLUSH("modern_flush_ceiling_light", Mount.CEILING, 64, -7.95, 0, 0, 52, 1, Aim.DOWN),
    MODERN_PENDANT("modern_pendant_light", Mount.CEILING, 64, -49.15, 0, 0, 31, 1.68, Aim.DOWN),

    GOTHIC_TABLE("gothic_table_lamp", Mount.DESK, 0, 29.5, 0, 0, 55, 1, Aim.DOWN),

    // Candle groups have no aim. Use the flame centre, half span, reach, softness and output.
    GOTHIC_DESK("gothic_desk_lamp", Mount.DESK, 0, 38.25, 0, new Candle(0, 108f/64, .17f, 3.8f)),
    GOTHIC_WALL("gothic_wall_sconce", Mount.WALL, 42, 15, 14.75, new Candle(11, 139f/64, .18f, 3.2f)),
    GOTHIC_PENDANT("gothic_pendant_light", Mount.CEILING, 64, -36, 0, new Candle(31.92, 222f/64, .62f, 4.8f)),

    BRASS_SPOTLIGHT("brass_spotlight"),
    SILVER_SPOTLIGHT("silver_spotlight"),
    BLACK_SPOTLIGHT("black_spotlight"),
    WHITE_SPOTLIGHT("white_spotlight");

    public enum Mount { WALL, DESK, CEILING }
    private enum Aim { UP, DOWN, RADIAL }
    public static final int REACH = 8;

    public final String id;
    public final Mount mount;
    public final double mountY, sourceY, sourceDepth;
    public final float slope, reach, spread, aspect;
    public record Candle(double halfSpan, float reach, float softness, float power) {}
    @Nullable public final Candle flames;

    LightFixture(String id, Mount mount, double pivot, double dy, double dz, double slope,
                 int halfAngle, double aspect, Aim aim) {
        this(id, mount, pivot, dy, dz, slope, halfAngle, aspect, aim, null);
    }

    LightFixture(String id, Mount mount, double pivot, double dy, double dz, Candle candle) {
        this(id, mount, pivot, dy, dz, 0, 0, 0, Aim.RADIAL, candle);
    }

    LightFixture(String id, Mount mount, double pivot, double dy, double dz, double slope,
                 int halfAngle, double aspect, Aim aim, @Nullable Candle candle) {
        this.id = id;
        this.mount = mount;
        this.mountY = pivot;
        this.sourceY = pivot + dy;
        this.sourceDepth = (mount == Mount.WALL ? 0 : 32) + dz;
        this.slope = (float) slope;
        // A negative reach encodes a downward beam in the light grid.
        this.reach = candle != null ? candle.reach() : aim == Aim.DOWN ? -REACH : REACH;
        this.spread = (float) Math.tan(Math.toRadians(halfAngle));
        this.aspect = (float) aspect;
        this.flames = candle;
    }

    // A 20 degree included beam has a ten degree half-angle. The face of
    // the lens is half a model unit below the actual ceiling surface.
    LightFixture(String spotlightId) {
        this(spotlightId, Mount.CEILING, 64, -.5, 0, 0, 10, 1, Aim.DOWN);
    }

    public boolean spotlight() {
        return this == BRASS_SPOTLIGHT || this == SILVER_SPOTLIGHT
                || this == BLACK_SPOTLIGHT || this == WHITE_SPOTLIGHT;
    }

    public boolean picture() {
        return this == MODERN_PICTURE || this == GEORGIAN_PICTURE;
    }

    public boolean tableLamp() {
        return this == MODERN_TABLE || this == GEORGIAN_TABLE || this == GOTHIC_TABLE;
    }

    public boolean deskLamp() {
        return this == GEORGIAN_DESK || this == MODERN_DESK || this == GOTHIC_DESK;
    }

    public boolean pendant() {
        return this == MODERN_PENDANT || this == GEORGIAN_PENDANT || this == GOTHIC_PENDANT;
    }

    @Nullable
    public static LightFixture fromId(String id) {
        for (var fixture : values()) if (fixture.id.equals(id)) return fixture;
        return null;
    }
}
