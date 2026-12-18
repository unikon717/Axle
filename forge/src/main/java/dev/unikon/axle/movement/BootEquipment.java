package dev.unikon.axle.movement;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

public final class BootEquipment extends Enchantment {
    public static final DeferredRegister<Enchantment> REGISTRY = DeferredRegister.create(ForgeRegistries.ENCHANTMENTS, "axle");
    private static final java.util.function.Supplier<Enchantment> DASH = REGISTRY.register("dash", () -> new BootEquipment(2));
    private static final java.util.function.Supplier<Enchantment> DOUBLE = REGISTRY.register("double_jump", () -> new BootEquipment(1));
    private static final java.util.function.Supplier<Enchantment> CLIMB = REGISTRY.register("climb", () -> new BootEquipment(1));
    private static final java.util.function.Supplier<Enchantment> RUN = REGISTRY.register("wall_run", () -> new BootEquipment(1));
    private final int levels;
    private BootEquipment(int levels) {
        super(Rarity.RARE, EnchantmentCategory.ARMOR_FEET, new EquipmentSlot[]{EquipmentSlot.FEET});
        this.levels = levels;
    }
    @Override public int getMaxLevel() { return levels; }
    @Override public int getMinCost(int level) { return 15 + 10 * (level - 1); }
    @Override public int getMaxCost(int level) { return getMinCost(level) + 30; }
    static void read(Player player, BootMotion m) {
        var boots = player.getItemBySlot(EquipmentSlot.FEET);
        m.dashLevel = EnchantmentHelper.getItemEnchantmentLevel(DASH.get(), boots);
        m.doubleJump = EnchantmentHelper.getItemEnchantmentLevel(DOUBLE.get(), boots) > 0;
        m.climb = EnchantmentHelper.getItemEnchantmentLevel(CLIMB.get(), boots) > 0;
        m.wallRun = EnchantmentHelper.getItemEnchantmentLevel(RUN.get(), boots) > 0;
    }
}
