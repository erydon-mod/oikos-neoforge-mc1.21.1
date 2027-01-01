package com.oliver.oikos.client;

import com.oliver.oikos.options.FamilyUi;
import com.oliver.oikos.options.OptionsClient;

import com.mojang.blaze3d.systems.RenderSystem;
import com.oliver.oikos.BlindBlock;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.SwitchData;
import com.oliver.oikos.SwitchItem;
import com.oliver.oikos.SwitchLights;
import com.oliver.oikos.SwitchLights.Family;
import com.oliver.oikos.SwitchNetwork;
import com.oliver.oikos.SwitchRack;
import com.oliver.oikos.SwitchSlots;
import com.oliver.oikos.SwitchNetwork.Lamp;
import com.oliver.oikos.SwitchSurvey;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import static com.oliver.oikos.client.LightingControl.radius;
import static com.oliver.oikos.options.FamilyUi.BRONZE;
import static com.oliver.oikos.options.FamilyUi.FOCUS;
import static com.oliver.oikos.options.FamilyUi.INK;
import static com.oliver.oikos.options.FamilyUi.IVORY;
import static com.oliver.oikos.options.FamilyUi.MUTED;

/** Only a full inventory prompts for a slot. The server owns both stacks and the light links. */
public final class SwitchScreen extends Screen {
    // Use dark lettering on Glacium. Light lettering is reserved for stone controls and the map.
    private static final int SEPIA = 0xff694719,
            EDGE = 0xff8e7144,
            RULE = 0x6353300d,
            DISABLED = 0xff6e6a63,
            FADED = 0xffb8b0a2,
            HIGHLIGHT = 0x36a17435,
            WELL = 0xff171715,
            TEAL = 0xff225b57,
            MINT = 0xff96dad1;

    private static final String[] STYLES = {"georgian", "gothic", "modern"};
    private static final ResourceLocation[] ICONS =
            java.util.Arrays.stream(STYLES)
                    .map(n -> ResourceLocation.fromNamespaceAndPath(Oikos.MOD_ID, "textures/gui/" + n + "_switch.png"))
                    .toArray(ResourceLocation[]::new);

    private record Hit(int left, int top, int width, int height, Runnable action) {
        boolean contains(double x, double y) {
            return x >= left && y >= top && x < left + width && y < top + height;
        }
    }

    private final int id, slot;
    private final BlockPos origin;
    private final List<Lamp> lamps;
    private final Map<BlockPos, Family> families = new HashMap<>();
    private final List<Family> filters = new ArrayList<>();
    private Family filter = Family.ALL;
    private boolean filtering;
    private int choice;
    private final Map<BlockPos, Lamp> byKey = new HashMap<>();
    private final Set<BlockPos> linked = new LinkedHashSet<>();
    private final List<Hit> hits = new ArrayList<>();
    private final ClientLevel world;
    private final SwitchRoom room;
    private SwitchNameField name;
    private String input;
    private int style, scroll, clock, noticeUntil, refreshAt;
    private float angle;
    private boolean plan, inventory, waiting, dragging, rotating;
    private boolean choosing, dimming;
    private int dimmerX, dimmerWidth;
    private int chosen = SwitchSlots.AUTO;
    private ItemStack selection = ItemStack.EMPTY;
    private int left,
            right,
            top,
            bottom,
            split,
            mid,
            bar,
            gap,
            listStart,
            listEnd,
            rowHeight,
            sliderX,
            sliderWidth;
    private int mx, my;
    private String notice, tip;
    private BlockPos hover;
    private GuiGraphics dc;

    private static Component tr(String key, Object... args) {
        return FamilyUi.text(Component.translatable("oikos.switch." + key, args));
    }

    private static String label(String key, Object... args) {
        return Component.translatable("oikos.switch." + key, args).getString();
    }

    /** Plain J first offers the targeted block its own editor, including individual lights.
     * Shift bypasses the target entirely. Unhandled targets retain the switch shortcut. */
    static boolean tryBlockOptions(boolean creative, boolean shift, BooleanSupplier openTarget) {
        return creative && !shift && openTarget.getAsBoolean();
    }

    public static void register() {
        LightingControl.load();
        var key =
                KeyBindingHelper.registerKeyBinding(
                        new KeyMapping(
                                "key.oikos.switches",
                                InputConstants.Type.KEYSYM,
                                GLFW.GLFW_KEY_J,
                                "key.categories.oikos"));
        OptionsClient.bind(key);
        ClientTickEvents.END_CLIENT_TICK.register(
                mc -> {
                    while (key.consumeClick()) {
                        if (mc.player == null || mc.level == null || mc.screen != null) continue;
                        if (tryBlockOptions(mc.player.isCreative(), Screen.hasShiftDown(),
                                () -> OptionsClient.openTarget(mc))) continue;
                        if (!ClientPlayNetworking.canSend(SwitchNetwork.REQUEST)) continue;
                        if (mc.player.isCreative()) request(SwitchNetwork.CREATE);
                        else {
                            int first = firstSwitch(mc);
                            if (first >= 0) request(first);
                            else mc.player.displayClientMessage(tr("hold"), true);
                        }
                    }
                });
        ClientPlayNetworking.registerGlobalReceiver(SwitchNetwork.OPEN, (packet, context) -> {
            var mc = context.client();
            if (packet.style() < STYLES.length && mc.level != null && mc.player != null)
                mc.setScreen(new SwitchScreen(mc, packet.id(), packet.slot(), packet.origin(),
                        packet.style(), packet.name(), packet.lamps()));
        });
        ClientPlayNetworking.registerGlobalReceiver(SwitchNetwork.RESULT, (packet, context) -> {
            if (context.client().screen instanceof SwitchScreen screen && screen.id == packet.id())
                screen.receive(packet.result(), packet.slot());
        });
    }

    private static int firstSwitch(Minecraft mc) {
        var slots = items(mc);
        return slots.isEmpty() ? -1 : slots.get(0);
    }

    private static void request(int slot) {
        ClientPlayNetworking.send(new SwitchNetwork.Request(slot));
    }

    private SwitchScreen(
            Minecraft mc,
            int id,
            int slot,
            BlockPos origin,
            int style,
            String input,
            List<Lamp> lamps) {
        super(tr("title"));
        this.world = mc.level;
        this.id = id;
        this.slot = slot;
        this.origin = origin;
        this.style = style;
        this.input = input;
        this.lamps = lamps;
        for (var lamp : lamps) {
            byKey.put(lamp.key(), lamp);
            if (world.hasChunkAt(lamp.body()))
                families.put(lamp.key(), SwitchLights.family(world.getBlockState(lamp.body())));
            if (lamp.linked()) linked.add(lamp.key());
        }
        for (var type : Family.values()) {
            if (type == Family.ALL || families.values().stream().anyMatch(type::includes))
                filters.add(type);
        }
        this.room = new SwitchRoom(world, origin, lamps.stream().map(Lamp::body).toList());
        this.angle = 213 - 90 * Math.round(mc.player.getYRot() / 90);
    }

    @Override
    protected void init() {
        gap = Mth.clamp(width / 64, 5, 13);
        // Keep six pixels of marble and bronze clear around every interactive control.
        left = 6 + Math.max(3, (width - 810) / 2);
        right = width - left;
        top = 6 + Math.max(3, (height - 478) / 2);
        bottom = height - top;
        split = right - Mth.clamp((right - left) * 31 / 100, 121, 238);
        mid = top + Mth.clamp((bottom - top) / 10, 24, 36);
        bar = bottom - Mth.clamp((bottom - top) / 15, 15, 24);
        rowHeight = Mth.clamp((bar - mid) / 11, 14, 22);
        int pad = gap + 2;
        name = new SwitchNameField(font, split + pad + 5, mid + pad + 16,
                right - split - 2 * pad - 9, tr("name"), tr("placeholder"));
        name.setMaxLength(SwitchData.MAX_NAME);
        name.setValue(input);
        name.setResponder(value -> input = value);
        addRenderableWidget(name);
    }

    private boolean inRange(Lamp lamp) {
        long x = lamp.body().getX() - origin.getX(), z = lamp.body().getZ() - origin.getZ();
        return x * x + z * z <= radius * radius && room.available(lamp.body());
    }

    private void link(BlockPos key) {
        if (linked.remove(key)) return;
        if (linked.size() >= SwitchData.MAX_LIGHTS) {
            message(label("limit", SwitchData.MAX_LIGHTS));
            return;
        }
        linked.add(key);
        scroll = Math.max(0, linked.size() - Math.max(1, (listEnd - listStart) / rowHeight));
    }

    private void submit(boolean save) {
        if (waiting || linked.isEmpty() || save && !SwitchData.validName(input)) return;
        boolean confirm = choosing && save && chosen != SwitchSlots.AUTO && !selection.isEmpty();
        waiting = true;
        ClientPlayNetworking.send(new SwitchNetwork.Apply(id, save, style, input, List.copyOf(linked),
                confirm ? chosen : SwitchSlots.AUTO,
                confirm ? SwitchSlots.preview(selection, world.registryAccess()) : 0));
    }

    private boolean saved;
    private int savedSlot = SwitchSlots.AUTO;

    private void receive(SwitchNetwork.Result result, int dest) {
        waiting = false;
        boolean retry = choosing;
        choosing = false;
        switch (result) {
            case SAVED -> {
                if (slot == SwitchNetwork.PLACED) {
                    minecraft.player.displayClientMessage(tr("updated"), true);
                    onClose();
                    return;
                }
                saved = true;
                savedSlot = dest;
                inventory = true;
                scroll = 0;
                noticeUntil = 0;
                hits.clear();
            }
            case TESTED -> refreshAt = clock + 3;
            case FULL -> {
                if (slot == SwitchNetwork.CREATE) {
                    choosing = true;
                    dragging = rotating = false;
                    setFocused(null);
                    name.setFocused(false);
                    name.visible = false;
                    hits.clear();
                    choose(SwitchSlots.AUTO);
                    if (retry) message(label("changed"));
                } else message(label("full"));
            }
            case INVALID -> message(label("invalid"));
            case UNAVAILABLE -> message(label("unavailable"));
        }
    }

    private void message(String text) {
        notice = text;
        noticeUntil = clock + 72;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        LightingControl.save();
        room.close();
    }

    @Override
    public void tick() {
        if (minecraft.level != world || minecraft.player == null || !minecraft.player.isAlive()) {
            onClose();
            return;
        }
        clock++;
        name.tick();
        if (clock == refreshAt || clock % 5 == 0) room.refresh();
    }

    private boolean over(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void fill(int x, int y, int w, int h, int color) {
        if (w > 0 && h > 0) dc.fill(x, y, x + w, y + h, color);
    }

    private void border(int x, int y, int w, int h, int col) {
        dc.renderOutline(x, y, w, h, col);
    }

    private void text(String msg, int x, int y, int color) {
        // Cinzel's ink begins three pixels above the nominal Minecraft line.
        dc.drawString(font, FamilyUi.text(msg), x, y + 3, color, false);
    }

    private String fit(String s, int w) {
        return w <= 0 ? "" : FamilyUi.fit(s, w).getString();
    }

    private void centre(String s, int x, int y, int w, int h, int color) {
        s = fit(s, w - 4);
        text(s, x + (w - FamilyUi.width(s)) / 2, y + (h - 8) / 2, color);
    }

    private void rightText(String s, int x, int y, int color) {
        text(s, x - FamilyUi.width(s), y, color);
    }

    private void wrapped(String s, int x, int y, int w, int bottom) {
        for (var line : font.split(FamilyUi.text(s), w)) {
            if (y + 10 > bottom) {
                if (over(x, y - 12, w, 12)) tip = s;
                break;
            }
            dc.drawString(font, line, x, y + 3, MUTED, false);
            y += 12;
        }
    }

    private void hit(int x, int y, int w, int h, Runnable fn) {
        hits.add(new Hit(x, y, w, h, fn));
    }

    private void button(String s, int x, int y, int w, int h, boolean active, Runnable fn) {
        control(s, x, y, w, h, active, false, fn);
    }

    private void gold(String s, int x, int y, int w, int h, Runnable fn) {
        control(s, x, y, w, h, false, true, fn);
    }

    private void control(String s, int x, int y, int w, int h, boolean selected, boolean primary, Runnable fn) {
        boolean enabled = fn != null && !waiting, hot = enabled && over(x, y, w, h);
        FamilyUi.control(dc, x, y, w, h, hot || selected, enabled);
        if (primary && enabled) fill(x + 4, y + 4, w - 8, h - 8, 0x28d49328);
        int colour = !enabled ? FADED : selected || hot || primary ? FOCUS : IVORY;
        if (w <= 16 && s.length() == 1) {
            // Keep the marble veins clear of these very small symbols.
            fill(x + 4, y + 4, w - 8, h - 8, 0xab080704);
            symbol(s.charAt(0), x + w / 2, y + h / 2, colour);
        } else {
            FamilyUi.buttonText(dc, FamilyUi.text(s), x, y, w, h, colour);
            if (hot && FamilyUi.width(s) > w - 8) tip = s;
        }
        if (enabled) hit(x, y, w, h, fn);
    }

    // Half-pixel strokes keep the small arrows clear of the inner bronze frame.
    private void symbol(char sign, int x, int y, int colour) {
        var matrices = dc.pose();
        matrices.pushPose();
        matrices.translate(x, y, 0);
        matrices.scale(.5f, .5f, 1);
        switch (sign) {
            case '×' -> {
                for (int i = -5; i < 5; i++) {
                    fill(i - 1, i, 2, 1, colour);
                    fill(-i - 2, i, 2, 1, colour);
                }
            }
            case '↺' -> {
                // The arrowhead points left along the top arc.
                fill(-4, -4, 7, 2, colour);
                fill(3, -3, 2, 2, colour);
                fill(4, -1, 2, 4, colour);
                fill(3, 3, 2, 2, colour);
                fill(-3, 4, 6, 2, colour);
                fill(-5, 3, 2, 2, colour);
                fill(-6, 1, 2, 2, colour);
                for (int i = 0; i < 4; i++) fill(-6 + i, -3 - i, 1, 2 * i + 1, colour);
            }
            default -> {
                int direction = sign == '‹' ? -1 : 1;
                for (int i = 0; i < 5; i++) {
                    int column = direction * (2 - i) - 1;
                    fill(column, i, 2, 1, colour);
                    fill(column, -i - 1, 2, 1, colour);
                }
            }
        }
        matrices.popPose();
    }

    private void icon(int i, int x, int y, int size) {
        RenderSystem.enableBlend();
        dc.blit(ICONS[i], x, y, 0, 0, size, size, size, size);
    }

    @Override public void renderBackground(GuiGraphics ctx, int x, int y, float delta) {}

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        this.dc = ctx;
        mx = mouseX;
        my = mouseY;
        hits.clear();
        tip = null;
        hover = null;
        FamilyUi.background(dc, width, height);
        if (choosing) {
            drawSlots();
            return;
        }
        FamilyUi.panel(dc, left - 6, top - 6, right - left + 12, bottom - top + 12);
        fill(left + 2, mid, right - left - 4, 1, EDGE);
        fill(split, mid, 1, bar - mid, EDGE);
        fill(left + 2, bar, right - left - 4, 1, EDGE);
        int titleY = (top + mid - 8) / 2;
        int markHeight = Math.min(mid - top - 4, 26);
        int markWidth = Mth.ceil(2.6F * markHeight);
        FamilyUi.mark(dc, Oikos.MOD_ID, left + gap + markWidth / 2, (top + mid - markHeight) / 2, markHeight);
        int tx = left + gap * 2 + markWidth;
        fill(tx, titleY - 2, 1, 13, EDGE);
        int bw = Math.min(96, FamilyUi.width(label("inventory")) + 13);
        int bx = right - gap - 21 - bw;
        text(fit(label("title"), bx - tx - gap * 2), tx + gap, titleY, INK);
        button(
                label(saved ? "close" : "inventory"),
                bx,
                titleY - 4,
                bw,
                16,
                inventory,
                () -> {
                    if (saved) {
                        onClose();
                        return;
                    }
                    inventory = !inventory;
                    scroll = 0;
                });
        button("×", right - gap - 15, titleY - 4, 15, 16, false, this::onClose);
        name.visible = !inventory;
        if (inventory) drawInventory();
        else drawEditor();
        drawMap();
        if (!inventory) super.render(ctx, mouseX, mouseY, delta);
        String footer = inventory ? label("item_hint") : label("light_hint");
        int yy = bar + (bottom - bar - 8) / 2;
        text(fit(footer, split - left - gap * 2), left + gap, yy, MUTED);
        int lx = left + gap + FamilyUi.width(footer) + 2 * gap;
        var captions = List.of(label("available"), label("selected"), label("you"));
        if (!inventory
                && lx + captions.stream().mapToInt(FamilyUi::width).sum() + 60 < split) {
            int i = 0;
            for (var l : captions) {
                int c = i == 0 ? INK : i == 1 ? SEPIA : TEAL;
                if (i == 2) diamond(lx + 3, yy + 3, 3, c);
                else {
                    disc(lx + 3, yy + 3, 3, c);
                    if (i == 0) disc(lx + 3, yy + 3, 2, IVORY);
                }
                text(l, lx + 10, yy, MUTED);
                lx += FamilyUi.width(l) + 20;
                i++;
            }
        }
        rightText("Esc  " + label("close"), right - gap, yy, MUTED);
        if (noticeUntil > clock) tip = notice;
        if (tip != null) FamilyUi.tooltip(ctx, FamilyUi.text(tip), mouseX, mouseY);
        dc = null;
    }

    private String title(BlockPos pos) {
        if (!world.hasChunkAt(pos)) return label("missing");
        var state = world.getBlockState(pos);
        return SwitchLights.candidate(state)
                ? state.getBlock().getName().getString()
                : label("missing");
    }

    private int rows(int n) {
        int rows = Math.max(1, (listEnd - listStart) / rowHeight);
        scroll = Mth.clamp(scroll, 0, Math.max(0, n - rows));
        if (n > rows) {
            int length = listEnd - listStart;
            fill(right - 5, listStart, 1, length, RULE);
            fill(
                    right - 5,
                    listStart + length * scroll / n,
                    1,
                    Math.max(3, length * rows / n),
                    SEPIA);
        }
        return rows;
    }

    private void drawEditor() {
        int x = split + gap + 2, w = right - x - gap - 2, y = mid + gap + 2;
        text(label("name"), x, y, MUTED);
        FamilyUi.control(dc, x, y + 11, w, 18, name.isFocused() || name.isMouseOver(mx, my), true);
        if (name.isFocused()) border(x, y + 11, w, 18, FOCUS);
        y += 31 + gap;
        int sw = (w - 6) / 3;
        boolean compact = sw < 49 || bar - mid < 235;
        String design = label("design");
        text(fit(compact ? design + " · " + label(STYLES[style]) : design, w), x, y, MUTED);
        int iconSize = Math.min(sw - 3, Mth.clamp((bar - mid) / 7, 16, 42));
        int ph = iconSize + (compact ? 2 : 14);
        y += 11;
        for (int i = 0; i < 3; i++) {
            int dx = x + i * (sw + 3), n = i;
            boolean focus = style == i, hot = over(dx, y, sw, ph);
            FamilyUi.control(dc, dx, y, sw, ph, hot || focus, true);
            if (focus) border(dx, y, sw, ph, FOCUS);
            int art = iconSize - (compact ? 6 : 4);
            icon(i, dx + (sw - art) / 2, y + 4, art);
            String styleName = label(STYLES[i]);
            if (!compact) centre(styleName, dx, y + iconSize, sw, 13, focus ? FOCUS : IVORY);
            if (slot != SwitchNetwork.PLACED) hit(dx, y, sw, ph, () -> style = n);
            if (hot)
                tip =
                        slot == SwitchNetwork.PLACED
                                ? label("locked")
                                : Oikos.SWITCHES.get(i).getName().getString();
        }
        y += ph + gap;
        String clear = label("clear");
        int clearWidth = FamilyUi.width(clear);
        text(fit(label("links") + "  " + linked.size(), w - clearWidth - 4), x, y, SEPIA);
        rightText(clear, x + w, y, linked.isEmpty() ? DISABLED : MUTED);
        hit(x + w - clearWidth - 2, y - 2, clearWidth + 4, 13, () -> linked.clear());
        int bh = Mth.clamp((bar - mid) / 11, 16, 24),
                saveY = bar - gap - bh - 1,
                testY = saveY - bh - 3;
        listStart = y + 12;
        listEnd = testY - 3;
        fill(x, listStart, w, 1, RULE);
        int rows = rows(linked.size());
        if (linked.isEmpty()) {
            wrapped(label("choose"), x, listStart + 3, w, listEnd);
        } else {
            int at = 0;
            for (var key : linked) {
                int index = at++ - scroll;
                if (index < 0 || index >= rows) continue;
                var lamp = byKey.get(key);
                if (lamp == null) continue;
                int oy = listStart + index * rowHeight;
                boolean onScreen = inRange(lamp) && matches(lamp);
                String title = title(lamp.body());
                if (over(x, oy, w, rowHeight)) {
                    fill(x, oy + 1, w, rowHeight - 1, HIGHLIGHT);
                    hover = key;
                    tip = label("unlink", title) + (onScreen ? "" :
                            " · " + label(inRange(lamp) ? "filtered" : "out"));
                }
                int ty = oy + (rowHeight - 8) / 2;
                if (onScreen) diamond(x + 5, ty + 4, 2, SEPIA);
                else border(x + 3, ty + 2, 5, 5, DISABLED);
                text(fit(title, w - 24), x + 12, ty, onScreen ? INK : MUTED);
                symbol('×', x + w - 5, ty + 4, MUTED);
                hit(x, oy, w, rowHeight, () -> link(key));
                fill(x, oy + rowHeight, w, 1, RULE);
            }
        }
        SwitchLights.Power lights = null, blinds = null;
        for (var key : linked) {
            var state = room.power(byKey.get(key).body());
            if (state == SwitchLights.Power.MISSING) continue;
            if (state.blind()) {
                blinds = blinds == null || blinds == state ? state : SwitchLights.Power.CLOSED;
            } else if (lights == null || !state.on()) lights = state;
        }
        var status = lights != null ? lights : blinds != null ? blinds : SwitchLights.Power.OFF;
        var caption = label(status.name().toLowerCase(java.util.Locale.ROOT));
        text(fit(label("test"), w - 30 - FamilyUi.width(caption)), x,
                testY + (bh - 8) / 2, linked.isEmpty() ? DISABLED : INK);
        rightText(
                caption,
                x + w - 24,
                testY + (bh - 8) / 2,
                linked.isEmpty() ? DISABLED : SEPIA);
        int toggleY = testY + (bh - 10) / 2;
        fill(x + w - 20, toggleY, 20, 10, status.on() ? SEPIA : DISABLED);
        int thumb = status == SwitchLights.Power.TILTED ? 14 : status.on() ? 9 : 18;
        fill(x + w - thumb, toggleY + 2, 7, 6, status.on() ? FOCUS : IVORY);
        if (over(x, testY, w, bh)) tip = label("test_hint");
        hit(x, testY, w, bh, () -> submit(false));
        boolean create =
                slot == SwitchNetwork.CREATE || (slot >= 0 && SwitchData.read(stack(slot)) == null);
        gold(
                label(create ? "add" : "save"),
                x,
                saveY,
                w,
                bh,
                !linked.isEmpty() && SwitchData.validName(input) ? () -> submit(true) : null);
    }

    private static List<Integer> items(Minecraft mc) {
        var slots = new ArrayList<Integer>();
        int extras = ClientSwitchRack.extraSlots();
        var inventory = mc.player.getInventory();
        for (int i = 0; i < 36 + extras; i++) {
            int slot = SwitchSlots.slotAt(i, extras);
            if (ClientSwitchRack.stack(inventory, slot).getItem() instanceof SwitchItem)
                slots.add(slot);
        }
        if (inventory.getItem(40).getItem() instanceof SwitchItem) slots.add(40);
        return slots;
    }

    private ItemStack stack(int slot) {
        return ClientSwitchRack.stack(minecraft.player.getInventory(), slot);
    }

    private void choose(int slot) {
        chosen = slot;
        selection = slot == SwitchSlots.AUTO ? ItemStack.EMPTY : stack(slot).copy();
        noticeUntil = 0;
    }

    private void cancelChoice() {
        if (waiting) return;
        choosing = false;
        choose(SwitchSlots.AUTO);
        hits.clear();
    }

    private void confirmSlot() {
        if (!choosing || waiting || chosen == SwitchSlots.AUTO) return;
        if (!ItemStack.matches(selection, stack(chosen))) {
            choose(SwitchSlots.AUTO);
            message(label("changed"));
            return;
        }
        submit(true);
    }

    /**
     * Keep the draft and room intact behind the picker. List logical hotbar slots in order even
     * while Lithotheca is returning the held item.
     */
    private void drawSlots() {
        int extras = ClientSwitchRack.extraSlots();
        int extraRows = (extras + 8) / 9;
        int rows = 4 + extraRows;
        int cell = Mth.clamp(Math.min((height - 112) / rows, (width - 102) / 9), 19, 28);
        int w = Math.min(width - 12, 9 * cell + 112);
        int h = 98 + rows * cell + (extras == 0 ? 5 : 10);
        int x = (width - w) / 2, y = (height - h) / 2;
        int grid = x + w - 9 * cell - 8;
        FamilyUi.panel(dc, x - 5, y - 5, w + 10, h + 10);
        fill(x + 8, y + 31, w - 16, 1, EDGE);
        icon(style, x + 5, y + 2, 27);
        text(fit(label("full"), w - 46), x + 36, y + 6, SEPIA);
        text(fit(input, w - 46), x + 36, y + 17, INK);
        int rowY = y + 37;
        ItemStack hovered = ItemStack.EMPTY;
        for (int group = 0; group < 3; group++) {
            int count = group == 0 ? 9 : group == 1 ? extras : 27;
            if (count == 0) continue;
            int first = group == 0 ? 0 : group == 1 ? SwitchRack.FIRST_EXTRA : 9;
            String title = group == 1 ? "Lithotheca" : label(group == 0 ? "hotbar" : "inventory");
            text(fit(title, grid - x - 12), x + 8, rowY + (cell - 9) / 2, MUTED);
            for (int i = 0; i < count; i++) {
                int index = first + i;
                var item = stack(index);
                int sx = grid + i % 9 * cell, sy = rowY + i / 9 * cell;
                boolean focus = index == chosen;
                boolean hot = over(sx, sy, cell - 1, cell - 1);
                FamilyUi.control(dc, sx, sy, cell - 1, cell - 1, hot || focus, true);
                if (focus) border(sx, sy, cell - 1, cell - 1, FOCUS);
                int pad = (cell - 17) / 2;
                dc.renderItem(item, sx + pad, sy + pad);
                // Keep durability and cooldown overlays, but supply the count in the menu font.
                dc.renderItemDecorations(font, item, sx + pad, sy + pad, "");
                if (item.getCount() > 1) {
                    var quantity = FamilyUi.text(Integer.toString(item.getCount()));
                    dc.pose().pushPose();
                    dc.pose().translate(0, 0, 200);
                    dc.drawString(font, quantity, sx + pad + 17 - FamilyUi.width(quantity),
                            sy + pad + 12, IVORY, true);
                    dc.pose().popPose();
                }
                hit(sx, sy, cell - 1, cell - 1, () -> choose(index));
                if (hot) hovered = item;
            }
            rowY += (count + 8) / 9 * cell + 5;
        }
        int foot = y + h - 56;
        fill(x + 8, foot, w - 16, 1, EDGE);
        boolean ready = chosen != SwitchSlots.AUTO;
        if (ready && !selection.isEmpty()) {
            text(
                    fit(selection.getCount() + " × " + selection.getHoverName().getString(), w - 16),
                    x + 8,
                    foot + 5,
                    SEPIA);
            text(fit(label("drop_hint"), w - 16), x + 8, foot + 16, INK);
        } else {
            String hint = clock < noticeUntil ? notice : label(ready ? "use_empty" : "pick_slot");
            centre(hint, x + 5, foot, w - 10, 28, INK);
        }
        int bw = (w - 20) / 2;
        button(label("back"), x + 8, foot + 29, bw, 19, false, this::cancelChoice);
        gold(
                label(ready && selection.isEmpty() ? "save" : "drop_save"),
                x + w - 8 - bw,
                foot + 29,
                bw,
                19,
                ready ? this::confirmSlot : null);
        if (!hovered.isEmpty()) {
            var lines = Screen.getTooltipFromItem(minecraft, hovered).stream().map(FamilyUi::text).toList();
            dc.renderTooltip(font, lines, hovered.getTooltipImage(), mx, my);
        }
    }

    private static String location(int slot) {
        if (slot == 40) return label("offhand");
        if (slot >= SwitchRack.FIRST_EXTRA)
            return "Lithotheca " + (slot - SwitchRack.FIRST_EXTRA + 1);
        if (slot < 9) return label("hotbar") + " " + (slot + 1);
        return label("backpack", slot / 9, slot % 9 + 1);
    }

    private static boolean needsSwap(int index) {
        return (index >= 9 && index < 36) || index == 40;
    }

    private String holdHint(int index) {
        if (!needsSwap(index)) return label("equip_hint");
        var pack = minecraft.player.getInventory();
        int target = SwitchSlots.hotbarTarget(pack.selected, pack::getItem);
        if (target < 0) return label("changed");
        return label(pack.getItem(target).isEmpty() ? "move_hint" : "swap_hint", location(target));
    }

    private void hold(int index) {
        if (waiting || !inventory || !(stack(index).getItem() instanceof SwitchItem)) return;
        var player = minecraft.player;
        var pack = player.getInventory();
        int target = index;
        if (needsSwap(index)) {
            // Use the same swap as pressing a number key over an inventory
            // slot. Both stacks retain their NBT and neither needs free space.
            var handler = player.inventoryMenu;
            int source = handler.findSlot(pack, index).orElse(-1);
            target = SwitchSlots.hotbarTarget(pack.selected, pack::getItem);
            if (player.containerMenu != handler
                    || source < 0
                    || target < 0
                    || minecraft.gameMode == null) {
                message(label("changed"));
                return;
            }
            var expected = pack.getItem(index).copy();
            minecraft.gameMode.handleInventoryMouseClick(
                    handler.containerId, source, target, ClickType.SWAP, player);
            if (!ItemStack.matches(expected, pack.getItem(target))) {
                message(label("changed"));
                return;
            }
        }
        if (ClientSwitchRack.select(minecraft, target)) onClose();
        else message(label("changed"));
    }

    private void drawInventory() {
        int x = split + gap + 2, w = right - x - gap - 2, y = mid + gap + 3;
        var slots = items(minecraft);
        // Several switches can have exactly the same name, design and links.
        // Only the server knows where this particular one was saved.
        if (savedSlot >= 0 && slots.remove(Integer.valueOf(savedSlot))) slots.add(0, savedSlot);
        text(fit(label("inventory") + "  " + slots.size(), w), x, y, INK);
        y += 16;
        if (saved) {
            text(fit(label(slot == SwitchNetwork.CREATE ? "saved" : "updated"), w), x, y, TEAL);
            y += 16;
        }
        listStart = y;
        listEnd = bar - gap - (saved ? 26 : 47);
        int row = 46;
        int n = Math.max(1, (listEnd - listStart) / row);
        scroll = Mth.clamp(scroll, 0, Math.max(0, slots.size() - n));
        if (slots.isEmpty()) wrapped(label("empty"), x, y, w, listEnd);
        String action = label("equip");
        int bw = Math.min(w / 3, Math.max(34, FamilyUi.width(action) + 10));
        int bx = x + w - 5 - bw;
        for (int i = scroll; i < Math.min(slots.size(), scroll + n); i++) {
            int j = slots.get(i);
            var stack = stack(j);
            var data = SwitchData.read(stack);
            int design = Oikos.SWITCHES.indexOf(((SwitchItem) stack.getItem()).getBlock());
            int by = y + 14;
            boolean equip = over(bx, by, bw, 16);
            boolean hot = !equip && over(x, y, w, row - 3);
            boolean current = j == (saved ? savedSlot : slot);
            if (current || hot) fill(x, y, w, row - 3, HIGHLIGHT);
            border(x, y, w, row - 3, current ? SEPIA : hot ? EDGE : RULE);
            int tx = x + 6;
            if (w >= 158) {
                icon(design, x + 2, y + 5, 32);
                tx = x + 36;
            }
            int tw = bx - tx - 3;
            String title = stack.getHoverName().getString();
            String where = location(j);
            int full = w + x - tx - 4;
            text(fit(title, full), tx, y + 4, INK);
            text(
                    fit(
                            label(STYLES[design])
                                    + (data == null ? "" : " · " + data.lights().size()),
                            tw),
                    tx,
                    y + 17,
                    MUTED);
            text(fit(where, full), tx, y + 31, current ? SEPIA : TEAL);
            if (hot) tip = title + " · " + where;
            if (equip) tip = holdHint(j);
            hit(x, y, w, row - 3, () -> request(j));
            Runnable take =
                    () -> {
                        if (ItemStack.matches(stack, stack(j))) hold(j);
                        else message(label("changed"));
                    };
            if (current) gold(action, bx, by, bw, 16, take);
            else button(action, bx, by, bw, 16, false, take);
            y += row;
        }
        if (slots.size() > n) {
            int length = listEnd - listStart;
            fill(right - 5, listStart, 1, length, RULE);
            fill(
                    right - 5,
                    listStart + length * scroll / slots.size(),
                    1,
                    length * n / slots.size(),
                    SEPIA);
        }
        if (!saved)
            button(
                    label("back"),
                    x,
                    bar - gap - 42,
                    w,
                    18,
                    false,
                    () -> {
                        inventory = false;
                        scroll = 0;
                    });
        if (minecraft.player.isCreative())
            gold(label("new"), x, bar - gap - 21, w, 21, () -> request(SwitchNetwork.CREATE));
        else button(label("close"), x, bar - gap - 21, w, 21, false, this::onClose);
    }

    private void dim(double x) {
        PictureLighting.intensity = LightingControl.fromTrack((x - dimmerX) / dimmerWidth);
    }

    private void drawBrightness(int x, int y, int width) {
        int leftWidth = Math.min(width / 3, FamilyUi.width(label("brightness")) + 9);
        text(fit(label("brightness"), leftWidth - 4), x, y + 4, INK);
        dimmerX = x + leftWidth;
        dimmerWidth = Math.max(10, width - leftWidth - 57);
        int handle = dimmerX + Math.round(dimmerWidth * (PictureLighting.intensity - LightingControl.MIN)
                / (float) (LightingControl.MAX - LightingControl.MIN));
        fill(dimmerX, y + 7, dimmerWidth, 2, RULE);
        fill(dimmerX, y + 7, handle - dimmerX, 2, SEPIA);
        diamond(handle, y + 8, 4, SEPIA);
        rightText(PictureLighting.intensity + "%", x + width - 20, y + 4, SEPIA);
        if (over(x, y, width, 16)) tip = label("brightness_hint");
        hit(dimmerX - 4, y, dimmerWidth + 8, 16, () -> {
            dimming = true;
            dim(mx);
        });
        button("↺", x + width - 16, y, 16, 16, false, () -> PictureLighting.intensity = 100);
    }

    private boolean matches(Lamp lamp) {
        return filter.includes(families.getOrDefault(lamp.key(), Family.ALL));
    }

    private static String caption(Family type) {
        return label("filter." + type.name().toLowerCase(java.util.Locale.ROOT));
    }

    private void selectFilter(int index) {
        filter = filters.get(index);
        filtering = false;
    }

    private void drawFilters(int x, int y, int width) {
        // Eat the click which dismisses the menu, even over a pin or the name field.
        tip = null;
        hits.clear();
        hit(0, 0, this.width, height, () -> filtering = false);
        int step = Math.min(17, (bottom - y - 2) / filters.size());
        int w = Math.max(width, Math.min(split - gap - x,
                filters.stream().mapToInt(f -> FamilyUi.width(caption(f))).max().orElse(0) + 24));
        int h = step * filters.size() + 2;
        fill(x + 2, y + 2, w, h, 0x77000000);
        fill(x, y, w, h, WELL);
        border(x, y, w, h, BRONZE);
        for (int i = 0; i < filters.size(); i++) {
            int top = y + i * step + 1, index = i;
            var type = filters.get(i);
            boolean active = over(x, top, w, step) || choice == i;
            if (active) fill(x + 1, top, w - 2, step, HIGHLIGHT);
            if (type == filter) diamond(x + 7, top + step/2, 2, BRONZE);
            text(fit(caption(type), w - 18), x + 13, top + (step - 8)/2, active || type == filter ? FOCUS : IVORY);
            hit(x, top, w, step, () -> selectFilter(index));
        }
    }

    private void drawMap() {
        int x = left + gap + 1, w = split - x - gap, topY = mid + gap;
        int tab = Mth.clamp(w / 5, 38, 56);
        int end = split - gap;
        button(label("room"), end - 2 * tab, topY, tab, 16, !plan, () -> plan = false);
        button(label("plan"), end - tab, topY, tab, 16, plan, () -> plan = true);
        var visible = lamps.stream().filter(this::inRange).filter(this::matches).toList();
        String count = label("count", visible.size(), lamps.stream().filter(this::matches).count());
        int tw = w - tab * 2 - 3, fw = Math.min(tw, 116);
        boolean hot = over(x, topY, fw, 16);
        FamilyUi.control(dc, x, topY, fw, 16, filtering || hot, true);
        text(fit(caption(filter), fw - 18), x + 5, topY + 3, filter == Family.ALL ? IVORY : FOCUS);
        for (int i = 0; i < 3; i++)
            fill(x + fw - 10 + i, topY + (filtering ? 9 - i : 7 + i), 5 - 2*i, 1, BRONZE);
        hit(x, topY, fw, 16, () -> {
            choice = filters.indexOf(filter);
            filtering = true;
        });
        if (tw >= fw + 8 + FamilyUi.width(count)) text(count, x + fw + 7, topY + 3, MUTED);
        else if (hot) tip = count;
        int y = bar - gap - 17;
        fill(left + 1, y - 4, split - left - 1, 1, RULE);
        int rw = w < 215 ? 0 : Math.min(54, FamilyUi.width(label("range")) + 9);
        if (rw > 0) text(fit(label("range"), rw - 5), x, y + 4, INK);
        String action = label(filter == Family.ALL ? "all" : "link_shown");
        int linkWidth =
                inventory
                        ? 0
                        : Math.min(w / 3, Math.max(36, FamilyUi.width(action) + 10));
        if (!inventory)
            button(
                    action,
                    end - linkWidth,
                    y,
                    linkWidth,
                    16,
                    false,
                    () -> {
                        for (var l : visible) if (!linked.contains(l.key())) link(l.key());
                    });
        String distance = label("blocks", radius);
        int dw = Math.min(w / 3, FamilyUi.width(distance) + 8);
        rightText(fit(distance, dw - 4), end - linkWidth - 4, y + 4, SEPIA);
        sliderX = x + rw + 2;
        sliderWidth = w - rw - linkWidth - dw - 10;
        int handle = sliderX + Math.round(sliderWidth * (radius - 2f) / (SwitchSurvey.RADIUS - 2));
        fill(sliderX, y + 7, sliderWidth, 2, RULE);
        fill(sliderX, y + 7, handle - sliderX, 2, SEPIA);
        diamond(handle, y + 8, 4, SEPIA);
        if (over(sliderX - 4, y, sliderWidth + 8, 16)) tip = label("scan");
        hit(
                sliderX - 4,
                y,
                sliderWidth + 8,
                16,
                () -> {
                    dragging = true;
                    range(mx);
                });
        y -= 18;
        drawBrightness(x, y, w);
        int sceneY = topY + (bar - mid > 210 ? 21 : 17), h = y - 5 - sceneY;
        FamilyUi.preview(dc, x, sceneY, w, h);
        room.draw(dc, x + 3, sceneY + 3, w - 6, h - 6, angle, plan, radius, dimming);
        var matrices = dc.pose();
        matrices.pushPose();
        matrices.translate(0, 0, 180);
        if (!plan) {
            button("‹", x + 4, y - 23, 14, 14, false, () -> angle -= 30);
            button("›", x + 19, y - 23, 14, 14, false, () -> angle += 30);
            if (over(x + 4, y - 23, 29, 14)) tip = label("drag");
        }
        // Submit leader lines, pins and check marks together, even with hundreds of fittings.
        dc.drawManaged(() -> drawPins(visible, x, w, end, sceneY, sceneY + h + 5));
        if (filtering) {
            matrices.translate(0, 0, 40);
            drawFilters(x, topY + 15, fw);
        }
        matrices.popPose();
    }

    private void drawPins(List<Lamp> visible, int x, int w, int end, int sceneY, int y) {
        var here = room.project(Vec3.atCenterOf(origin));
        diamond(Math.round(here.x), Math.round(here.y), 4, WELL);
        diamond(Math.round(here.x), Math.round(here.y), 3, MINT);
        if (over(Math.round(here.x) - 4, Math.round(here.y) - 4, 9, 9)) tip = label("you");
        var taken = new ArrayList<Hit>();
        int r = w < 250 ? 5 : 6;
        taken.add(
                new Hit(
                        Math.round(here.x) - r - 4,
                        Math.round(here.y) - r - 4,
                        2 * r + 9,
                        2 * r + 9,
                        null));
        if (!plan) taken.add(new Hit(x + 4 - r, y - 23 - r, 29 + 2 * r, 14 + 2 * r, null));
        for (var lamp : visible) {
            var p = room.project(SwitchRoom.centre(world, lamp.body()));
            int px = Math.round(p.x), py = Math.round(p.y);
            int hx = Mth.clamp(px, x + r, end - r),
                    hy = Mth.clamp(py - (plan ? 0 : 12), sceneY + r, y - r - 6);
            // Displace overlapping pins, keeping a leader to the original fitting.
            int cx = hx, cy = hy;
            for (int j = 0; j < 80; j++) {
                boolean free = true;
                for (var other : taken)
                    if (other.contains(hx, hy)) {
                        free = false;
                        break;
                    }
                if (free) break;
                int k = j / 8 + 1;
                int dx =
                        switch (j % 8) {
                            case 0, 3, 4 -> 1;
                            case 1, 5, 6 -> -1;
                            default -> 0;
                        };
                int dy =
                        switch (j % 8) {
                            case 2, 3, 5 -> -1;
                            case 4, 6, 7 -> 1;
                            default -> 0;
                        };
                hx = Mth.clamp(cx + dx * k * (2 * r + 3), x + r, end - r);
                hy = Mth.clamp(cy + dy * k * (2 * r + 3), sceneY + r, y - r - 6);
            }
            taken.add(new Hit(hx - 2 * r - 2, hy - 2 * r - 2, 4 * r + 5, 4 * r + 5, null));
            boolean hot = over(hx - r - 1, hy - r - 1, 2 * r + 3, 2 * r + 3);
            boolean selected = linked.contains(lamp.key());
            int color = hot || lamp.key().equals(hover) ? MINT : selected ? BRONZE : IVORY;
            var device = world.getBlockState(lamp.body());
            boolean blind = device.getBlock() instanceof BlindBlock;
            if (hot)
                tip =
                        title(lamp.body())
                                + "  ·  "
                                + label(blind ? device.getValue(BlindBlock.POSITION).getSerializedName() : room.lit(lamp.body()) ? "on" : "off")
                                + "  ·  "
                                + lamp.body().toShortString();
            if (!plan || px != hx || py != hy) {
                int targetX = Mth.clamp(px, x, end);
                int targetY = Mth.clamp(py, sceneY, y - 6);
                if (!blind && room.lit(lamp.body())) {
                    disc(targetX, targetY, r + 1, 0x20ffbf56);
                    disc(targetX, targetY, 4, 0x30ffbf56);
                }
                line(hx, hy, targetX, targetY, color);
                diamond(targetX, targetY, 2, color);
            }
            disc(hx, hy, r + 1, WELL);
            disc(hx, hy, r, color);
            disc(hx, hy, r - 1, selected ? color : WELL);
            if (selected) {
                line(hx - 3, hy, hx - 1, hy + 2, WELL);
                line(hx - 1, hy + 2, hx + 3, hy - 2, WELL);
            } else {
                fill(hx - 2, hy, 5, 1, color);
                fill(hx, hy - 2, 1, 5, color);
            }
            if (!inventory) {
                hit(hx - r - 1, hy - r - 1, 2 * r + 3, 2 * r + 3, () -> link(lamp.key()));
                hits.add(0, new Hit(px - 3, py - 3, 7, 7, () -> link(lamp.key())));
            }
        }
    }

    private void disc(int x, int y, int r, int c) {
        for (int i = -r; i <= r; i++) {
            int half = (int) Math.sqrt(r * r - i * i);
            fill(x - half, y + i, 2 * half + 1, 1, c);
        }
    }

    private void diamond(int x, int y, int r, int c) {
        for (int i = -r; i <= r; i++) {
            int n = r - Math.abs(i);
            fill(x - n, y + i, 2 * n + 1, 1, c);
        }
    }

    private void line(int x, int y, int tx, int ty, int c) {
        int n = Math.max(Math.abs(x - tx), Math.abs(y - ty));
        for (int i = 0; i < n; i++) fill(x + (tx - x) * i / n, y + (ty - y) * i / n, 1, 1, c);
    }

    private void range(double x) {
        radius =
                Mth.clamp(
                        2
                                + (int)
                                        Math.round(
                                                (x - sliderX)
                                                        * (SwitchSurvey.RADIUS - 2)
                                                        / sliderWidth),
                        2,
                        SwitchSurvey.RADIUS);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (filtering && button != 0) {
            filtering = false;
            return true;
        }
        if (choosing && button != 0) return true;
        if (button != 0) return super.mouseClicked(x, y, button);
        if (!filtering && !choosing && !inventory && name.isMouseOver(x, y))
            return super.mouseClicked(x, y, button);
        setFocused(null);
        name.setFocused(false);
        if (waiting) return true;
        for (int i = hits.size() - 1; i >= 0; i--) {
            var h = hits.get(i);
            if (h.contains(x, y)) {
                h.action.run();
                return true;
            }
        }
        if (choosing) return true;
        if (!plan && x > left && x < split && y > mid + 20 && y < bar - 42) {
            rotating = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        dimming = false;
        dragging = false;
        rotating = false;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (dimming) {
            dim(x);
            return true;
        }
        if (dragging) {
            range(x);
            return true;
        }
        if (rotating) {
            angle -= dx * .75f;
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double amount) {
        if (choosing || filtering) return true;
        if (x > split) {
            scroll = Math.max(0, scroll - (int) Math.signum(amount));
            return true;
        }
        radius = Mth.clamp(radius + (int) Math.signum(amount), 2, SwitchSurvey.RADIUS);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (filtering) {
            switch (key) {
                case GLFW.GLFW_KEY_ESCAPE -> filtering = false;
                case GLFW.GLFW_KEY_UP -> choice = Math.floorMod(choice - 1, filters.size());
                case GLFW.GLFW_KEY_DOWN -> choice = (choice + 1) % filters.size();
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> selectFilter(choice);
            }
            return true;
        }
        if (choosing) {
            if (key == GLFW.GLFW_KEY_ESCAPE) cancelChoice();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (!inventory) submit(true);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && name.isFocused()) {
            setFocused(null);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
