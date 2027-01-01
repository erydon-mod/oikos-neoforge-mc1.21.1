package com.oliver.oikos;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;

public final class JoineryBoxBudgetTest {
    private static final int MAX_BOXES = 50;

    @Test
    public void mergedBoxesPerJoinerySection() {
        List<String> violations = new ArrayList<>();
        int total = 0;
        int failures = 0;
        for (String style : List.of("modern", "georgian", "gothic")) {
            for (String form : List.of("alcove", "arch", "surround")) {
                var layout = JoineryLayout.forDesign(style, form);
                for (int section = 0; section < layout.size(); section++) {
                    int worst = 0;
                    Direction facing = null;
                    // Timbers share the layout. Recessed arch depths rescale one
                    // axis of the same occupancy grid without changing its cells.
                    for (Direction front : Direction.Plane.HORIZONTAL) {
                        var shape = layout.shape(section, front, false, 8);
                        int boxes = shape.toAabbs().size();
                        total++;
                        if (boxes > MAX_BOXES) failures++;
                        if (boxes > worst) {
                            worst = boxes;
                            facing = front;
                        }
                    }
                    if (worst > MAX_BOXES) {
                        violations.add(style + "_" + form + " section " + section + " " + facing
                                + " = " + worst + " boxes (" + String.join(", ", layout.meshes(section)) + ")");
                    }
                }
            }
        }
        if (failures != 0) {
            throw new AssertionError(failures + " of " + total + " section/facing combinations exceed "
                    + MAX_BOXES + " boxes across " + violations.size() + " sections.\n"
                    + String.join("\n", violations));
        }
    }
}
