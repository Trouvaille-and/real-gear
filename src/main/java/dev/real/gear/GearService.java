package dev.real.gear;

import java.util.Objects;
import java.util.function.ToDoubleFunction;
import dev.real.gear.api.Garment;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

public final class GearService {
    private static volatile ToDoubleFunction<ItemStack> massProvider = stack -> Double.NaN;

    private GearService() {}

    public static void registerGarment(Garment garment) { Clothing.registerGarment(garment); }
    public static double insulation(Player player) { return Clothing.insulation(player); }
    public static double windproof(Player player) { return Clothing.windproof(player); }
    public static double wetness(Player player) { return Clothing.wetness(player); }
    public static void addWetness(Player player,double amount) { Clothing.addWetness(player,amount); }
    public static double carriedMassG(Player player) { return Backpack.mass(Backpack.worn(player)); }
    public static int extraSlots(Player player) { return Backpack.capacity(player); }

    public static void setItemMassProvider(ToDoubleFunction<ItemStack> provider) {
        massProvider = Objects.requireNonNull(provider);
    }

    public static double stackMassG(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        double item = massProvider.applyAsDouble(stack);
        if (!Double.isFinite(item) || item < 0) item = stack.getItem() instanceof BlockItem ? 1000 : 120;
        return Math.min(item,1e9)*stack.getCount();
    }
}
