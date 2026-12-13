package dev.real.gear;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import dev.real.gear.api.GearApi;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.neoforged.neoforge.common.NeoForgeMod;

final class Backpack extends BlockItem {
    private static final ResourceLocation LOAD = ResourceLocation.fromNamespaceAndPath(RealGear.ID,"backpack_load");
    private static final double FULL_GRAMS = 20_000;
    final int slots;

    Backpack(int slots, Properties properties) {
        super(RealGear.PLACED_PACK.get(),properties);
        this.slots = slots;
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        return context.getPlayer() != null && context.getPlayer().isShiftKeyDown() ? super.useOn(context) : InteractionResult.PASS;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) return InteractionResultHolder.pass(held);
        if (!(player instanceof ServerPlayer server)) return InteractionResultHolder.sidedSuccess(held,level.isClientSide);
        if (!worn(player).isEmpty()) {
            tell(player,"pack_occupied");
            return InteractionResultHolder.fail(held);
        }
        ItemStack pack = held.split(1);
        server.setData(RealGear.WORN_PACK.get(),pack);
        refresh(server);
        tell(player,"pack_equipped");
        return InteractionResultHolder.consume(held);
    }

    @Override public String getDescriptionId() {
        return net.minecraft.Util.makeDescriptionId("item",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(this));
    }

    @Override public boolean canFitInsideContainerItems() { return false; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flags) {
        tooltip.add(Component.translatable("real_gear.pack_status",slots,amount(mass(stack))));
    }

    static ItemStack worn(Player player) {
        if (!player.hasData(RealGear.WORN_PACK.get())) return ItemStack.EMPTY;
        ItemStack stack = player.getData(RealGear.WORN_PACK.get());
        return stack.getItem() instanceof Backpack ? stack : ItemStack.EMPTY;
    }

    static double mass(ItemStack stack) {
        if (!(stack.getItem() instanceof Backpack bag)) return 0;
        return 500 + bag.slots*45 + contents(stack).nonEmptyStream().mapToDouble(GearApi::stackMassG).sum();
    }

    static int capacity(Player player) { return worn(player).getItem() instanceof Backpack bag ? bag.slots : 0; }

    static double load(Player player) { return Math.clamp(mass(worn(player))/FULL_GRAMS,0,1); }

    static void refresh(ServerPlayer player) {
        double load = load(player);
        adjust(player,Attributes.MOVEMENT_SPEED,-0.15*load);
        adjust(player,Attributes.JUMP_STRENGTH,-0.58*load);
        adjust(player,NeoForgeMod.SWIM_SPEED,-0.2*load);

    }

    static void tick(ServerPlayer player) {
        refresh(player);
        double load = load(player);
        if (load > 0 && (player.isSprinting() || player.isSwimming())) player.causeFoodExhaustion((float)(0.06*load));
    }

    private static void adjust(ServerPlayer player,Holder<Attribute> attribute,double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        AttributeModifier previous = instance.getModifier(LOAD);
        if (previous != null && previous.amount() == amount || previous == null && amount == 0) return;
        instance.removeModifier(LOAD);
        if (amount != 0) instance.addTransientModifier(new AttributeModifier(LOAD,amount,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    static void detach(ServerPlayer player) {
        ItemStack bag = worn(player);
        if (bag.isEmpty()) {
            tell(player,"pack_absent");
            return;
        }
        if (player.getInventory().getFreeSlot() < 0) {
            tell(player,"inventory_full");
            return;
        }
        player.closeContainer();
        player.removeData(RealGear.WORN_PACK.get());
        player.getInventory().add(bag);
        refresh(player);
        tell(player,"pack_removed");
    }

    static void open(ServerPlayer player) {
        ItemStack stack = worn(player);
        if (!(stack.getItem() instanceof Backpack bag)) {
            tell(player,"pack_absent");
            return;
        }
        openMenu(player,stack,() -> worn(player) == stack,() -> {},() -> {});
    }

    static boolean openMenu(ServerPlayer player,ItemStack stack,BooleanSupplier valid,Runnable onChange,Runnable close) {
        if (!(stack.getItem() instanceof Backpack bag) || contents(stack).getSlots() > bag.slots) {
            tell(player,"pack_invalid");
            return false;
        }
        var inventory = new PackInventory(player,stack,bag.slots,valid,onChange);
        int rows = (bag.slots+8)/9;
        MenuType<ChestMenu> type = rows == 1 ? MenuType.GENERIC_9x1 : MenuType.GENERIC_9x2;
        return player.openMenu(new SimpleMenuProvider((id,inv,viewer) -> new ChestMenu(type,id,inv,inventory,rows) {
            @Override public void removed(Player viewer) {
                super.removed(viewer);
                close.run();
            }

            @Override protected Slot addSlot(Slot slot) {
                if (!(slot.container instanceof PackInventory pack)) return super.addSlot(slot);
                int index = slot.getContainerSlot();
                return super.addSlot(new Slot(pack,index,slot.x,slot.y) {
                    @Override public boolean mayPlace(ItemStack incoming) {
                        return index < pack.capacity && allowed(incoming);
                    }
                    @Override public boolean mayPickup(Player viewer) { return index < pack.capacity; }
                });
            }
        },stack.getHoverName().copy().append(Component.literal(" · ")).append(Component.translatable("real_gear.pack_status",bag.slots,amount(mass(stack)))))).isPresent();
    }

    private static boolean allowed(ItemStack stack) {
        return stack.getItem().canFitInsideContainerItems() && !(stack.getItem() instanceof Backpack)
                && !stack.has(DataComponents.CONTAINER) && !stack.has(DataComponents.BUNDLE_CONTENTS);
    }

    private static ItemContainerContents contents(ItemStack stack) {
        return stack.getOrDefault(RealGear.PACK_CONTENTS.get(),PackContents.EMPTY).items();
    }

    private static String amount(double mass) { return String.format(Locale.ROOT,"%.2f",mass/1000); }

    private static void tell(Player player, String key) { player.displayClientMessage(Component.translatable("real_gear."+key),true); }

    private static final class PackInventory extends SimpleContainer {
        private final ServerPlayer owner;
        private final ItemStack carrier;
        private final int capacity;
        private final BooleanSupplier valid;
        private final Runnable onChange;
        private boolean ready;

        PackInventory(ServerPlayer owner,ItemStack carrier,int capacity,BooleanSupplier valid,Runnable onChange) {
            super(((capacity+8)/9)*9);
            this.owner = owner;
            this.carrier = carrier;
            this.capacity = capacity;
            this.valid = valid;
            this.onChange = onChange;
            NonNullList<ItemStack> values = NonNullList.withSize(getContainerSize(),ItemStack.EMPTY);
            contents(carrier).copyInto(values);
            for (int i = 0; i < values.size(); i++) super.setItem(i,values.get(i));
            ready = true;
        }

        @Override public boolean stillValid(Player viewer) { return viewer == owner && valid.getAsBoolean(); }

        @Override public void setChanged() {
            super.setChanged();
            if (!ready || !stillValid(owner)) return;
            NonNullList<ItemStack> stacks = NonNullList.withSize(capacity,ItemStack.EMPTY);
            for (int i = 0; i < capacity; i++) stacks.set(i,getItem(i));
            carrier.set(RealGear.PACK_CONTENTS.get(),new PackContents(ItemContainerContents.fromItems(stacks)));
            onChange.run();
            refresh(owner);
        }
    }
}
