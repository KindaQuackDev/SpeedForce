package com.speedforce.registry;

import com.speedforce.SpeedForce;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SpeedForce.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.speedforce"))
            .icon(() -> new ItemStack(ModItems.PHILOSOPHERS_STONE.get()))
            .displayItems((params, output) -> {
                output.accept(ModItems.PHILOSOPHERS_STONE.get());
                output.accept(ModItems.VELOCITY_9.get());
            })
            .build());

    private ModCreativeTabs() {}
}
