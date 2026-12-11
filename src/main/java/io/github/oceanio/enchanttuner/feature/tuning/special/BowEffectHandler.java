package io.github.oceanio.enchanttuner.feature.tuning.special;

// ===== 特殊武器エンチャント（2026-12-10追加） =====

import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.CustomEnchant;
import org.bukkit.inventory.ItemStack;

/**
 * 弓エンチャント（effect_arrow / extend_applied / spread_effect / chain_effect /
 * dual_effect / mark_target）の登録用プレースホルダ。
 *
 * TuningFeature の検証（定義内の effect id が登録済みであること）を通すためのもので、
 * 実際の処理は発射時スナップショット方式の {@link EffectArrowService} が担う。
 * レベルは TuningService.markAsApplied が定義キーで記録し、
 * EffectArrowService が TuningService.getEnchantLevel で読み取る。
 */
public final class BowEffectHandler implements CustomEnchant {

    @Override
    public void apply(ItemStack item, int level) {
        // レベルは TuningService.markAsApplied が定義キーで記録する
    }

    @Override
    public boolean hasTuning(ItemStack item) {
        return false;
    }
}
