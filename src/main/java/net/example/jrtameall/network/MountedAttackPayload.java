package net.example.jrtameall.network;

import io.netty.buffer.ByteBuf;
import net.example.jrtameall.MountedAttackAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;

/**
 * ver-1.4.0: client -> server "mounted attack" request.
 *
 * Carries the rider's CLIENT view vector (the crosshair direction). The
 * client sends the direction because the server's copy of a passenger's
 * rotation diverges from the client camera; the server anchors the attack
 * cone at the sender's vehicle and sweeps everything in front of it
 * (MountedAttackTargeting). Handlers run on the main thread by default, so
 * no enqueue is needed.
 *
 * References no client-only classes (EntityAnimation lives in a client-named
 * JR package but is server-loadable - DinosaurRidingMixin already uses it in
 * server branches), so the class is safe to load on a dedicated server.
 */
public record MountedAttackPayload(float dirX, float dirY, float dirZ) implements CustomPacketPayload {

    public static final Type<MountedAttackPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("jr_tame_all", "mounted_attack"));

    // StreamCodec.unit is package-private; the public of(encoder, decoder) pair is used instead.
    public static final StreamCodec<ByteBuf, MountedAttackPayload> STREAM_CODEC =
            StreamCodec.of((buf, payload) -> {
                buf.writeFloat(payload.dirX());
                buf.writeFloat(payload.dirY());
                buf.writeFloat(payload.dirZ());
            }, buf -> new MountedAttackPayload(buf.readFloat(), buf.readFloat(), buf.readFloat()));

    public MountedAttackPayload(Vec3 lookDir) {
        this((float) lookDir.x, (float) lookDir.y, (float) lookDir.z);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(MountedAttackPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player
                && player.getVehicle() instanceof DinosaurEntity dino) {
            ((MountedAttackAccess) dino).jr_tame_all$mountedAttack(
                    player, new Vec3(payload.dirX(), payload.dirY(), payload.dirZ()));
        }
    }
}
