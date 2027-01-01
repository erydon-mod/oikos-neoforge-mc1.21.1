package com.oliver.oikos;

/** Leaf dimensions in blocks and rotation from the wall, shared by the model and collision. */
public enum DoorSwing {
    NARROW(58, 90),
    WIDE(61, 60);

    public static final double DEPTH = 0.25;
    public final double width, cos, sin;

    DoorSwing(int texels, int degrees) {
        width = texels / 64.0;
        cos = degrees == 90 ? 0 : Math.cos(Math.toRadians(degrees));
        sin = Math.sin(Math.toRadians(degrees));
    }
}
