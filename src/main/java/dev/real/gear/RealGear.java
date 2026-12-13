package dev.real.gear;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import java.util.function.Supplier;

@Mod(RealGear.ID)
public final class RealGear {
    public static final String ID = "real_gear";
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES,ID);

    public static final Supplier<DataComponentType<Double>> WETNESS = COMPONENTS.register("wetness",() ->
            DataComponentType.<Double>builder().persistent(Codec.doubleRange(0,1)).build());
    static final Supplier<DataComponentType<PackContents>> PACK_CONTENTS = COMPONENTS.register("pack_contents",() ->
            DataComponentType.<PackContents>builder().persistent(PackContents.CODEC).build());
    static final Supplier<AttachmentType<ItemStack>> WORN_PACK = ATTACHMENTS.register("worn_pack", () ->
            AttachmentType.builder(() -> ItemStack.EMPTY).serialize(ItemStack.OPTIONAL_CODEC,stack -> !stack.isEmpty()).copyOnDeath().build());

    static final Supplier<PlacedBackpack> PLACED_PACK = BLOCKS.register("placed_backpack", () ->
            new PlacedBackpack(BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
    static final Supplier<BlockEntityType<PlacedBackpack.Storage>> PLACED_STORAGE = ENTITIES.register("placed_backpack", () ->
            BlockEntityType.Builder.of(PlacedBackpack.Storage::new,PLACED_PACK.get()).build(null));

    static final Supplier<DryingRack> RACK = BLOCKS.register("drying_rack", () -> new DryingRack(BlockBehaviour.Properties.of().strength(1).noOcclusion()));
    static final Supplier<BlockEntityType<DryingRack.Storage>> RACK_STORAGE = ENTITIES.register("drying_rack", () ->
            BlockEntityType.Builder.of(DryingRack.Storage::new,RACK.get()).build(null));

    public RealGear(IEventBus bus) {
        Clothing.register(ITEMS);
        ITEMS.registerSimpleItem("wood_frame");
        ITEMS.registerSimpleBlockItem("drying_rack",RACK);
        for (String size : new String[]{"small","medium","large"}) {
            int slots = switch (size) { case "small" -> 6; case "medium" -> 12; default -> 18; };
            ITEMS.registerItem(size+"_backpack", props -> new Backpack(slots,props.stacksTo(1)));
        }
        COMPONENTS.register(bus);
        ATTACHMENTS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) ITEMS.getEntries().forEach(item -> event.accept(item.get()));
        });
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
                .playToServer(BackpackAction.TYPE,BackpackAction.CODEC,BackpackAction::handle));
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) {
                Clothing.tick(player);
                Backpack.tick(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) Backpack.refresh(player);
        });
    }
}
