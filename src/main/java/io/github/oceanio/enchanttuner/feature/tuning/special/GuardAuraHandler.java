package io.github.oceanio.enchanttuner.feature.tuning.special;

// ===== 特殊武器エンチャント（2026-12-10追加） =====

import io.github.oceanio.enchanttuner.feature.tuning.PassiveTickEvent;
import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.CustomEnchant;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Map;

/**
 * 守護（guard_aura）：杖所持中、周囲の味方に定期で衝撃吸収を付与する。
 * TuningFeature が PASSIVE_TICK（既定2秒間隔）で発火する。
 * 既により強い／長い衝撃吸収が付いている味方には上書きしない。
 * 自分自身は対象外（args の include-self: true で含められる）。
 */
public final class GuardAuraHandler implements CustomEnchant {

    @Override
    public void apply(ItemStack item, int level) {
    }

    @Override
    public boolean hasTuning(ItemStack item) {
        return false;
    }

    @Override
    public void onTrigger(ItemStack item, int level, Event event, Map<String, Object> args) {
        if (!(event instanceof PassiveTickEvent tick)) return;
        Player holder = tick.getPlayer();

        double radius = SpecialEffectUtil.doubleArg(args, "radius", 5.0);
        int durationTicks = SpecialEffectUtil.integerArg(args, "duration-seconds", 3) * 20;
        int amplifier = SpecialEffectUtil.integerArg(args, "amplifier", 0);
        boolean includeSelf = Boolean.TRUE.equals(args.get("include-self"))
                || "true".equals(String.valueOf(args.get("include-self")));

        if (includeSelf) grant(holder, durationTicks, amplifier);
        for (Entity nearby : holder.getNearbyEntities(radius, radius, radius)) {
            if (nearby instanceof Player ally && ally != holder
                    && ally.getLocation().distanceSquared(holder.getLocation()) <= radius * radius) {
                grant(ally, durationTicks, amplifier);
            }
        }
    }

    private void grant(Player target, int durationTicks, int amplifier) {
        PotionEffect current = target.getPotionEffect(PotionEffectType.ABSORPTION);
        if (current != null) {
            if (current.getAmplifier() > amplifier) return;
            if (current.getAmplifier() == amplifier && current.getDuration() >= durationTicks) return;
        }
        target.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, durationTicks, amplifier));
    }
}
