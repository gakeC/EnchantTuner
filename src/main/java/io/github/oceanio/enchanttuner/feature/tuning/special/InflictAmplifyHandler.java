package io.github.oceanio.enchanttuner.feature.tuning.special;

// ===== 特殊武器エンチャント（2026-12-10追加） =====

import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.CustomEnchant;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.util.Map;

/**
 * 増幅刃（inflict_amplify）：自分の付けた効果を命中時に強化する。
 * 対象効果1つにつき「Lv +1／持続 ×(1 + 0.5×エンチャントLv)」。
 *
 * 暴走防止の近似：増幅できるのは、付与時のレベルから
 * 「+エンチャントLv」まで。持続は付与時の持続の3倍を上限とする。
 * 付与者を特定できない効果（帰属レジストリに無い効果）は対象外。
 */
public final class InflictAmplifyHandler implements CustomEnchant {

    @Override
    public void apply(ItemStack item, int level) {
    }

    @Override
    public boolean hasTuning(ItemStack item) {
        return false;
    }

    @Override
    public void onTrigger(ItemStack item, int level, Event event, Map<String, Object> args) {
        if (!(event instanceof EntityDamageByEntityEvent attack)) return;
        if (!SpecialEffectUtil.isPhysicalMelee(attack)) return;
        if (!(attack.getDamager() instanceof Player attacker)) return;
        if (!(attack.getEntity() instanceof LivingEntity victim)) return;

        double durationCapMultiplier = SpecialEffectUtil.doubleArg(args, "duration-cap-multiplier", 3.0);

        for (PotionEffect current : victim.getActivePotionEffects()) {
            EffectAttribution.TrackedEffect entry = EffectAttribution.getEntry(victim, current.getType());
            if (entry == null || entry.getApplier() == null) continue;
            if (!entry.getApplier().equals(attacker.getUniqueId())) continue;

            int maxAmplifier = entry.getBaseAmplifier() + level;
            int newAmplifier = current.getAmplifier();
            if (newAmplifier < maxAmplifier) newAmplifier++;

            int cap = (int) (entry.getBaseDurationTicks() * durationCapMultiplier);
            int boosted = (int) (current.getDuration() * (1.0 + 0.5 * level));
            int newDuration = Math.min(boosted, Math.max(cap, current.getDuration()));

            if (newAmplifier != current.getAmplifier() || newDuration > current.getDuration()) {
                SpecialEffectUtil.reapply(victim, current, newDuration, newAmplifier);
            }
        }
    }
}
