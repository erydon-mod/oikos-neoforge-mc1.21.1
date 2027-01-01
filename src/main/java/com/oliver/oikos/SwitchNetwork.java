package com.oliver.oikos;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The client proposes links. Only the server chooses targets and creates or replaces items. */
public final class SwitchNetwork {
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> channel(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Oikos.MOD_ID, path));
    }

    // The original open channel has different packet layouts in each direction.
    public static final CustomPacketPayload.Type<Request> REQUEST = channel("switch_open");
    public static final CustomPacketPayload.Type<Open> OPEN = channel("switch_open");
    public static final CustomPacketPayload.Type<Apply> APPLY = channel("switch_apply");
    public static final CustomPacketPayload.Type<Response> RESULT = channel("switch_result");

    public record Request(int slot) implements CustomPacketPayload {
        @Override public Type<Request> type() { return REQUEST; }
        static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.ofMember(
                (packet, buf) -> buf.writeByte(packet.slot), buf -> new Request(buf.readByte()));
    }

    public record Lamp(BlockPos key, BlockPos body, boolean linked) {}

    public record Open(int id, int slot, BlockPos origin, int style, String name, List<Lamp> lamps) implements CustomPacketPayload {
        @Override public Type<Open> type() { return OPEN; }
        static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.ofMember(Open::write, Open::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeInt(id);
            buf.writeByte(slot);
            buf.writeBlockPos(origin);
            buf.writeByte(style);
            buf.writeUtf(name, SwitchData.MAX_NAME);
            buf.writeVarInt(lamps.size());
            for (var lamp : lamps) {
                buf.writeBlockPos(lamp.key);
                buf.writeBlockPos(lamp.body);
                buf.writeBoolean(lamp.linked);
            }
        }

        private static Open read(FriendlyByteBuf buf) {
            int id = buf.readInt(), slot = buf.readByte();
            var origin = buf.readBlockPos();
            int style = buf.readUnsignedByte();
            String name = buf.readUtf(SwitchData.MAX_NAME);
            int size = buf.readVarInt();
            if (size < 0 || size > SwitchSurvey.MAX_FOUND + SwitchData.MAX_LIGHTS || buf.readableBytes() != size * 17)
                throw new io.netty.handler.codec.DecoderException("Invalid switch survey");
            var lamps = new ArrayList<Lamp>(size);
            for (int i = 0; i < size; i++) lamps.add(new Lamp(buf.readBlockPos(), buf.readBlockPos(), buf.readBoolean()));
            return new Open(id, slot, origin, style, name, List.copyOf(lamps));
        }
    }

    public record Apply(int id, boolean save, int style, String name, List<BlockPos> targets, int requested,
                        int preview) implements CustomPacketPayload {
        @Override public Type<Apply> type() { return APPLY; }
        static final StreamCodec<FriendlyByteBuf, Apply> CODEC = StreamCodec.ofMember(Apply::write, Apply::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeInt(id);
            buf.writeBoolean(save);
            buf.writeByte(style);
            buf.writeUtf(name, SwitchData.MAX_NAME);
            buf.writeByte(targets.size());
            targets.forEach(buf::writeBlockPos);
            if (requested != SwitchSlots.AUTO) {
                buf.writeByte(requested);
                buf.writeInt(preview);
            }
        }

        private static Apply read(FriendlyByteBuf buf) {
            int id = buf.readInt();
            boolean save = buf.readBoolean();
            int style = buf.readUnsignedByte();
            String name = buf.readUtf(SwitchData.MAX_NAME);
            int size = buf.readUnsignedByte();
            int extra = buf.readableBytes() - size * Long.BYTES;
            if (size < 1 || size > SwitchData.MAX_LIGHTS || extra != 0 && extra != 1 + Integer.BYTES)
                throw new io.netty.handler.codec.DecoderException("Invalid switch links");
            var targets = new ArrayList<BlockPos>(size);
            for (int i = 0; i < size; i++) targets.add(buf.readBlockPos());
            int requested = extra == 0 ? SwitchSlots.AUTO : buf.readByte();
            int preview = extra == 0 ? 0 : buf.readInt();
            return new Apply(id, save, style, name, List.copyOf(targets), requested, preview);
        }
    }

    public record Response(int id, Result result, int slot) implements CustomPacketPayload {
        @Override public Type<Response> type() { return RESULT; }
        static final StreamCodec<FriendlyByteBuf, Response> CODEC = StreamCodec.ofMember(Response::write, Response::read);
        private void write(FriendlyByteBuf buf) {
            buf.writeInt(id);
            buf.writeEnum(result);
            if (result == Result.SAVED) buf.writeByte(slot);
        }

        private static Response read(FriendlyByteBuf buf) {
            return new Response(buf.readInt(), buf.readEnum(Result.class),
                    buf.isReadable() ? buf.readByte() : SwitchSlots.AUTO);
        }
    }

    public static final int CREATE = -2, PLACED = -1;
    public enum Result { SAVED, TESTED, FULL, INVALID, UNAVAILABLE }

    private record Reply(Result result, int slot) {
        Reply(Result result) { this(result, SwitchSlots.AUTO); }
    }

    private record Source(int slot, @Nullable BlockPos placed, int key, int style, @Nullable SwitchData data) {}
    private record Session(int id, Source source, ResourceLocation dimension, BlockPos origin,
                           Set<BlockPos> allowed, int openedAt, int testedAt, SwitchSlots slots) {
        Session tested(int age) {
            return new Session(id, source, dimension, origin, allowed, openedAt, age, slots);
        }
    }
    private static final Map<ServerPlayer, Session> sessions = new HashMap<>();
    private static int sequence;
    private SwitchNetwork() {}

    static void register() {
        ServerPlayerEvents.AFTER_RESPAWN.register((old, replacement, alive) -> sessions.remove(old));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> sessions.remove(handler.player));
        PayloadTypeRegistry.playC2S().register(REQUEST, Request.CODEC);
        PayloadTypeRegistry.playC2S().register(APPLY, Apply.CODEC);
        PayloadTypeRegistry.playS2C().register(OPEN, Open.CODEC);
        PayloadTypeRegistry.playS2C().register(RESULT, Response.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(REQUEST, (request, context) -> {
            if (request.slot != PLACED) open(context.player(), request.slot, null);
        });
        ServerPlayNetworking.registerGlobalReceiver(APPLY, (packet, context) -> {
            var player = context.player();
            var session = sessions.get(player);
            if (session == null || session.id != packet.id) return;
            Reply reply;
            if (!packet.save && player.tickCount == session.testedAt) {
                reply = new Reply(Result.UNAVAILABLE);
            } else {
                if (!packet.save) sessions.put(player, session.tested(player.tickCount));
                reply = apply(player, session, packet.save, packet.style, packet.name, packet.targets,
                        packet.requested, packet.preview);
            }
            if (reply.result == Result.SAVED) sessions.remove(player);
            ServerPlayNetworking.send(player, new Response(packet.id, reply.result, reply.slot));
        });
    }

    private static boolean canUse(ServerPlayer player, BlockPos pos) {
        var world = player.serverLevel();
        return player.isAlive() && player.mayBuild() && !player.isSpectator()
                && world.isInWorldBounds(pos) && world.hasChunkAt(pos)
                && pos.closerToCenterThan(player.position(), 7) && world.mayInteract(player, pos);
    }

    private static @Nullable Source source(ServerPlayer player, int slot, @Nullable BlockPos placed, int key) {
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild()
                || player.containerMenu != player.inventoryMenu) return null;
        if (slot == CREATE) return player.isCreative() ? new Source(slot, null, 0, 0, null) : null;
        if (slot == PLACED && placed != null && canUse(player, placed)
                && player.serverLevel().getBlockEntity(placed) instanceof SwitchBlockEntity entity) {
            int index = Oikos.SWITCHES.indexOf(entity.getBlockState().getBlock());
            if (index < 0 || key < 0 || key >= entity.getBlockState().getValue(SwitchBlock.COUNT)) return null;
            return new Source(slot, placed.immutable(), key, index, entity.data(key));
        }
        if (!SwitchRack.vanillaSlot(slot) && SwitchRack.rackIndex(slot) < 0) return null;
        var stack = SwitchRack.stack(player, slot);
        if (stack.getCount() != 1 || !(stack.getItem() instanceof SwitchItem item)) return null;
        return new Source(slot, null, 0, Oikos.SWITCHES.indexOf(item.getBlock()), SwitchData.read(stack));
    }

    public static void open(ServerPlayer player, int slot, @Nullable BlockPos placed) {
        open(player, slot, placed, 0);
    }

    static void open(ServerPlayer player, int slot, @Nullable BlockPos placed, int key) {
        var world = player.serverLevel();
        var previous = sessions.get(player);
        if (previous != null && previous.openedAt == player.tickCount) return;
        var source = source(player, slot, placed, key);
        if (source == null || !ServerPlayNetworking.canSend(player, OPEN)) return;
        var origin = player.blockPosition();
        var dim = world.dimension().location();
        if (source.data != null && !dim.equals(source.data.dimension())) {
            player.displayClientMessage(Component.translatable("oikos.switch.dimension"), true);
            return;
        }
        var lights = SwitchSurvey.discover(world, origin);
        var linked = new java.util.HashSet<BlockPos>();
        // Keep previously linked lamps even if the editor has moved or the door was closed.
        if (source.data != null) for (var pos : source.data.lights()) {
            if (lights.containsKey(pos)) {
                linked.add(pos);
                continue;
            }
            var fixture = SwitchLights.resolve(world, pos);
            if (fixture != null && lights.containsKey(fixture.anchor())) {
                linked.add(fixture.anchor());
            } else {
                lights.put(pos, fixture == null ? pos : fixture.bottom());
                linked.add(pos);
            }
        }
        var session = new Session(++sequence, source, dim, origin, Set.copyOf(lights.keySet()), player.tickCount, -1, new SwitchSlots());
        sessions.put(player, session);
        var lamps = new ArrayList<Lamp>(lights.size());
        lights.forEach((anchor, body) -> lamps.add(new Lamp(anchor, body, linked.contains(anchor))));
        ServerPlayNetworking.send(player, new Open(session.id, slot, origin, source.style,
                source.data == null ? "" : source.data.name(), List.copyOf(lamps)));
    }

    private static Reply apply(ServerPlayer player, Session session, boolean save, int style,
                                String name, List<BlockPos> targets, int requested, int preview) {
        var world = player.serverLevel();
        var src = session.source;
        var mount = src.placed == null ? session.origin : src.placed;
        if (player.tickCount - session.openedAt > 20 * 60 * 10
                || !world.dimension().location().equals(session.dimension)
                || !session.origin.closerToCenterThan(player.position(), 8)
                || !src.equals(source(player, src.slot, src.placed, src.key))
                || !session.allowed.containsAll(targets) || !near(mount, targets)) return new Reply(Result.INVALID);
        if (requested != SwitchSlots.AUTO && (!save || src.slot != CREATE)) return new Reply(Result.INVALID);
        if (!save) return new Reply(SwitchLights.toggle(player, targets) ? Result.TESTED : Result.UNAVAILABLE);
        if (style < 0 || style >= Oikos.SWITCHES.size() || !SwitchData.validName(name)) return new Reply(Result.INVALID);
        for (var pos : targets) {
            if (src.data != null && src.data.lights().contains(pos)) continue;
            if (!world.hasChunkAt(pos) || !world.mayInteract(player, pos)
                    || SwitchLights.anchor(world, pos) == null) return new Reply(Result.UNAVAILABLE);
        }
        var data = new SwitchData(name, targets, session.dimension);
        int dest = src.slot;
        if (src.slot == PLACED) {
            if (style != src.style || !(world.getBlockEntity(mount) instanceof SwitchBlockEntity be)) return new Reply(Result.INVALID);
            be.setData(src.key, data);
        } else {
            if (src.slot == CREATE) {
                dest = session.slots.destination(world.registryAccess(), requested, preview, SwitchRack.extraSlots(player),
                        i -> SwitchRack.stack(player, i));
                if (dest == SwitchSlots.AUTO) return new Reply(Result.FULL);
            }
            var old = SwitchRack.stack(player, dest);
            ItemStack stack = new ItemStack(Oikos.SWITCHES.get(style));
            if (src.slot != CREATE) stack.applyComponentsAndValidate(old.getComponentsPatch());
            data.write(stack);
            if (!SwitchRack.write(player, dest, stack)) return new Reply(Result.UNAVAILABLE);
            if (src.slot == CREATE && !old.isEmpty()) {
                var dropped = player.drop(old, false, true);
                if (dropped != null) {
                    dropped.setPos(player.position());
                    dropped.setDeltaMovement(0, 0, 0);
                }
            }
        }
        return new Reply(Result.SAVED, dest);
    }

    static boolean inReach(BlockPos origin, BlockPos address) {
        return address.distSqr(origin) <= 48 * 48;
    }

    static boolean near(BlockPos origin, List<BlockPos> targets) {
        return targets.stream().allMatch(pos -> inReach(origin, pos));
    }

    static boolean toggle(ServerPlayer player, BlockPos pos, int key) {
        if (!canUse(player, pos) || !(player.serverLevel().getBlockEntity(pos) instanceof SwitchBlockEntity be)) return false;
        if (key < 0 || key >= be.getBlockState().getValue(SwitchBlock.COUNT)) return false;
        var data = be.data(key);
        if (data != null && player.serverLevel().dimension().location().equals(data.dimension())
                && near(pos, data.lights()) && SwitchLights.toggle(player, data.lights())) return true;
        player.displayClientMessage(Component.translatable("oikos.switch.unavailable"), true);
        return false;
    }
}
