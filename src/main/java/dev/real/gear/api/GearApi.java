package dev.real.gear.api;

import java.util.function.ToDoubleFunction;
import dev.real.gear.GearService;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class GearApi {
    private GearApi() {}
    public static double insulation(Player player) { return GearService.insulation(player); }
    public static double windproof(Player player) { return GearService.windproof(player); }
    public static double wetness(Player player) { return GearService.wetness(player); }
    public static double carriedMassG(Player player) { return GearService.carriedMassG(player); }
    public static int extraSlots(Player player) { return GearService.extraSlots(player); }
    public static void addWetness(Player player,double amount) { GearService.addWetness(player,amount); }
    public static void registerGarment(Garment garment) { GearService.registerGarment(garment); }
    public static double stackMassG(ItemStack stack) { return GearService.stackMassG(stack); }
    public static void setItemMassProvider(ToDoubleFunction<ItemStack> provider) { GearService.setItemMassProvider(provider); }
}
