package io.github.oceanio.enchanttuner.feature.tuning.special;

// ===== 特殊武器エンチャント（2026-12-10追加） =====

import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.CustomEnchant;
import org.bukkit.inventory.ItemStack;

/**
 * 浸透（inflict_pierce）：自分の付与した効果が解除されにくくなる。
 *
 * このハンドラ自体はマーカー（レベル記録のみ）で、実処理は
 * {@link EffectAttribution} 側で行う：
 * 効果の付与が記録される時点で、付与者のインベントリに「浸透」付きの剣があれば
 * その効果に pierce フラグが付き、観測可能な解除（牛乳／プラグイン／コマンド）を
 * 1回だけ無効化する。自然消滅は対象外（近似。設計ドキュメント参照）。
 */
public final class InflictPierceHandler implements CustomEnchant {

    @Override
    public void apply(ItemStack item, int level) {
        // レベルは TuningService.markAsApplied が定義キーで記録する
    }

    @Override
    public boolean hasTuning(ItemStack item) {
        return false;
    }
}
