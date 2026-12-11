package io.github.oceanio.enchanttuner.feature.tuning.special;

// ===== 特殊武器エンチャント（2026-12-10追加） =====

import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.CustomEnchant;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 共鳴打（resonate_others）：命中時、確率（既定20%）で
 * 敵に付いている「他人が付けた効果」のうち1つを Lv+1 する。
 * 持続はそのまま維持する。増幅後のレベルは9を上限とする（近似）。
 */
public final class ResonateOthersHandler implements CustomEnchant {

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

        int chance = SpecialEffectUtil.integerArg(args, "chance-percent", 20);
        if (ThreadLocalRandom.current().nextInt(100) >= chance) return;
        int amplifierCap = SpecialEffectUtil.integerArg(args, "amplifier-cap", 9);

        List<PotionEffect> candidates = new ArrayList<>();
        for (PotionEffect current : victim.getActivePotionEffects()) {
            EffectAttribution.TrackedEffect entry = EffectAttribution.getEntry(victim, current.getType());
            if (entry != null && entry.getApplier() != null
                    && entry.getApplier().equals(attacker.getUniqueId())) {
                continue; // 自分の効果は対象外
            }
            if (current.getAmplifier() < amplifierCap) candidates.add(current);
        }
        if (candidates.isEmpty()) return;

        PotionEffect chosen = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        SpecialEffectUtil.reapply(victim, chosen, chosen.getDuration(), chosen.getAmplifier() + 1);
    }
}
