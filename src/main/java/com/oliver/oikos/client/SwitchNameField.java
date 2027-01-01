package com.oliver.oikos.client;

import com.oliver.oikos.options.FamilyUi;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Keep vanilla keyboard, selection and clipboard handling. TextFieldWidget measures unstyled
 * strings for mouse positions and scrolling, so a render provider alone misplaces the cursor
 * when the resource pack changes the default font.
 */
final class SwitchNameField extends EditBox {
    private final Font renderer;
    private final Component hint;
    private final Style style;
    private int anchor, first, blink;

    SwitchNameField(Font renderer, int x, int y, int width, Component title, Component hint) {
        super(renderer, x, y, width, 12, title);
        this.renderer = renderer;
        this.hint = hint;
        this.style = FamilyUi.text("").getStyle();
        setBordered(false);
    }

    void tick() {
        blink++;
    }

    @Override public void setHighlightPos(int index) {
        super.setHighlightPos(index);
        anchor = Mth.clamp(index, 0, getValue().length());
    }

    private String visibleText() {
        var handler = renderer.getSplitter();
        String value = getValue();
        int cursor = getCursorPosition();
        int space = getInnerWidth() - 1;
        // Scroll just far enough to show the caret. Backfill after deleting text.
        String before = handler.plainTailByWidth(value.substring(0, cursor), space, style);
        int lastPage = value.length() - handler.plainTailByWidth(value, space, style).length();
        first = Mth.clamp(first, cursor - before.length(), Math.min(cursor, lastPage));
        if (first > 0 && first < value.length() && Character.isLowSurrogate(value.charAt(first))) {
            first++;
        }
        return handler.plainHeadByWidth(value.substring(first), space, style);
    }

    @Override public void onClick(double mouseX, double mouseY) {
        String shown = visibleText();
        int pixel = Math.max(0, Mth.floor(mouseX) - getX());
        moveCursorTo(first + renderer.getSplitter().plainIndexAtWidth(shown, pixel, style), false);
        blink = 0;
    }

    private int pixel(String shown, int index) {
        int count = Mth.clamp(index - first, 0, shown.length());
        return getX() + renderer.width(FamilyUi.text(shown.substring(0, count)));
    }

    @Override public void renderWidget(GuiGraphics dc, int mouseX, int mouseY, float delta) {
        String shown = visibleText();
        int x = getX(), y = getY(), caret = pixel(shown, getCursorPosition());
        if (isFocused() && anchor != getCursorPosition()) {
            int other = pixel(shown, anchor);
            dc.fill(Math.min(caret, other), y - 1, Math.max(caret, other), y + 10, 0x806c613b);
        }
        if (!isFocused() && getValue().isEmpty()) {
            dc.drawString(renderer, FamilyUi.fit(hint.getString(), getInnerWidth()), x, y + 3,
                    0xffc9c3b6, false);
        } else {
            dc.drawString(renderer, FamilyUi.text(shown), x, y + 3, FamilyUi.IVORY, false);
        }
        if (isFocused() && (blink / 6) % 2 == 0)
            dc.fill(caret, y - 1, caret + 1, y + 10, FamilyUi.FOCUS);
    }
}
