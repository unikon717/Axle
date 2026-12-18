package dev.unikon.axle.movement;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

final class BootEquipment {
    private static ResourceKey<Enchantment> key(String id) {
        return ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath("axle", id));
    }
    private static final ResourceKey<Enchantment> DASH = key("dash");
    private static final ResourceKey<Enchantment> DOUBLE = key("double_jump");
    private static final ResourceKey<Enchantment> CLIMB = key("climb");
    private static final ResourceKey<Enchantment> RUN = key("wall_run");

    static void read(Player player, BootMotion motion) {
        motion.dashLevel = 0;
        motion.climb = motion.doubleJump = motion.wallRun = false;
        var feet = player.getItemBySlot(EquipmentSlot.FEET);
        if (feet.isEmpty()) return;
        var enchants = feet.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (enchants.isEmpty()) return;
        for (var entry : enchants.entrySet()) {
            var holder = entry.getKey();
            if (holder.is(DASH)) motion.dashLevel = Math.min(2, entry.getIntValue());
            else if (holder.is(DOUBLE)) motion.doubleJump = entry.getIntValue() > 0;
            else if (holder.is(CLIMB)) motion.climb = entry.getIntValue() > 0;
            else if (holder.is(RUN)) motion.wallRun = entry.getIntValue() > 0;
        }
    }
}
