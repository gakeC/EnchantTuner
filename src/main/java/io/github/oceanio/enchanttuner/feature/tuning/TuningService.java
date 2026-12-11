package io.github.oceanio.enchanttuner.feature.tuning;

import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.CustomEnchant;
import org.bukkit.event.Event;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.EnchantUtils;

/**
 * 厳選システムのビジネスロジックを担当するクラス。
 * イベント処理(CraftItemEvent等)は TuningListener 側で行う。
 */
public class TuningService {

    private final EnchantPool pool;
    private final Map<NamespacedKey, CustomEnchant> customEnchants;
    private final Map<String, CustomEnchant> effectHandlers;

    private final NamespacedKey appliedEnchantsKey;

    /**
     * パーセント形式マーカー（enchanttuner:percent_format / BYTE）。
     * このPDCがあるアイテムでは、パーセント型エンチャント（チェーン系）の
     * INTEGER 値がレベルではなく %×10（123 = 12.3%）を表す。
     * マーカーが無い既存アイテムの値は旧レベルとして読み、移行換算する。
     * 非パーセント型（詠唱短縮・還流等）の値はマーカーの有無によらずレベル。
     */
    private final NamespacedKey percentFormatKey;

    // SpecialWeapon プラグインが特殊武器アイテムへ刻む武器ID。
    // このPDCを持つアイテムには、バニラ系エンチャントを候補に出さない。
    private static final NamespacedKey SPECIAL_WEAPON_ID_KEY =
            NamespacedKey.fromString("specialweapon:weapon_id");

    public static final int MAX_ENCHANTS = 5;

    // 現在のエンチャント数(index) → 次の1個を付与するのに必要な腐肉数
    private static final int[] FLESH_COST = {1, 2, 5, 10, 20};

    public TuningService(EnchantPool pool, JavaPlugin plugin) {
        this(pool, plugin, Map.of(), Map.of());
    }

    public TuningService(EnchantPool pool, JavaPlugin plugin,
                         Map<NamespacedKey, CustomEnchant> customEnchants) {
        this(pool, plugin, customEnchants, Map.of());
    }

    public TuningService(EnchantPool pool, JavaPlugin plugin,
                         Map<NamespacedKey, CustomEnchant> customEnchants,
                         Map<String, CustomEnchant> effectHandlers) {
        this.pool = pool;
        this.customEnchants = Map.copyOf(customEnchants);
        this.effectHandlers = Map.copyOf(effectHandlers);
        this.appliedEnchantsKey = new NamespacedKey(plugin, "applied_enchants");
        this.percentFormatKey = new NamespacedKey(plugin, "percent_format");
    }

    /** Execute all configured effects for the supplied trigger and item. */
    public void dispatchEffects(ItemStack item, EffectTrigger trigger, Event event) {
        if (item == null || item.getType().isAir()) return;
        for (EnchantDefinition definition : pool.getDefinitions()) {
            if (definition.getType() != EnchantDefinition.EnchantType.CUSTOM
                    || !definition.isEnabled()) continue;
            int level = getAppliedLevel(item, definition);
            if (level < 1) continue;
            for (EffectDefinition effect : definition.getEffects()) {
                if (!effect.triggers().contains(trigger)) continue;
                CustomEnchant handler = effectHandlers.get(effect.id());
                if (handler == null) {
                    Bukkit.getLogger().warning("Unknown effect id '" + effect.id() + "' in enchant '" + definition.getId() + "'");
                    continue;
                }
                handler.onTrigger(item, level, event, effect.args());
            }
        }
    }

    // ===== 特殊武器エンチャント（2026-12-10追加） =====
    /**
     * 指定IDのエンチャントがアイテムに付与されている値を返す（未付与・未定義なら0）。
     * パーセント型（チェーン系）ではレベルではなく %×10（123 = 12.3%）を返す。
     * 旧レベル形式の既存アイテムは移行換算した値を返す。
     */
    public int getEnchantLevel(ItemStack item, String enchantId) {
        EnchantDefinition definition = pool.getDefinition(enchantId);
        if (definition == null || item == null || item.getType().isAir()) return 0;
        return getAppliedLevel(item, definition);
    }

    /**
     * パーセント型エンチャントの値（%×10、0〜1000）を返す。
     * 未付与・未定義・パーセント型でない場合は -1。
     * 旧レベル形式の既存アイテムは移行換算した値を返す（0.0% も付与済みとして 0 を返す）。
     */
    public int getEnchantPercentTenths(ItemStack item, String enchantId) {
        EnchantDefinition definition = pool.getDefinition(enchantId);
        if (definition == null || !definition.isPercent()
                || item == null || item.getType().isAir()) return -1;
        Integer tenths = getAppliedPercentTenths(item, definition);
        return tenths == null ? -1 : tenths;
    }

    /**
     * 旧レベル → パーセント（%×10）の移行換算。既存アイテムの効果量を変えないための換算で、
     * 「効果量 = 基準効果 × (1 + %/100)、100.0% で旧最大レベル相当」という新仕様に合わせる。
     * 旧最大レベル2（連撃・チェーン解放等）: Lv1 → 0.0%（基準効果＝旧Lv1相当）、Lv2 → 100.0%。
     * 旧最大レベル1（残響・疾風・反撃等）: Lv1 → 100.0%（旧効果そのまま）。
     */
    static int legacyLevelToPercentTenths(EnchantDefinition definition, int level) {
        int maxLevel = Math.max(1, definition.getMaxLevel());
        double percent = 100.0 * (2.0 * level / maxLevel - 1.0);
        return (int) Math.max(0, Math.min(1000, Math.round(percent * 10)));
    }

    /**
     * パーセント型エンチャントの付与値（%×10）。未付与なら null。
     * マーカー（percent_format）があれば PDC 値をそのまま %×10 として読み、
     * 無ければ旧レベルとして移行換算する。値の記録が無く付与記録だけある場合は
     * 旧Lv1相当として復旧する（マーカー有りなら 0.0% として扱う）。
     */
    private Integer getAppliedPercentTenths(ItemStack item, EnchantDefinition definition) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        boolean percentFormat = pdc.has(percentFormatKey, PersistentDataType.BYTE);
        Integer raw = pdc.get(definition.getKey(), PersistentDataType.INTEGER);
        if (raw == null) {
            // YAML 差し替え等で定義キー（名前空間）が変わった既存アイテムの復旧
            for (NamespacedKey key : pdc.getKeys()) {
                if (key.getKey().equals(definition.getId())) {
                    raw = pdc.get(key, PersistentDataType.INTEGER);
                    if (raw != null) break;
                }
            }
        }
        if (raw != null) {
            if (percentFormat) {
                return Math.max(0, Math.min(1000, raw));
            }
            return raw >= 1 ? legacyLevelToPercentTenths(definition, raw) : null;
        }
        if (hasBeenAppliedId(pdc, definition.getId())) {
            return percentFormat ? 0 : legacyLevelToPercentTenths(definition, 1);
        }
        return null;
    }

    /** 指定IDのエンチャント定義を返す（無ければ null）。 */
    public EnchantDefinition getDefinition(String enchantId) {
        return pool.getDefinition(enchantId);
    }
    // ===== 特殊武器エンチャント対応ここまで =====

    private int getAppliedLevel(ItemStack item, EnchantDefinition definition) {
        if (definition.isPercent()) {
            Integer tenths = getAppliedPercentTenths(item, definition);
            return tenths == null ? 0 : tenths;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return 0;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        int level = pdc.getOrDefault(definition.getKey(), PersistentDataType.INTEGER, 0);
        if (level < 1) {
            // YAML 差し替え等で定義キー（名前空間）が変わった既存アイテムの復旧。
            // キーの末尾（定義ID）が一致する INTEGER 記録があればそれを使う。
            // これが無いと refreshEnchantLore が「未付与」と誤判定し、
            // 既存の特殊エンチャント行だけ消して再表示しない。
            for (NamespacedKey key : pdc.getKeys()) {
                if (key.getKey().equals(definition.getId())) {
                    Integer stored = pdc.get(key, PersistentDataType.INTEGER);
                    if (stored != null && stored >= 1) {
                        level = stored;
                        break;
                    }
                }
            }
        }
        if (level < 1 && hasBeenAppliedId(pdc, definition.getId())) {
            // レベル記録が見つからなくても付与記録があれば最低レベル1として表示・効果を復旧する
            level = 1;
        }
        // Old items store custom effect levels under their built-in effect key.
        if (level < 1 && hasBeenApplied(pdc, definition.getKey())) {
            CustomEnchant legacy = customEnchants.get(definition.getKey());
            if (legacy != null && legacy.hasTuning(item)) return 1;
            for (EffectDefinition effect : definition.getEffects()) {
                CustomEnchant handler = effectHandlers.get(effect.id());
                if (handler != null && handler.hasTuning(item)) return 1;
            }
        }
        return level;
    }

    /** SpecialWeapon の特殊武器かどうかを、アイテムPDCの武器IDで判定する。 */
    private boolean isSpecialWeapon(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }
        return isSpecialWeapon(item.getItemMeta().getPersistentDataContainer());
    }

    private boolean isSpecialWeapon(PersistentDataContainer pdc) {
        return SPECIAL_WEAPON_ID_KEY != null
                && pdc.has(SPECIAL_WEAPON_ID_KEY, PersistentDataType.STRING);
    }

    /** バニラ系ではなく、カスタム定義として扱えるかどうか。 */
    private boolean isCustomDefinition(EnchantDefinition definition) {
        return definition.getType() == EnchantDefinition.EnchantType.CUSTOM
                && !"minecraft".equals(definition.getKey().getNamespace());
    }

    /**
     * 上限・コスト判定に数える付与済み件数。
     * 特殊武器では、過去に付いたバニラ系（表示は非表示）を数えず、
     * カスタム系（定義不明分を含む）だけを数える。
     */
    private int countRelevantAppliedEnchants(ItemStack item, PersistentDataContainer pdc) {
        if (isSpecialWeapon(pdc)) {
            return countRecordedCustomEnchants(pdc);
        }
        return countAppliedEnchants(pdc);
    }

    /** 特殊武器では、既存バニラ系との競合でカスタム候補を弾かない。 */
    private List<NamespacedKey> relevantConflicts(EnchantDefinition definition,
                                                  boolean specialWeapon) {
        // 廃止分への競合参照は、付与記録に残っていても候補を弾かない
        // （読み込み時にも除去するが、定義が直接渡された場合の保険）。
        List<NamespacedKey> conflicts = definition.getConflicts().stream()
                .filter(key -> !RetiredEnchants.isRetiredKey(key))
                .toList();
        if (!specialWeapon) {
            return conflicts;
        }
        return conflicts.stream()
                .filter(key -> !"minecraft".equals(key.getNamespace()))
                .toList();
    }

    /**
     * 廃止した効果軸エンチャント（RetiredEnchants）が付与済みの既存アイテムから、
     * レベル記録（PDC: enchanttuner:&lt;廃止ID&gt;）と付与記録（applied_enchants）の
     * 該当項目を取り除く。これをしないと廃止分が5個上限・腐肉コストに数え続け、
     * refreshEnchantLore の「復元できない記録がある場合は表示を変えない」ガードにも
     * 引っかかって lore が永久に更新されなくなる。lore 行自体は refreshEnchantLore が消す。
     * 変更があった場合のみ ItemMeta を書き戻す。
     */
    public void pruneRetiredEnchants(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        boolean changed = false;
        for (NamespacedKey key : new HashSet<>(pdc.getKeys())) {
            if (RetiredEnchants.isRetiredKey(key)) {
                pdc.remove(key);
                changed = true;
            }
        }
        String applied = pdc.get(appliedEnchantsKey, PersistentDataType.STRING);
        if (applied != null && !applied.isEmpty()) {
            List<String> kept = Arrays.stream(applied.split(","))
                    .map(String::trim)
                    .filter(entry -> !entry.isEmpty()
                            && !RetiredEnchants.isRetiredAppliedEntry(entry))
                    .toList();
            String joined = String.join(",", kept);
            if (!joined.equals(applied)) {
                if (kept.isEmpty()) {
                    pdc.remove(appliedEnchantsKey);
                } else {
                    pdc.set(appliedEnchantsKey, PersistentDataType.STRING, joined);
                }
                changed = true;
            }
        }
        if (changed) {
            item.setItemMeta(meta);
        }
    }

    // ===== 確定のエンチャントストーン対応（2026-12-10追加） =====
    /**
     * 対象アイテムに今すぐ付与できる候補（プールエントリ）を返す。
     * 条件は rollEnchantment の抽選候補と完全に同一
     * （weight &gt; 0／定義が有効／対象一致／競合なし／付与済みでない／5個未満）。
     * 特殊武器（specialweapon:weapon_id を持つアイテム）では、
     * バニラ系定義を除外してカスタム定義だけを候補にする。
     * 候補が無い場合（上限到達・メタ無しを含む）は空のListを返す。
     */
    public List<EnchantPoolEntry> getCandidateEntries(ItemStack item) {

        // 廃止分が付いた既存アイテムでも上限・候補判定を壊さないよう先に掃除する
        pruneRetiredEnchants(item);
        ItemMeta meta = item.getItemMeta();

        if (meta == null) {
            return List.of();
        }

        PersistentDataContainer pdc =
                meta.getPersistentDataContainer();
        boolean specialWeapon = isSpecialWeapon(pdc);

        // 5個上限チェック。特殊武器では既存のバニラ系記録を数えず、
        // カスタム系だけを上限判定に使う（非表示のバニラ系で候補が全滅しないため）。
        int appliedCount = countRelevantAppliedEnchants(item, pdc);
        if (appliedCount >= MAX_ENCHANTS) {
            Bukkit.getLogger().info("[EnchantTuner] 候補なし: 上限到達（付与済み "
                    + appliedCount + "/" + MAX_ENCHANTS + "、対象=" + item.getType() + "）");
            return List.of();
        }
        List<EnchantPoolEntry> candidates = pool.getEntries().stream()
                .filter(entry -> entry.getWeight() > 0)
                .filter(entry -> {
                    EnchantDefinition def = pool.getDefinition(entry.getEnchantId());
                    return def != null && def.isEnabled()
                            && (!specialWeapon || isCustomDefinition(def))
                            && (def.getType() != EnchantDefinition.EnchantType.CUSTOM
                            || !def.getEffects().isEmpty() && def.getEffects().stream().allMatch(effect -> effectHandlers.containsKey(effect.id()))
                            || customEnchants.containsKey(def.getKey()))
                            && def.getTargets().stream().anyMatch(target -> TargetMatcher.canEnchant(target, item))
                            && ConflictChecker.canEnchant(relevantConflicts(def, specialWeapon), pdc, appliedEnchantsKey)
                            && !hasBeenApplied(pdc, def.getKey());
                })
                .toList();
        if (candidates.isEmpty()) {
            logCandidateExclusionReasons(item, pdc, specialWeapon, appliedCount);
        }
        return candidates;
    }

    /**
     * 候補がゼロのとき、除外理由の内訳をログに出す（実機切り分け用）。
     * 「定義67・プール67なのに候補が出ない」状態の原因を1回の試行で特定できるようにする。
     */
    private void logCandidateExclusionReasons(ItemStack item, PersistentDataContainer pdc,
                                              boolean specialWeapon, int appliedCount) {
        Map<String, List<String>> reasons = new LinkedHashMap<>();
        for (EnchantPoolEntry entry : pool.getEntries()) {
            String id = entry.getEnchantId();
            EnchantDefinition def = pool.getDefinition(id);
            String reason;
            if (entry.getWeight() <= 0) {
                reason = "weight<=0";
            } else if (def == null) {
                reason = "定義なし";
            } else if (!def.isEnabled()) {
                reason = "enable:false";
            } else if (specialWeapon && !isCustomDefinition(def)) {
                reason = "バニラ系（特殊武器では除外）";
            } else if (def.getType() == EnchantDefinition.EnchantType.CUSTOM
                    && !customEnchants.containsKey(def.getKey())
                    && def.getEffects().isEmpty()) {
                reason = "effects空";
            } else if (def.getType() == EnchantDefinition.EnchantType.CUSTOM
                    && !customEnchants.containsKey(def.getKey())
                    && !def.getEffects().stream().allMatch(effect -> effectHandlers.containsKey(effect.id()))) {
                reason = "ハンドラ未登録のeffect";
            } else if (def.getTargets().stream()
                    .noneMatch(target -> TargetMatcher.canEnchant(target, item))) {
                reason = "対象カテゴリ不一致" + def.getTargets();
            } else if (!ConflictChecker.canEnchant(
                    relevantConflicts(def, specialWeapon), pdc, appliedEnchantsKey)) {
                reason = "競合";
            } else if (hasBeenApplied(pdc, def.getKey())) {
                reason = "付与済み";
            } else {
                reason = "候補のはず（要調査）";
            }
            reasons.computeIfAbsent(reason, k -> new ArrayList<>()).add(id);
        }
        // 内訳の件数は1行目にも入れる。詳細行に接頭辞が無いと
        // コンソール検索（EnchantTuner）で内訳だけ見えなくなるため（2026-12-11 実機）。
        StringBuilder summary = new StringBuilder();
        reasons.forEach((reason, ids) -> summary.append(reason).append("=").append(ids.size()).append("件 "));
        Bukkit.getLogger().info("[EnchantTuner] 候補なし: 対象=" + item.getType()
                + " 特殊武器=" + specialWeapon
                + " 付与済み=" + appliedCount + "/" + MAX_ENCHANTS
                + " 付与記録=" + pdc.get(appliedEnchantsKey, PersistentDataType.STRING)
                + " 内訳: " + summary.toString().trim());
        reasons.forEach((reason, ids) -> Bukkit.getLogger().info(
                "[EnchantTuner] 候補なし内訳 " + reason + " " + ids.size() + "件: " + ids));
    }

    /**
     * 対象アイテムに今すぐ付与できる候補（エンチャント定義）を返す。
     * 確定のエンチャントストーンの選択GUI用。条件は getCandidateEntries と同一。
     */
    public List<EnchantDefinition> getCandidates(ItemStack item) {
        List<EnchantDefinition> result = new ArrayList<>();
        for (EnchantPoolEntry entry : getCandidateEntries(item)) {
            EnchantDefinition def = pool.getDefinition(entry.getEnchantId());
            if (def != null && !result.contains(def)) {
                result.add(def);
            }
        }
        return result;
    }

    /**
     * 指定したエンチャントを対象アイテムに確定付与する。
     * レベルは rollLevel の確率表、パーセント型は rollPercentTenths の
     * 累乗反比例分布で決まる（戻り値もパーセント型では %×10）。
     * 付与処理（バニラ付与／カスタム効果の apply／付与済み記録／lore）は
     * TuningListener の確定処理と同一。付与したレベルを返し、失敗時は 0 を返す。
     */
    public int applyEnchantment(ItemStack item, EnchantDefinition definition) {
        // 候補抽出を通らない直接呼び出しでも、特殊武器へバニラ系を付けない。
        if (item == null || definition == null
                || RetiredEnchants.isRetired(definition.getId())
                || isSpecialWeapon(item) && !isCustomDefinition(definition)) {
            return 0;
        }
        int level = rollValue(definition);

        if (definition.getType() == EnchantDefinition.EnchantType.VANILLA) {
            Enchantment enchant =
                    Registry.ENCHANTMENT.get(definition.getKey());

            if (enchant == null) {
                return 0;
            }
            //これが付与
            item.addUnsafeEnchantment(enchant, level);
        } else if (definition.getType() == EnchantDefinition.EnchantType.CUSTOM) {
            boolean appliedAny = false;
            if (!definition.getEffects().isEmpty()) {
                Set<CustomEnchant> applied = Collections.newSetFromMap(new IdentityHashMap<>());
                for (EffectDefinition effect : definition.getEffects()) {
                    CustomEnchant handler = effectHandlers.get(effect.id());
                    if (handler != null && applied.add(handler)) {
                        handler.apply(item, level, effect.args());
                        appliedAny = true;
                    }
                }
            } else {
                CustomEnchant customEnchant = customEnchants.get(definition.getKey());
                if (customEnchant != null) {
                    customEnchant.apply(item, level);
                    appliedAny = true;
                }
            }
            if (!appliedAny) {
                return 0;
            }
        }

        markAsApplied(item, definition, level);
        if (definition.getType() == EnchantDefinition.EnchantType.CUSTOM) {
            refreshEnchantLore(item);
        }
        return level;
    }
    // ===== 確定のエンチャントストーン対応ここまで =====

    /**
     * 対象アイテムに新しいエンチャントを1つロールする。
     * 既に付与済みの種類は候補から除外される。
     * 5個上限に達している場合は空のMapを返す。
     */
    public Map<EnchantDefinition, Integer> rollEnchantment(ItemStack item) {

        Map<EnchantDefinition, Integer> result = new HashMap<>();

        // 候補抽出は getCandidateEntries に共通化（条件は従来と同一）
        List<EnchantPoolEntry> candidates = getCandidateEntries(item);

        if (candidates.isEmpty()) {
            return result;
        }

        long totalWeight = candidates.stream().mapToLong(EnchantPoolEntry::getWeight).sum();
        long roll = ThreadLocalRandom.current().nextLong(totalWeight);
        EnchantPoolEntry selected = candidates.getLast();
        for (EnchantPoolEntry candidate : candidates) {
            roll -= candidate.getWeight();
            if (roll < 0) {
                selected = candidate;
                break;
            }
        }
        EnchantDefinition definition = pool.getDefinition(selected.getEnchantId());

        int level =
                rollValue(definition);

        result.put(
                definition,
                level
        );

        return result;
    }

    /**
     * 対象のエンチャントのレベルを決定
     */
    public int rollLevel(int maxLevel) {
        int roll = ThreadLocalRandom.current().nextInt(100);

        if (roll < 50) return 1;
        if (roll < 80) return Math.min(2, maxLevel);
        if (roll < 95) return Math.min(3, maxLevel);
        if (roll < 99) return Math.min(4, maxLevel);
        return maxLevel;
    }

    /** 付与値を抽選する（パーセント型は %×10、それ以外はレベル）。 */
    private int rollValue(EnchantDefinition definition) {
        return definition.isPercent()
                ? rollPercentTenths()
                : rollLevel(definition.getMaxLevel());
    }

    /**
     * パーセント型エンチャントの値を抽選する（%×10、既定 1.0%〜100.0%）。
     * 小数点第一位までの離散値 v に対し、確率が 1 / v^n に比例する
     * 累乗の反比例分布（n・最小値・最大値は enchants.yml の percent-enchants で調整可）。
     * 既定（n=2、1.0〜100.0%）では中央値約2.0%、10%超は約9%、50%超は約1%、
     * 100.0% ちょうどは約10万分の1と、高値ほど物すごくレアになる。
     */
    public int rollPercentTenths() {
        return rollPercentTenths(pool.getPercentMinTenths(), pool.getPercentMaxTenths(),
                pool.getPercentExponent(), ThreadLocalRandom.current().nextDouble());
    }

    /** rollPercentTenths の本体。uniform は [0,1) の一様乱数（テスト用に分離）。 */
    static int rollPercentTenths(int minTenths, int maxTenths, double exponent, double uniform) {
        int min = Math.max(1, Math.min(1000, minTenths));
        int max = Math.max(min, Math.min(1000, maxTenths));
        double total = 0.0;
        for (int tenths = min; tenths <= max; tenths++) {
            total += Math.pow(tenths / 10.0, -exponent);
        }
        double roll = Math.max(0.0, Math.min(1.0 - 1e-12, uniform)) * total;
        for (int tenths = min; tenths <= max; tenths++) {
            roll -= Math.pow(tenths / 10.0, -exponent);
            if (roll < 0) {
                return tenths;
            }
        }
        return max;
    }



    /**
     * 対象アイテムが既に上限までエンチャントされているかどうかを判定する。
     */
    public boolean isFull(ItemStack item) {

        pruneRetiredEnchants(item);
        ItemMeta meta = item.getItemMeta();

        if (meta == null) {
            return false;
        }

        PersistentDataContainer pdc =
                meta.getPersistentDataContainer();

        return countRelevantAppliedEnchants(item, pdc) >= MAX_ENCHANTS;
    }

    /**
     * 対象アイテムに次の1個を付与するために必要な腐肉の数を返す。
     * 既に上限(5個)に達している場合は -1 を返す。
     */
    public int requiredFleshCount(ItemStack item) {

        if (isFull(item)) {
            return -1;
        }

        ItemMeta meta = item.getItemMeta();
        int current = 0;

        if (meta != null) {
            current = countRelevantAppliedEnchants(item, meta.getPersistentDataContainer());
        }

        return FLESH_COST[current];
    }

    /**
     * アイテムのエンチャントを(呪いも含めて)すべて削除し、
     * このシステムで管理している「付与済み記録」もクリアする。
     * 砥石使用時のリセット処理などで使う。
     */
    public void resetAllEnchants(ItemStack item) {
        // Vanilla
        for (Enchantment ench : new HashSet<>(item.getEnchantments().keySet())) {
            item.removeEnchantment(ench);
        }

        ItemMeta meta = item.getItemMeta();

        if (meta == null) {
            return;
        }

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        //Custom
        for (NamespacedKey key : customEnchants.keySet()) {
            pdc.remove(key);
        }
        for (EnchantDefinition definition : pool.getDefinitions()) {
            if (definition.getType() == EnchantDefinition.EnchantType.CUSTOM) {
                pdc.remove(definition.getKey());
            }
        }
        // 廃止分のレベル記録も消す（定義が無いため上のループでは消えない）
        for (NamespacedKey key : new HashSet<>(pdc.getKeys())) {
            if (RetiredEnchants.isRetiredKey(key)) {
                pdc.remove(key);
            }
        }
        // 厳選システム側の記録
        pdc.remove(appliedEnchantsKey);
        pdc.remove(percentFormatKey);

        item.setItemMeta(meta);

        // 特殊エンチャント行だけ消す（他プラグインの lore は残す）
        EnchantUtils.removeEnchantLore(item, pool.getDefinitions());
    }

    /**
     * 特殊エンチャントの lore 表示を、現在の付与状態（PDC）から作り直す。
     * 付与直後の表示に加え、既存アイテムの表示復旧（名前なし行・表示欠落）にも使う。
     * 付与自体（PDC）が残っていれば、持ったタイミング等で名前が戻る。
     */
    public void refreshEnchantLore(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return;
        }
        // 廃止分の記録を先に掃除する。残したままだと下の「復元できない記録」
        // ガードで lore が更新されず、廃止分の行も消えない。
        pruneRetiredEnchants(item);
        Map<EnchantDefinition, Integer> applied = new LinkedHashMap<>();
        for (EnchantDefinition definition : pool.getDefinitions()) {
            if (definition.getType() != EnchantDefinition.EnchantType.CUSTOM) {
                continue;
            }
            if (definition.isPercent()) {
                // 0.0%（旧Lv1・最大Lv2の移行値）も付与済みとして表示する
                Integer tenths = getAppliedPercentTenths(item, definition);
                if (tenths != null) {
                    applied.put(definition, tenths);
                }
            } else {
                int level = getAppliedLevel(item, definition);
                if (level >= 1) {
                    applied.put(definition, level);
                }
            }
        }
        // 付与記録があるのに一部でも定義から復元できない場合（定義が YAML から
        // 消えた・スキップされた・キー不一致等）は、既存の表示行を消さずに残す。
        // 行だけ消えて「付いているのに見えない」状態を防ぐ（2026-12-10 実機報告:
        // enchants.yml 差し替え後に fluid_heal の行が消えた）。
        ItemMeta metaForCheck = item.getItemMeta();
        if (metaForCheck != null) {
            int recordedCustom = countRecordedCustomEnchants(metaForCheck.getPersistentDataContainer());
            if (recordedCustom > applied.size()) {
                Bukkit.getLogger().warning("[EnchantTuner] 付与記録 " + recordedCustom
                        + " 件のうち " + applied.size() + " 件しか復元できないため、"
                        + "lore 表示は変更しません（定義の読み込みスキップ／キー不一致の可能性）");
                // ただし廃止分・改名分の旧表示名の行だけは消す（定義が無い以上、
                // 残しても復元されることはなく、表示だけが嘘になるため）。
                EnchantUtils.removeRetiredLoreLines(item);
                return;
            }
        }
        if (!applied.isEmpty()) {
            // 復旧したレベルを現在の定義キーへ移行し、次回以降は通常経路で読めるようにする。
            // パーセント型は旧レベル形式の既存アイテムをここで新形式へ移行する
            // （値を %×10 に書き換えて percent_format マーカーを付ける）。
            // 移行は lore 再生成（ログイン・手持ち・拾得・付与時）に自動で行われ、
            // 移行前でも SpecialWeapon 側が旧レベルとして換算して読むため壊れない。
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                PersistentDataContainer pdc = meta.getPersistentDataContainer();
                boolean changed = false;
                boolean percentFormat = pdc.has(percentFormatKey, PersistentDataType.BYTE);
                for (Map.Entry<EnchantDefinition, Integer> entry : applied.entrySet()) {
                    EnchantDefinition definition = entry.getKey();
                    if (definition.isPercent()) {
                        Integer raw = pdc.get(definition.getKey(), PersistentDataType.INTEGER);
                        if (!percentFormat || raw == null || raw != entry.getValue()) {
                            pdc.set(definition.getKey(), PersistentDataType.INTEGER, entry.getValue());
                            changed = true;
                        }
                        if (!percentFormat) {
                            pdc.set(percentFormatKey, PersistentDataType.BYTE, (byte) 1);
                            percentFormat = true;
                            changed = true;
                        }
                    } else if (!pdc.has(definition.getKey(), PersistentDataType.INTEGER)) {
                        pdc.set(definition.getKey(), PersistentDataType.INTEGER, entry.getValue());
                        changed = true;
                    }
                }
                if (changed) {
                    item.setItemMeta(meta);
                }
            }
        }
        EnchantUtils.refreshLore(item, applied, pool.getDefinitions());
    }

    /** 付与記録（applied_enchants）に定義IDと末尾が一致する項目があるか。名前空間の差異を許容する。 */
    private boolean hasBeenAppliedId(PersistentDataContainer pdc, String definitionId) {
        String applied = pdc.get(appliedEnchantsKey, PersistentDataType.STRING);
        if (applied == null || applied.isEmpty()) {
            return false;
        }
        for (String entry : applied.split(",")) {
            NamespacedKey key = NamespacedKey.fromString(entry.trim());
            if (key != null && key.getKey().equals(definitionId)) {
                return true;
            }
            if (entry.trim().equals(definitionId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * itemの持っているエンチャントをsplitで
     * 配列に変えてlengthで数えてるためreturn int
     */
    /**
     * 付与記録のうちカスタムエンチャント分（定義不明分を含む）の件数。
     * バニラ定義の記録は lore 表示の対象外なので数えない。
     */
    private int countRecordedCustomEnchants(PersistentDataContainer pdc) {
        String applied = pdc.get(appliedEnchantsKey, PersistentDataType.STRING);
        if (applied == null || applied.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (String entry : applied.split(",")) {
            String trimmed = entry.trim();
            NamespacedKey key = NamespacedKey.fromString(trimmed);
            String id = key != null ? key.getKey() : trimmed;
            if (RetiredEnchants.isRetiredAppliedEntry(trimmed)) {
                continue;
            }
            EnchantDefinition definition = pool.getDefinition(id);
            if (definition == null
                    || definition.getType() == EnchantDefinition.EnchantType.CUSTOM) {
                count++;
            }
        }
        return count;
    }

    private int countAppliedEnchants(PersistentDataContainer pdc) {

        String applied =
                pdc.get(
                        appliedEnchantsKey,
                        PersistentDataType.STRING
                );

        if (applied == null || applied.isEmpty()) {
            return 0;
        }
        return (int) Arrays.stream(applied.split(","))
                .map(String::trim)
                .filter(entry -> !entry.isEmpty()
                        && !RetiredEnchants.isRetiredAppliedEntry(entry))
                .count();
    }

    // return boolean
    private boolean hasBeenApplied(PersistentDataContainer pdc, NamespacedKey key) {
        String applied =
                pdc.get(
                        appliedEnchantsKey,
                        PersistentDataType.STRING
                );

        if (applied == null) {
            return false;
        }

        return List.of(applied.split(","))
                .contains(key.toString());
    }

    /**
     * 付与済みエンチャントとしてPDCに記録する。
     * item自体のItemMetaを更新して保存する。
     */
    public void markAsApplied(
            ItemStack item,
            EnchantDefinition enchantment,
            int level
    ) {

        if (RetiredEnchants.isRetired(enchantment.getId())) {
            return;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {
            return;
        }

        PersistentDataContainer pdc =
                meta.getPersistentDataContainer();

        if (enchantment.getType() == EnchantDefinition.EnchantType.CUSTOM) {
            if (enchantment.isPercent()) {
                // level 引数は %×10（0〜1000）。形式マーカーも併せて刻む
                pdc.set(enchantment.getKey(), PersistentDataType.INTEGER,
                        Math.max(0, Math.min(1000, level)));
                pdc.set(percentFormatKey, PersistentDataType.BYTE, (byte) 1);
            } else {
                pdc.set(enchantment.getKey(), PersistentDataType.INTEGER, level);
            }
        }

        String current =
                pdc.get(
                        appliedEnchantsKey,
                        PersistentDataType.STRING
                );

        String key =
                enchantment.getKey().toString();

        if (current == null || current.isEmpty()) {

            current = key;

        } else if (!List.of(
                current.split(",")
        ).contains(key)) {

            current += "," + key;
        }

        pdc.set(
                appliedEnchantsKey,
                PersistentDataType.STRING,
                current
        );

        item.setItemMeta(meta);
    }

    /**
     * クラフトマトリクス上の素材を消費する。
     * - 対象装備(ツール等)は1個消費する(=無くなる。新しいアイテムとして返すため)
     * - 腐肉は requiredFlesh 個ぶんだけ、複数スタックにまたがっていても消費する
     * 結果スロット(index 0)には触れない。
     */
    public void consumeIngredients(Inventory inv, int requiredFlesh,int cost_slot) {
        int remaining = requiredFlesh;
        ItemStack cost = inv.getItem(cost_slot);

        if (cost.getType() == Material.ROTTEN_FLESH) {
            if (remaining <= 0) {
                return;
            }

            int take = Math.min(remaining, cost.getAmount());
            cost.setAmount(cost.getAmount() - take);
        }
    }
}
