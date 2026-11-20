package com.speedforce.registry;

import com.speedforce.SpeedForce;
import com.speedforce.item.PhilosophersStoneItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SpeedForce.MODID);

    /** Placeholder power source: carrying it anywhere in your inventory connects you to the Speed Force. */
    public static final DeferredItem<PhilosophersStoneItem> PHILOSOPHERS_STONE = ITEMS.register("philosophers_stone",
            () -> new PhilosophersStoneItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    private ModItems() {}
}
