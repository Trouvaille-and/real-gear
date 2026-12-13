package dev.real.gear;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=RealGear.ID,value=Dist.CLIENT)
final class GearClient {
    private static final KeyMapping BACKPACK = new KeyMapping("key.real_gear.backpack",
            InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_B,"key.categories.real_gear");

    @SubscribeEvent
    static void register(RegisterKeyMappingsEvent event) { event.register(BACKPACK); }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        while (BACKPACK.consumeClick()) {
            Minecraft client = Minecraft.getInstance();
            if (client.player != null && client.screen == null && client.getConnection() != null) {
                PacketDistributor.sendToServer(new BackpackAction(Screen.hasShiftDown()));
            }
        }
    }
}
