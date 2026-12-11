package io.github.oceanio.enchanttuner.feature.tuning;

import io.github.oceanio.enchanttuner.core.Feature;
import io.github.oceanio.enchanttuner.core.YamlManager;
import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.CustomEnchant;
import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.delicate.DelicateListener; // <== リポジトリ修復(dea9f48): 宣言パッケージと食い違っていた参照を修正
import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.durability.DurabilityService; // <== リポジトリ修復(dea9f48): 宣言パッケージと食い違っていた参照を修正
// ===== 特殊武器エンチャント（2026-12-10追加） =====
// 2026-12-11: 効果軸17種を廃止し、チェーン系＋杖CT系のみ残した。
// 効果軸のハンドラ（剣・弓・守護）と帰属レジストリ／弓サービスは削除済み。
import io.github.oceanio.enchanttuner.feature.tuning.special.RenkeiHookHandler; // チェーン系エンチャント（2026-12-10追加、2026-12-11に連携から改名）
import io.github.oceanio.enchanttuner.feature.tuning.special.StaffHookHandler;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public class TuningFeature implements Feature {
    // ===== 確定のエンチャントストーン対応（2026-12-10追加） =====
    // EnchantStoneFeature から TuningService を参照するための静的アクセサ。
    // FeatureManager の有効化順に依存しないよう、利用側は都度 getService() で取得すること。
    private static TuningService serviceInstance;

    public static TuningService getService() {
        return serviceInstance;
    }
    // ===== 確定のエンチャントストーン対応ここまで =====

    private  TuningService service;
    private TuningListener listener;
    private EffectDispatcher effectDispatcher;
    private EnchantLoreRefreshListener loreRefreshListener;

    //Enchant
    private DelicateListener delicate;
    private DurabilityService durability;

    // ===== 特殊武器エンチャント（2026-12-10追加） =====
    private YamlManager targets;

    //Yaml
    private YamlManager enchantPool;
    private YamlManager enchants;
    private YamlManager banEnchant;



    @Override
    public String getName() {
        return "Tuning";
    }

    @Override
    public void enable(JavaPlugin plugin) {
        //pdc
        TuningKeys.init(plugin);
        //yaml
        this.enchantPool = new YamlManager(plugin, "EnchantPool");
        this.enchants = new YamlManager(plugin, "enchants");
        // EnchantPool の生成は effectHandlers 登録後（下記）に行う。
        // サーバー側YAMLの effects が現行ハンドラIDと一致するか判定に使うため。

        //==+==Enchant Register==+==
        this.delicate = new DelicateListener();
        this.durability = new DurabilityService();
        Map<NamespacedKey, CustomEnchant> customEnchants = Map.ofEntries(
                Map.entry(new NamespacedKey(plugin, "delicate"), delicate),
                Map.entry(new NamespacedKey(plugin, "durability"), durability)
        );
        // ===== 特殊武器エンチャント（2026-12-10追加）: ハンドラ登録 =====
        // 2026-12-11: 効果軸17種の廃止に伴い、効果軸の効果ID
        // （knockback_bonus／inflict_*／extend_*／resonate_others／sustain_others／
        //  effect_arrow／spread_effect／chain_effect／dual_effect／mark_target／
        //  skill_power／heal_power／guard_aura／resonance／skill_inflict_amplify）は
        // 登録しない。サーバー側YAMLに廃止定義が残っていても RetiredEnchants で
        // 読み込み自体を弾くため、候補にも dispatch にも出てこない。
        StaffHookHandler staffHookHandler = new StaffHookHandler();
        RenkeiHookHandler chainHookHandler = new RenkeiHookHandler(); // チェーン系エンチャント（2026-12-10追加、2026-12-11に連携から改名）
        Map<String, CustomEnchant> effectHandlers = Map.ofEntries(
                Map.entry("delicate_unripe_block", delicate),
                Map.entry("durability_bonus", durability),
                // チェーン系（剣・弓・杖。メタデータ＋PDCのみ。チェーンへの反映は
                // SpecialWeapon 側が PDC を読んで実装。旧 renkei_* 効果IDは廃止し、
                // 古いサーバー側YAMLの effects は同梱定義へフォールバックする）
                Map.entry("chain_gain", chainHookHandler),
                Map.entry("chain_decay", chainHookHandler),
                Map.entry("chain_hit_gain", chainHookHandler),
                Map.entry("chain_just_guard", chainHookHandler),
                Map.entry("chain_counter", chainHookHandler),
                Map.entry("chain_release", chainHookHandler),
                // 杖CT系（詠唱短縮／還流。メタデータ＋PDCのみ。性能反映は SpecialWeapon 側が PDC を読んで実装）
                Map.entry("cooldown_reduce", staffHookHandler),
                Map.entry("cooldown_refund", staffHookHandler)
        );
        //enchantPool（ハンドラID集合を渡し、古いサーバー側 effects の上書きを防ぐ）
        EnchantPool pool = new EnchantPool(this.enchants, this.enchantPool, plugin,
                effectHandlers.keySet());

        // 未知の effect ID（YAML だけ先に更新され jar が旧版、等の組み合わせ）で
        // プラグイン全体を落とさない。該当エンチャントは候補から自動で外れ
        // （TuningService の候補フィルタ）、dispatch も null 安全なため、
        // 警告を出して継続する（2026-12-10：GUIが開けなくなる事故への対応）。
        for (EnchantDefinition definition : pool.getDefinitions()) {
            // effects が空のカスタム定義は候補フィルタを通らず、静かに候補から消える。
            // サーバー側 YAML の不完全な定義で起きるため、起動時に警告する。
            if (definition.getType() == EnchantDefinition.EnchantType.CUSTOM
                    && definition.getEffects().isEmpty()
                    && !customEnchants.containsKey(definition.getKey())) {
                plugin.getLogger().warning("Enchant '" + definition.getId()
                        + "' has no effects — このエンチャントは候補に出ません"
                        + "（サーバー側 enchants.yml の定義が不完全な可能性があります）");
            }
            for (EffectDefinition effect : definition.getEffects()) {
                if (!effectHandlers.containsKey(effect.id())) {
                    plugin.getLogger().warning("Unknown effect id '" + effect.id()
                            + "' in enchant '" + definition.getId()
                            + "' — このエンチャントは無効化されます（jar が YAML より古い可能性があります）");
                }
            }
        }

        // ===== 特殊武器エンチャント（2026-12-10追加）: 杖カテゴリの対象素材（targets.yml） =====
        this.targets = new YamlManager(plugin, "targets");
        Set<Material> staffMaterials = EnumSet.noneOf(Material.class);
        for (String name : this.targets.getConfig().getStringList("staff-materials")) {
            try {
                staffMaterials.add(Material.valueOf(name.trim().toUpperCase()));
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Unknown material in targets.yml staff-materials: " + name);
            }
        }
        TargetMatcher.setStaffMaterials(staffMaterials);

        //service
        this.service = new TuningService(pool,plugin, customEnchants, effectHandlers);
        serviceInstance = this.service; // 確定のエンチャントストーン対応（2026-12-10追加）
        this.listener = new TuningListener(plugin, service, customEnchants, effectHandlers);
        this.effectDispatcher = new EffectDispatcher(service);

        //register
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        plugin.getServer().getPluginManager().registerEvents(effectDispatcher, plugin);
        // 特殊エンチャント lore 表示の復旧（ログイン・持ったとき・拾ったとき）
        this.loreRefreshListener = new EnchantLoreRefreshListener(service);
        plugin.getServer().getPluginManager().registerEvents(loreRefreshListener, plugin);
        // 2026-12-11: 守護（guard_aura）廃止に伴い、帰属レジストリ／弓サービス／
        // 定期tick（PASSIVE_TICK 発火）は削除した。
    }

    @Override
    public void disable() {
        serviceInstance = null; // 確定のエンチャントストーン対応（2026-12-10追加）
        if (listener != null) {
            HandlerList.unregisterAll(listener);
        }
        if (effectDispatcher != null) {
            HandlerList.unregisterAll(effectDispatcher);
        }
        if (loreRefreshListener != null) {
            HandlerList.unregisterAll(loreRefreshListener);
        }
    }
}
