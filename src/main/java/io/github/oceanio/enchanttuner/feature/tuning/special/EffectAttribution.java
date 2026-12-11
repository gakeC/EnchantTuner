package io.github.oceanio.enchanttuner.feature.tuning.special;

// ===== 特殊武器エンチャント（2026-12-10追加） =====

import io.github.oceanio.enchanttuner.feature.tuning.TuningFeature;
import io.github.oceanio.enchanttuner.feature.tuning.TuningService;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「誰が付けた効果か」を EnchantTuner 内で追跡する帰属レジストリ。
 *
 * バニラの PotionEffect は付与者を保持しないため、剣エンチャント
 * （増幅刃／浸透／相乗り／共鳴打／追い風）の「自分／他人」判定はこのレジストリで行う。
 *
 * 帰属を記録できる経路（これ以外は「付与者不明」として扱う）：
 * - EnchantTuner の弓エンチャント（EffectArrowService）が付与した効果
 * - プレイヤーが投げたスプラッシュポーション（PotionSplashEvent で投擲者を特定）
 * - プレイヤー由来の残留ポーション雲（AreaEffectCloudApplyEvent で source を特定）
 * - 他プラグインが公開API {@link #recordApplication(LivingEntity, PotionEffectType, Player, int, int)} を呼んで付与した効果
 *
 * 「不明」の効果は、他人効果アップ系（相乗り／共鳴打／追い風）では「他人側」として扱い、
 * 自分効果アップ系（増幅刃／浸透）では対象にしない（仕様上の近似。設計ドキュメント参照）。
 *
 * 併せて、浸透（自分の効果が浄化されにくい）と追い風（付けた効果が切れにくい）の
 * 「解除抵抗」を EntityPotionEffectEvent で実装する。抵抗できるのは観測可能な解除
 * （牛乳 MILK／プラグイン PLUGIN／コマンド COMMAND による除去）のみで、
 * 自然消滅（EXPIRATION）は対象外。各効果につき抵抗は1回まで。
 */
public final class EffectAttribution implements Listener {

    /** 追跡中の効果1件ぶんの情報。 */
    public static final class TrackedEffect {
        private final UUID applier; // null = 付与者不明
        private final int baseAmplifier;
        private final int baseDurationTicks;
        private boolean pierceResistReady;
        private boolean sustainResistReady;

        private TrackedEffect(UUID applier, int baseAmplifier, int baseDurationTicks, boolean pierce) {
            this.applier = applier;
            this.baseAmplifier = baseAmplifier;
            this.baseDurationTicks = baseDurationTicks;
            this.pierceResistReady = pierce;
        }

        public UUID getApplier() {
            return applier;
        }

        public int getBaseAmplifier() {
            return baseAmplifier;
        }

        public int getBaseDurationTicks() {
            return baseDurationTicks;
        }
    }

    private static final Map<UUID, Map<PotionEffectType, TrackedEffect>> REGISTRY = new ConcurrentHashMap<>();

    // ===== 記録・参照（公開API） =====

    /**
     * 効果の付与を記録する。他プラグイン（SpecialWeapon のスキル等）が
     * EnchantTuner の剣エンチャントと正しく連携したい場合に呼ぶ想定の公開API。
     * pierce（浸透）判定は、付与時点での付与者のインベントリ内「浸透」付き剣の有無で行う。
     */
    public static void recordApplication(LivingEntity target, PotionEffectType type, Player applier,
                                         int amplifier, int durationTicks) {
        record(target, type, applier == null ? null : applier.getUniqueId(),
                amplifier, durationTicks, applier != null && hasPierce(applier));
    }

    /** UUID 指定版（矢の命中時など、付与者プレイヤーがオフラインでも記録できる）。 */
    public static void record(LivingEntity target, PotionEffectType type, UUID applier,
                              int amplifier, int durationTicks, boolean pierce) {
        REGISTRY.computeIfAbsent(target.getUniqueId(), key -> new ConcurrentHashMap<>())
                .put(type, new TrackedEffect(applier, amplifier, Math.max(1, durationTicks), pierce));
    }

    /**
     * 追跡情報を取得する。対象にその効果がもう付いていない場合は記録を掃除して null を返す。
     */
    public static TrackedEffect getEntry(LivingEntity target, PotionEffectType type) {
        Map<PotionEffectType, TrackedEffect> byType = REGISTRY.get(target.getUniqueId());
        if (byType == null) return null;
        TrackedEffect entry = byType.get(type);
        if (entry == null) return null;
        if (target.getPotionEffect(type) == null) {
            byType.remove(type);
            return null;
        }
        return entry;
    }

    /** 追い風用：追跡情報が無ければ新規作成し、解除抵抗フラグを立てる。 */
    static void markSustained(LivingEntity target, PotionEffect current) {
        Map<PotionEffectType, TrackedEffect> byType =
                REGISTRY.computeIfAbsent(target.getUniqueId(), key -> new ConcurrentHashMap<>());
        TrackedEffect entry = byType.get(current.getType());
        if (entry == null) {
            entry = new TrackedEffect(null, current.getAmplifier(), current.getDuration(), false);
            byType.put(current.getType(), entry);
        }
        entry.sustainResistReady = true;
    }

    /** 付与者（プレイヤー）が「浸透」付きの剣をインベントリに持っているか。 */
    public static boolean hasPierce(Player applier) {
        TuningService service = TuningFeature.getService();
        if (service == null) return false;
        for (ItemStack item : applier.getInventory().getContents()) {
            if (item != null && service.getEnchantLevel(item, "penetration") >= 1) return true;
        }
        return false;
    }

    // ===== 帰属の自動記録（観測可能な経路） =====

    @EventHandler
    public void onPotionSplash(PotionSplashEvent event) {
        if (!(event.getPotion().getShooter() instanceof Player player)) return;
        boolean pierce = hasPierce(player);
        for (LivingEntity entity : event.getAffectedEntities()) {
            double intensity = event.getIntensity(entity);
            if (intensity <= 0) continue;
            for (PotionEffect effect : event.getPotion().getEffects()) {
                record(entity, effect.getType(), player.getUniqueId(),
                        effect.getAmplifier(),
                        (int) Math.max(1, effect.getDuration() * intensity),
                        pierce);
            }
        }
    }

    @EventHandler
    public void onCloudApply(AreaEffectCloudApplyEvent event) {
        AreaEffectCloud cloud = event.getEntity();
        if (!(cloud.getSource() instanceof Player player)) return;
        boolean pierce = hasPierce(player);
        for (LivingEntity entity : event.getAffectedEntities()) {
            for (PotionEffect effect : cloud.getCustomEffects()) {
                record(entity, effect.getType(), player.getUniqueId(),
                        effect.getAmplifier(), effect.getDuration(), pierce);
            }
        }
    }

    // ===== 解除抵抗（浸透／追い風）と記録の掃除 =====

    @EventHandler
    public void onEffectChange(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        EntityPotionEffectEvent.Action action = event.getAction();
        if (action != EntityPotionEffectEvent.Action.REMOVED
                && action != EntityPotionEffectEvent.Action.CLEARED) return;

        Map<PotionEffectType, TrackedEffect> byType = REGISTRY.get(entity.getUniqueId());
        if (byType == null) return;

        EntityPotionEffectEvent.Cause cause = event.getCause();
        boolean cleanseLike = cause == EntityPotionEffectEvent.Cause.MILK
                || cause == EntityPotionEffectEvent.Cause.PLUGIN
                || cause == EntityPotionEffectEvent.Cause.COMMAND;

        PotionEffectType type = event.getModifiedType();
        if (type == null) {
            // CLEARED（全解除）の場合、抵抗できる記録が1つでもあれば解除自体を1回だけ止める
            if (cleanseLike) {
                for (TrackedEffect entry : byType.values()) {
                    if (tryResist(entry)) {
                        event.setCancelled(true);
                        return;
                    }
                }
            }
            REGISTRY.remove(entity.getUniqueId());
            return;
        }

        TrackedEffect entry = byType.get(type);
        if (entry == null) return;
        if (cleanseLike && tryResist(entry)) {
            event.setCancelled(true);
            return;
        }
        byType.remove(type);
    }

    private boolean tryResist(TrackedEffect entry) {
        if (entry.pierceResistReady) {
            entry.pierceResistReady = false;
            return true;
        }
        if (entry.sustainResistReady) {
            entry.sustainResistReady = false;
            return true;
        }
        return false;
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        REGISTRY.remove(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        REGISTRY.remove(event.getPlayer().getUniqueId());
    }
}
