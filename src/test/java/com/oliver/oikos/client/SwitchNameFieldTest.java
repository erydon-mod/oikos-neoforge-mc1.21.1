package com.oliver.oikos.client;

import com.oliver.oikos.options.FamilyUi;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SwitchNameFieldTest {
    // The surrounding pack deliberately measures every character as one pixel.
    private static SwitchNameField field(int width) {
        var font = ResourceLocation.fromNamespaceAndPath("oikos", "cinzel");
        var renderer = new Font(id -> { throw new AssertionError(id); }, false) {
            private final StringSplitter metrics = new StringSplitter((ch, style) ->
                    style.getFont().equals(font) ? (ch == 'W' ? 8 : 4) : 1);

            @Override public StringSplitter getSplitter() { return metrics; }
            @Override public String plainSubstrByWidth(String text, int width) {
                return metrics.plainHeadByWidth(text, width, Style.EMPTY);
            }
            @Override public String plainSubstrByWidth(String text, int width, boolean backwards) {
                return backwards ? metrics.plainTailByWidth(text, width, Style.EMPTY)
                        : plainSubstrByWidth(text, width);
            }
        };
        return new SwitchNameField(renderer, 12, 20, width, FamilyUi.text("Switch"), FamilyUi.text("Name"));
    }

    @Test void clickUsesTheDisplayedCinzelWidths() {
        var field = field(100);
        field.setValue("West hall");
        field.onClick(12 + 7, 23);
        assertEquals(0, field.getCursorPosition());
        field.onClick(12 + 13, 23);
        assertEquals(2, field.getCursorPosition());
    }

    @Test void horizontalScrollAndSelectionUseTheSameFont() {
        var field = field(17);
        field.setValue("ABCDEF");
        field.onClick(12, 23);
        assertEquals(2, field.getCursorPosition());
        field.setHighlightPos(5);
        assertEquals("CDE", field.getHighlighted());
        field.insertText("W");
        assertEquals("ABWF", field.getValue());
        field.moveCursorToStart(false);
        field.onClick(12 + 8, 23);
        assertEquals(2, field.getCursorPosition());
    }
}
