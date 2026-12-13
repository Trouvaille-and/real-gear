package dev.real.gear;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

record BackpackAction(boolean remove) implements CustomPacketPayload {
    static final Type<BackpackAction> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RealGear.ID,"backpack_action"));
    static final StreamCodec<RegistryFriendlyByteBuf,BackpackAction> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL,BackpackAction::remove,BackpackAction::new);

    @Override public Type<BackpackAction> type() { return TYPE; }

    static void handle(BackpackAction payload,IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || player.isSpectator() || !player.isAlive()) return;
        if (payload.remove) Backpack.detach(player);
        else if (player.containerMenu == player.inventoryMenu) Backpack.open(player);
    }
}
