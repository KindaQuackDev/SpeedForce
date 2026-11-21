package com.speedforce;

import com.mojang.logging.LogUtils;
import com.speedforce.command.SpeedForceCommand;
import com.speedforce.config.SpeedForceConfig;
import com.speedforce.network.ModNetwork;
import com.speedforce.power.SpeedOrigins;
import com.speedforce.power.SpeedPowerHandler;
import com.speedforce.registry.ModAttachments;
import com.speedforce.registry.ModCreativeTabs;
import com.speedforce.registry.ModItems;
import com.speedforce.registry.ModRecipes;
import com.speedforce.registry.ModSounds;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * SpeedForce: speedster powers for Minecraft.
 * <p>
 * Common entry point. Everything registered here is safe on both physical sides; all rendering,
 * input and audio lives under {@code com.speedforce.client} and is bootstrapped by
 * {@link com.speedforce.client.SpeedForceClient}.
 */
@Mod(SpeedForce.MODID)
public final class SpeedForce {
    public static final String MODID = "speedforce";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SpeedForce(IEventBus modBus, ModContainer container) {
        ModItems.ITEMS.register(modBus);
        ModSounds.SOUNDS.register(modBus);
        ModAttachments.ATTACHMENTS.register(modBus);
        ModCreativeTabs.TABS.register(modBus);
        ModRecipes.SERIALIZERS.register(modBus);

        modBus.addListener(ModNetwork::register);
        container.registerConfig(ModConfig.Type.COMMON, SpeedForceConfig.SPEC);

        SpeedPowerHandler.registerEvents(NeoForge.EVENT_BUS);
        SpeedOrigins.registerEvents(NeoForge.EVENT_BUS);
        com.speedforce.power.Velocity9Handler.registerEvents(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(SpeedForceCommand::register);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
