package com.oliver.oikos.client;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SynapheiaTest {
    @Test
    void allTwelveLayoutsAppearOnBothSidesWithoutAdjacentRepeatsEvenWhenShelvesAreReversed() {
        Set<Synapheia.BookPair> pairs = new HashSet<>();
        Set<Integer> fronts = new HashSet<>(), backs = new HashSet<>();
        for (int x = -20; x <= 20; x++) {
            for (int y = -4; y <= 4; y++) {
                for (int z = -20; z <= 20; z++) {
                    var here = Synapheia.books(x, y, z);
                    assertSame(here, Synapheia.books(x, y, z));
                    assertNotEquals(here.front(), here.back());
                    assertTrue(here.front() >= 0 && here.front() < 12 && here.back() >= 0 && here.back() < 12);
                    pairs.add(here);
                    fronts.add(here.front());
                    backs.add(here.back());
                    assertDisjoint(here, Synapheia.books(x + 1, y, z));
                    assertDisjoint(here, Synapheia.books(x, y + 1, z));
                    assertDisjoint(here, Synapheia.books(x, y, z + 1));
                }
            }
        }
        assertEquals(60, pairs.size());
        assertEquals(12, fronts.size());
        assertEquals(12, backs.size());
    }

    private static void assertDisjoint(Synapheia.BookPair a, Synapheia.BookPair b) {
        assertNotEquals(a.front(), b.front());
        assertNotEquals(a.front(), b.back());
        assertNotEquals(a.back(), b.front());
        assertNotEquals(a.back(), b.back());
    }

    @Test
    void staggeredHashMatchesErydonWithSixLayoutsPerPool() {
        assertEquals(new Synapheia.BookPair(0, 1), Synapheia.books(0, 0, 0));
        assertEquals(new Synapheia.BookPair(9, 8), Synapheia.books(4, -12, 7));
        assertEquals(new Synapheia.BookPair(5, 4), Synapheia.books(-17, 64, -1));
        assertEquals(new Synapheia.BookPair(7, 11), Synapheia.books(29823, 48, 166));
    }

    @Test
    void libraryIllustrationShowsAllTwelveUpperRowsAtTheDocumentedPositions() {
        Set<Integer> designs = new HashSet<>();
        for (int x = 11; x <= 13; x++) {
            for (int y = 64; y <= 65; y++) {
                var pair = Synapheia.books(x, y, 3);
                designs.add(pair.front());
                designs.add(pair.back());
            }
        }
        assertEquals(12, designs.size());
    }

    @Test
    void sixBlockRunsHaveNoRepeatedBayOnEitherSideOrAcrossReversedPlacements() {
        record Bay(int upper, int lower) {}
        var fronts = new HashSet<Bay>();
        var backs = new HashSet<Bay>();
        for (Direction axis : new Direction[]{Direction.EAST, Direction.UP, Direction.SOUTH}) {
            for (int x = -10; x <= 10; x++) {
                for (int y = -8; y <= 8; y++) {
                    var run = new HashSet<Bay>();
                    for (int step = 0; step < 6; step++) {
                        int a = x + step * axis.getStepX();
                        int b = y + step * axis.getStepY();
                        int c = -3 + step * axis.getStepZ();
                        var pair = Synapheia.books(a, b, c);
                        int phase = Synapheia.rowPhase(a, b, c);
                        var front = new Bay(pair.front(), Synapheia.lowerRow(pair.front(), phase));
                        var back = new Bay(pair.back(), Synapheia.lowerRow(pair.back(), phase));
                        assertEquals(front.upper / 6, front.lower / 6);
                        assertEquals(back.upper / 6, back.lower / 6);
                        assertTrue(run.add(front));
                        assertTrue(run.add(back));
                        fronts.add(front);
                        backs.add(back);
                    }
                }
            }
        }
        assertEquals(72, fronts.size());
        assertEquals(fronts, backs);
    }

    @Test
    void bothBooksModelsPointOutwardForEveryCabinetRotation() {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            var matrix = OikosClient.rotation(side).getRotation().getMatrix();
            assertEquals(side, Direction.rotate(matrix, Direction.NORTH));
            assertEquals(side.getOpposite(), Direction.rotate(matrix, Direction.SOUTH));
        }
    }

    @Test
    void gridAndSurfaceUvsFormOneContinuousMapOnAllPlanesAcrossSignedCoordinates() {
        // Use exact quarter-block coordinates, independently of the tile/local split.
        for (Direction face : Direction.values()) {
            Set<Integer> seen = new HashSet<>();
            for (int x = -7; x <= 7; x++) {
                for (int y = -7; y <= 7; y++) {
                    for (int z = -7; z <= 7; z++) {
                        int tile = Synapheia.repeatTileIndex(x, y, z, face);
                        assertTrue(tile >= 0 && tile < 36);
                        seen.add(tile);
                        assertEquals(tile, Synapheia.repeatTileIndex(x + 6, y - 6, z + 6, face));
                        for (int i = 0; i <= 4; i++) {
                            int wx = 4 * x + i, wy = 4 * y + i, wz = 4 * z + 4 - i;
                            int u = switch (face) {
                                case NORTH -> -wx;
                                case EAST -> -wz;
                                case WEST -> wz;
                                default -> wx;
                            };
                            int v = switch (face) {
                                case UP -> wz;
                                case DOWN -> -wz;
                                default -> 4 - wy;
                            };
                            float local = i / 4f;
                            float projectedU = tile % 6 + Synapheia.u(face, local, 1 - local);
                            float projectedV = tile / 6 + Synapheia.v(face, local, 1 - local);
                            assertEquals(Math.floorMod(u, 24), projectedU * 4 % 24);
                            assertEquals(Math.floorMod(v, 24), projectedV * 4 % 24);
                        }
                    }
                }
            }
            assertEquals(36, seen.size());
        }
    }
}
