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
 * 相乗り（extend_others）：命中時、敵に付いている「他人が付けた効果」の
 * 持続を +2秒/エンチャントLv 延長する。
 * 付与者が自分である効果は対象外。付与者不明の効果は「他人側」として扱う。
 */
public final class ExtendOthersHandler implements CustomEnchant {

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

        int bonusTicks = SpecialEffectUtil.integerArg(args, "seconds-per-level", 2) * 20 * level;

        for (PotionEffect current : victim.getActivePotionEffects()) {
            EffectAttribution.TrackedEffect entry = EffectAttribution.getEntry(victim, current.getType());
            if (entry != null && entry.getApplier() != null
                    && entry.getApplier().equals(attacker.getUniqueId())) {
                continue; // 自分の効果は対象外
            }
            SpecialEffectUtil.reapply(victim, current, current.getDuration() + bonusTicks, current.getAmplifier());
        }
    }
}
