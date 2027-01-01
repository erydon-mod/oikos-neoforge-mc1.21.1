package com.oliver.oikos;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/** Reversible seven-tick easing shared by panel doors, cabinet doors and hidden bookshelves. */
public record HingeMotion(long started, float from, boolean opening) {
    private static final int TICKS = 7;
    // One counter per client, independent of potentially large time corrections
    // from the server. Only advances when the client actually ticks its world.
    private static long clientTick;

    // Client thread only. Coalesce adjoining cells and forget the affected
    // sections after the frame. Idle furniture never enters this set.
    private static final LongOpenHashSet REDRAWS = new LongOpenHashSet();

    public static void requestRedraw(BlockPos pos) {
        REDRAWS.add(SectionPos.of(pos).asLong());
    }

    public static boolean needsRedraw(SectionPos section) {
        return !REDRAWS.isEmpty() && REDRAWS.contains(section.asLong());
    }

    public static void finishRedraws() {
        if (!REDRAWS.isEmpty()) REDRAWS.clear();
    }

    public static void advance() {
        clientTick++;
    }

    public static long now() {
        return clientTick;
    }

    public static HingeMotion begin(long tick, boolean opening, @Nullable HingeMotion previous) {
        if (previous != null && opening == previous.opening) return previous;
        float from = previous == null ? (opening ? 0 : 1) : previous.phase(tick, 0);
        return new HingeMotion(tick, from, opening);
    }

    // Keep the linear phase so reversing retraces the same eased path.
    private float phase(long tick, float delta) {
        float elapsed = (tick - started + delta) / TICKS;
        return Mth.clamp(from + (opening ? elapsed : -elapsed), 0, 1);
    }

    public float progress(long tick, float delta) {
        float t = phase(tick, delta);
        return t * t * (3 - 2 * t);
    }

    public boolean done(long tick) {
        return phase(tick, 0) == (opening ? 1 : 0);
    }
}
