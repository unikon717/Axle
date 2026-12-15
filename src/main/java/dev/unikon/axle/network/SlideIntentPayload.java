package dev.unikon.axle.network;

import dev.unikon.axle.Axle;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SlideIntentPayload(int sequence, int phase, boolean compact, boolean mantleBoost, byte exitPose) implements CustomPacketPayload {
    public static final Type<SlideIntentPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Axle.ID, "slide_intent"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SlideIntentPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SlideIntentPayload::sequence,
            ByteBufCodecs.VAR_INT, SlideIntentPayload::phase,
            ByteBufCodecs.BOOL, SlideIntentPayload::compact,
            ByteBufCodecs.BOOL, SlideIntentPayload::mantleBoost,
            ByteBufCodecs.BYTE, SlideIntentPayload::exitPose,
            SlideIntentPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
