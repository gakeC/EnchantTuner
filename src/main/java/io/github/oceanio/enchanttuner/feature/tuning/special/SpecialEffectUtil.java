package io.github.oceanio.enchanttuner.feature.tuning.special;

// ===== 特殊武器エンチャント（2026-12-10追加） =====

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;

import java.util.Map;

/** 特殊武器エンチャントのハンドラ群で共有する小物ユーティリティ。 */
final class SpecialEffectUtil {

    private SpecialEffectUtil() {
    }

    static int integerArg(Map<String, Object> args, String key, int fallback) {
        Object value = args.get(key);
        if (value instanceof Number number) return number.intValue();
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    static double doubleArg(Map<String, Object> args, String key, double fallback) {
        Object value = args.get(key);
        if (value instanceof Number number) return number.doubleValue();
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    /**
     * 物理的な近接攻撃（通常攻撃／薙ぎ払い）かどうか。
     * 魔法ダメージ等に剣エンチャントが反応しないようガードする。
     */
    static boolean isPhysicalMelee(EntityDamageByEntityEvent event) {
        return event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK
                || event.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK;
    }

    /**
     * 現在の効果の見た目フラグ（ambient/particles/icon）を引き継いで付け直す。
     * バニラの addPotionEffect の置換規則（同Lv以上なら長い方が優先、高Lvなら無条件で置換）に従うため、
     * 呼び出し側は「同Lvで持続を伸ばす」か「Lvを上げる」用途でのみ使うこと。
     */
    static void reapply(LivingEntity target, PotionEffect current, int durationTicks, int amplifier) {
        target.addPotionEffect(new PotionEffect(
                current.getType(),
                Math.max(1, durationTicks),
                amplifier,
                current.isAmbient(),
                current.hasParticles(),
                current.hasIcon()
        ));
    }
}
