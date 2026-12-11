package io.github.oceanio.enchanttuner.feature.tuning;

import org.bukkit.NamespacedKey;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

// ===== 効果軸エンチャント廃止（2026-12-11） =====
/**
 * 廃止したエンチャント18種のブロックリスト。
 *
 * 設計ルール「エンチャントはチェーン、アーティファクトは効果」への回帰で、
 * 剣6種（衝撃／増幅刃／浸透／相乗り／共鳴打／追い風）・
 * 弓6種（効果付与／持続延長／拡散／伝播／二重付与／標的）・
 * 杖5種（魔力増幅／癒力／スキル効果アップ／守護／共鳴）を削除した。
 * 2026-12-11 夜に水属性（fluid_heal、旧表示名「水流の加護」）も廃止。
 * 残る特殊系はチェーン系15種＋詠唱短縮／還流。
 *
 * サーバー側 YAML（enchants.yml／EnchantPool.yml／enchants/ フォルダ）に
 * 古い定義・プール登録が残っていても復活させないため、EnchantPool の
 * 読み込み時にここで弾く。既存アイテムに付与済みの分は TuningService が
 * PDC・付与記録から掃除し、lore 行は EnchantUtils が表示名で消す。
 */
public final class RetiredEnchants {

    /** 廃止した定義ID（18種）。 */
    public static final Set<String> IDS = Set.of(
            // 剣（効果アップ系）
            "impact", "amplify_blade", "penetration",
            "ride_along", "resonance_strike", "tailwind",
            // 弓（効果付与系）
            "effect_grant", "duration_extend", "spread",
            "chain", "dual", "mark",
            // 杖（効果系）
            "magic_amplify", "heal_power", "skill_amplify",
            "guard", "resonance",
            // 2026-12-11 夜に廃止（旧表示名「水流の加護」）
            "fluid_heal");

    /** 廃止したエンチャントの表示名。既存アイテムの lore 行除去に使う。 */
    public static final Set<String> DISPLAY_NAMES = Set.of(
            "衝撃", "増幅刃", "浸透", "相乗り", "共鳴打", "追い風",
            "効果付与", "持続延長", "拡散", "伝播", "二重付与", "標的",
            "魔力増幅", "癒力", "スキル効果アップ", "守護", "共鳴",
            "水属性");

    /**
     * 改名したエンチャントの旧表示名（定義ID → 旧表示名）。
     * サーバー側 YAML の旧 display-name で改名が上書きされないよう、
     * 同梱定義の表示名を優先するために使う。旧 lore 行の除去にも使う。
     */
    public static final Map<String, String> LEGACY_DISPLAY_NAMES = Map.of(
            // 2026-12-11: 水流の加護 → 水属性
            "fluid_heal", "水流の加護");

    /**
     * lore 再生成で消してよい行の名前部分（廃止分の表示名・定義IDと、
     * 改名分の旧表示名）。表示名が空だった時期の行は定義IDで出ている。
     */
    public static final Set<String> LORE_NAMES_TO_REMOVE = buildLoreNames();

    private RetiredEnchants() {
    }

    private static Set<String> buildLoreNames() {
        Set<String> names = new HashSet<>(DISPLAY_NAMES);
        names.addAll(IDS);
        names.addAll(LEGACY_DISPLAY_NAMES.values());
        return Set.copyOf(names);
    }

    public static boolean isRetired(String definitionId) {
        return definitionId != null && IDS.contains(definitionId);
    }

    /**
     * PDCキー／conflicts のキーが廃止分かどうか。
     * 他プラグインの同名キー（例: 他所の {@code :mark}）を巻き込まないよう、
     * 名前空間が enchanttuner のものだけを対象にする。
     */
    public static boolean isRetiredKey(NamespacedKey key) {
        return key != null
                && "enchanttuner".equals(key.getNamespace())
                && IDS.contains(key.getKey());
    }

    /** 付与記録（applied_enchants）の1項目が廃止分かどうか。 */
    public static boolean isRetiredAppliedEntry(String entry) {
        if (entry == null) {
            return false;
        }
        String trimmed = entry.trim();
        if (IDS.contains(trimmed)) {
            return true;
        }
        return isRetiredKey(NamespacedKey.fromString(trimmed));
    }
}
