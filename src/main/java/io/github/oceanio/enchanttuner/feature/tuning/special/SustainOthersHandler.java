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
 * 追い風（sustain_others）：効果中の敵を殴ると、その効果が切れにくくなる。
 * 実装は2段構え：
 * - 命中時、「他人が付けた効果」の残り持続を +15%（最低+1秒）する
 * - その効果に sustain フラグを立て、観測可能な解除（牛乳／プラグイン／コマンド）を
 *   1回だけ無効化する（{@link EffectAttribution} 側で処理）
 */
public final class SustainOthersHandler implements CustomEnchant {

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

        int percent = SpecialEffectUtil.integerArg(args, "duration-bonus-percent", 15);

        for (PotionEffect current : victim.getActivePotionEffects()) {
            EffectAttribution.TrackedEffect entry = EffectAttribution.getEntry(victim, current.getType());
            if (entry != null && entry.getApplier() != null
                    && entry.getApplier().equals(attacker.getUniqueId())) {
                continue; // 自分の効果は対象外
            }
            int bonus = Math.max(20, current.getDuration() * percent / 100);
            SpecialEffectUtil.reapply(victim, current, current.getDuration() + bonus, current.getAmplifier());
            EffectAttribution.markSustained(victim, current);
        }
    }
}
