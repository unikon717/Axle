package dev.unikon.axle.network;

import dev.unikon.axle.Axle;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Ordered by a server-generated revision, independent of client intent IDs. */
public record SlideStatePayload(int entityId, int revision, int acknowledgedInput, int phase, boolean compact, byte exitPose) implements CustomPacketPayload {
    public static final Type<SlideStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Axle.ID, "slide_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SlideStatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SlideStatePayload::entityId,
            ByteBufCodecs.VAR_INT, SlideStatePayload::revision,
            ByteBufCodecs.VAR_INT, SlideStatePayload::acknowledgedInput,
            ByteBufCodecs.VAR_INT, SlideStatePayload::phase,
            ByteBufCodecs.BOOL, SlideStatePayload::compact,
            ByteBufCodecs.BYTE, SlideStatePayload::exitPose,
            SlideStatePayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
