package io.github.oceanio.enchanttuner.feature.tuning.special;

// ===== チェーン系エンチャント（2026-12-10追加、2026-12-11に連携から改名） =====

import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.CustomEnchant;
import org.bukkit.inventory.ItemStack;

/**
 * チェーン系エンチャント（剣5種／弓5種／杖5種）の登録プレースホルダ。
 * クラス名は旧「連携」時代のまま（内部名のみで、定義ID・PDCキーには影響しない）。
 *
 * 効果IDは武器種をまたいで共通の6種：
 * chain_gain（獲得量の基準+1）／chain_decay（減衰間隔の基準+50%）／
 * chain_hit_gain（命中・的中時さらに基準+0.5）／chain_just_guard（剣・反撃の刃、基準+2.5）／
 * chain_counter（弓・杖、被弾時基準+1）／chain_release（消費時CT短縮の基準3%/チェーン）。
 * 実際の効果量は基準効果 × (1 + %/100) で、100.0% のとき基準の2倍
 * （＝旧最大レベル相当）になる。
 *
 * チェーン（通常攻撃で溜まり、特殊武器の左効果・スキルで消費して
 * 累乗倍率になる仕組み）は SpecialWeapon 側のシステムであり、二重適用を
 * 防ぐため EnchantTuner 側では汎用効果として代用実装しない。
 * 杖のCT系（StaffHookHandler）と同じ扱いで、ET 側の責務はここまで：
 * - エンチャントの定義（対象・percent: true・数値args）を enchants.yml で用意する
 * - 付与時にパーセント値をアイテムの PDC へ保存する
 *   （キー: enchanttuner:&lt;定義ID&gt;、型: INTEGER、値 = %×10。あわせて
 *   enchanttuner:percent_format / BYTE マーカーを刻む。TuningService.markAsApplied が記録。
 *   旧レベル形式の既存アイテムは lore 再生成時に自動移行される）
 *
 * チェーンへの反映は SpecialWeapon 側がこの PDC を読んで実装する。
 * 各エンチャントの PDCキー・レベル範囲・意味の一覧は納品 README を参照。
 */
public final class RenkeiHookHandler implements CustomEnchant {

    @Override
    public void apply(ItemStack item, int level) {
        // レベルは TuningService.markAsApplied が定義キーで記録する
    }

    @Override
    public boolean hasTuning(ItemStack item) {
        return false;
    }
}
