package dev.real.gear.api;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * Clothing parameters for an item when equipped in the given vanilla armor slot.
 *
 * @param dryInsulation insulation R value before applying coverage and wetness
 * @param coverage fraction of the modeled body area covered
 * @param windproof fraction of wind blocked across the covered area
 * @param waterproof fraction of rain blocked by the material
 * @param absorption rain absorption before applying waterproofing
 * @param traction anti-slip value for footwear consumers
 */
public record Garment(ResourceLocation itemId, EquipmentSlot slot, double dryInsulation, double coverage,
                      double windproof, double waterproof, double absorption, double traction) {
    public Garment {
        Objects.requireNonNull(itemId, "itemId");
        Objects.requireNonNull(slot, "slot");
        if (slot != EquipmentSlot.HEAD && slot != EquipmentSlot.CHEST
                && slot != EquipmentSlot.LEGS && slot != EquipmentSlot.FEET) {
            throw new IllegalArgumentException("Garments require a player armor slot");
        }
        if (!Double.isFinite(dryInsulation) || dryInsulation < 0) {
            throw new IllegalArgumentException("dryInsulation must be finite and nonnegative");
        }
        requireFraction("coverage", coverage);
        requireFraction("windproof", windproof);
        requireFraction("waterproof", waterproof);
        requireFraction("absorption", absorption);
        requireFraction("traction", traction);
    }

    private static void requireFraction(String name, double value) {
        if (!Double.isFinite(value) || value < 0 || value > 1) {
            throw new IllegalArgumentException(name + " must be between 0 and 1");
        }
    }
}
