package dev.real.gear;

import dev.real.gear.api.Garment;
import dev.real.gear.api.GearApi;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Clothing {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final Map<ResourceLocation, Garment> GARMENTS = new ConcurrentHashMap<>();
    private static final double RAIN_PER_SECOND = 1.0 / 120;
    private static final double WARM_DRYING_PER_SECOND = 1.0 / 600;
    private static final double WETNESS_EPSILON = 1.0e-9;

    private Clothing() {}

    static void register(DeferredRegister.Items items) {
        registerCoat(items, "wool_coat", 10.0, 0.45, 0.0, 1.0);
        registerCoat(items, "leather_coat", 5.0, 0.75, 0.55, 0.7);
        registerCoat(items, "cloth_coat", 3.0, 0.25, 0.0, 0.85);
        registerCoat(items, "raincoat", 2.0, 0.85, 0.98, 0.3);
        items.registerItem("gear_gauge", properties -> new Gauge(properties.stacksTo(1)));
    }

    private static void registerCoat(DeferredRegister.Items items, String path, double insulation,
                                     double windproof, double waterproof, double absorption) {
        Garment garment = new Garment(ResourceLocation.fromNamespaceAndPath(RealGear.ID, path),
                EquipmentSlot.CHEST, insulation, 0.6, windproof, waterproof, absorption, 0.0);
        registerGarment(garment);
        items.registerItem(path, properties -> new Coat(properties, garment));
    }

    static void registerGarment(Garment garment) {
        Objects.requireNonNull(garment, "garment");
        if (GARMENTS.putIfAbsent(garment.itemId(), garment) != null) {
            throw new IllegalArgumentException("Garment already registered for " + garment.itemId());
        }
    }

    static double insulation(Player player) {
        double insulation = 0;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            Garment garment = garmentInSlot(stack, slot);
            if (garment != null) {
                insulation += garment.dryInsulation() * garment.coverage() * (1 - stackWetness(stack));
            }
        }
        return insulation;
    }

    static double windproof(Player player) {
        double windproof = 0;
        for (EquipmentSlot slot : SLOTS) {
            Garment garment = garmentInSlot(player.getItemBySlot(slot), slot);
            if (garment != null) windproof += garment.windproof() * garment.coverage();
        }
        return Math.min(1, windproof);
    }

    static double wetness(Player player) {
        double coverage = 0;
        double wetCoverage = 0;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            Garment garment = garmentInSlot(stack, slot);
            if (garment != null) {
                coverage += garment.coverage();
                wetCoverage += garment.coverage() * stackWetness(stack);
            }
        }
        return coverage > 0 ? wetCoverage / coverage : 0;
    }

    static void addWetness(Player player, double amount) {
        if (!(player instanceof ServerPlayer) || !Double.isFinite(amount)) return;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (garmentInSlot(stack, slot) != null) setWetness(stack, stackWetness(stack) + amount);
        }
    }

    static void tick(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        boolean submerged = player.isInWater();
        boolean raining = level.isRainingAt(BlockPos.containing(player.getEyePosition()));
        double drying = 0;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            Garment garment = garmentInSlot(stack, slot);
            if (garment == null) continue;

            if (submerged) {
                setWetness(stack, 1);
            } else if (raining) {
                soakInRain(stack, garment);
            } else if (stackWetness(stack) > 0) {
                if (drying == 0) drying = dryingPerSecond(level, pos);
                setWetness(stack, stackWetness(stack) - drying);
            }
        }
    }

    static boolean garment(ItemStack stack) {
        return definition(stack) != null;
    }

    static void dryOnRack(ServerLevel level, BlockPos pos, ItemStack stack) {
        Garment garment = definition(stack);
        if (garment == null) return;
        if (level.isRainingAt(pos.above())) {
            soakInRain(stack, garment);
        } else if (stackWetness(stack) > 0) {
            setWetness(stack, stackWetness(stack) - dryingPerSecond(level, pos));
        }
    }

    private static Garment garmentInSlot(ItemStack stack, EquipmentSlot slot) {
        Garment garment = definition(stack);
        return garment != null && garment.slot() == slot ? garment : null;
    }

    private static Garment definition(ItemStack stack) {
        return stack.isEmpty() ? null : GARMENTS.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static double stackWetness(ItemStack stack) {
        return stack.getOrDefault(RealGear.WETNESS.get(), 0.0);
    }

    private static void setWetness(ItemStack stack, double value) {
        double current = stackWetness(stack);
        double next = value < WETNESS_EPSILON ? 0 : Mth.clamp(value, 0, 1);
        if (1 - next < WETNESS_EPSILON) next = 1;
        if (next == current) return;
        if (next == 0) {
            stack.remove(RealGear.WETNESS.get());
        } else {
            stack.set(RealGear.WETNESS.get(), next);
        }
    }

    private static void soakInRain(ItemStack stack, Garment garment) {
        double rain = RAIN_PER_SECOND * garment.absorption() * (1 - garment.waterproof());
        setWetness(stack, stackWetness(stack) + rain);
    }

    private static double dryingPerSecond(ServerLevel level, BlockPos pos) {
        for (BlockPos nearby : BlockPos.withinManhattan(pos, 3, 3, 3)) {
            if (pos.distSqr(nearby) <= 9 && level.hasChunkAt(nearby)
                    && CampfireBlock.isLitCampfire(level.getBlockState(nearby))) {
                return WARM_DRYING_PER_SECOND;
            }
        }
        return WARM_DRYING_PER_SECOND / 3;
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static long percent(double value) {
        return Math.round(value * 100);
    }

    private static final class Coat extends ArmorItem {
        private final Garment garment;

        Coat(Properties properties, Garment garment) {
            super(ArmorMaterials.LEATHER, Type.CHESTPLATE,
                    properties.durability(Type.CHESTPLATE.getDurability(5)));
            this.garment = garment;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flags) {
            super.appendHoverText(stack, context, tooltip, flags);
            tooltip.add(Component.translatable("tooltip.real_gear.garment",
                    number(garment.dryInsulation() * garment.coverage()),
                    percent(garment.windproof()), percent(garment.waterproof())).withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.real_gear.wetness",
                    percent(stackWetness(stack))).withStyle(ChatFormatting.GRAY));
        }
    }

    private static final class Gauge extends Item {
        Gauge(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer) {
                player.displayClientMessage(Component.translatable("message.real_gear.gauge",
                        number(insulation(player)), percent(wetness(player)), GearApi.extraSlots(player),
                        number(GearApi.carriedMassG(player) / 1000)), true);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flags) {
            tooltip.add(Component.translatable("tooltip.real_gear.gauge").withStyle(ChatFormatting.GRAY));
        }
    }
}
