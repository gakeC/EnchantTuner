package io.github.oceanio.enchanttuner.feature.tuning;

/** Events that can activate a YAML configured enchant effect. */
public enum EffectTrigger {
    BLOCK_BREAK,
    MELEE_ATTACK,
    ENTITY_KILL,
    // ===== 特殊武器エンチャント（2026-12-10追加） =====
    /**
     * 旧・守護（guard_aura）用の定期tick。2026-12-11 の効果軸廃止で発火側は
     * 削除済み。古いサーバー側YAMLに passive_tick が残っていても定義読み込みで
     * 落ちないよう、値自体は互換のため残す（発火することはない）。
     */
    PASSIVE_TICK;

    /**
     * YAML のトリガー名を変換する。未知の値（YAML だけ先に更新され jar が旧版、等）では
     * 例外を投げず null を返す。呼び出し側（EnchantPool）は警告を出してその定義を
     * スキップすること（2026-12-10：PASSIVE_TICK 不整合で起動時例外になった事故への対応）。
     */
    public static EffectTrigger fromConfig(String value) {
        if (value == null) return null;
        try {
            return valueOf(value.trim().toUpperCase().replace('-', '_'));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
