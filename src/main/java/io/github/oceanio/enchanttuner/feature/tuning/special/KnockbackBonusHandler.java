package io.github.oceanio.enchanttuner.feature.tuning.special;

// ===== 特殊武器エンチャント（2026-12-10追加） =====

import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.CustomEnchant;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.Map;

/**
 * 衝撃（knockback_bonus）：命中時ノックバック強化。
 * バニラのノックバックはダメージ処理後にサーバ側で適用されるため、
 * 追加分は翌tickに速度を加算する方式（近似）で実装する。
 */
public final class KnockbackBonusHandler implements CustomEnchant {
    private final JavaPlugin plugin;

    public KnockbackBonusHandler(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void apply(ItemStack item, int level) {
        // レベルは TuningService.markAsApplied が定義キーで記録する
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

        double horizontal = SpecialEffectUtil.doubleArg(args, "horizontal-per-level", 0.4) * level;
        double vertical = SpecialEffectUtil.doubleArg(args, "vertical-per-level", 0.12) * level;

        Vector direction = victim.getLocation().toVector().subtract(attacker.getLocation().toVector());
        direction.setY(0);
        if (direction.lengthSquared() < 0.0001) {
            direction = attacker.getLocation().getDirection().setY(0);
        }
        if (direction.lengthSquared() < 0.0001) return;
        direction.normalize().multiply(horizontal);
        direction.setY(vertical);

        Vector bonus = direction.clone();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (victim.isValid() && !victim.isDead()) {
                victim.setVelocity(victim.getVelocity().add(bonus));
            }
        });
    }
}
