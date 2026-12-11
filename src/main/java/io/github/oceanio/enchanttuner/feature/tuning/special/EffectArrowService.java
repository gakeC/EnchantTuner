package io.github.oceanio.enchanttuner.feature.tuning.special;

// ===== 特殊武器エンチャント（2026-12-10追加） =====

import io.github.oceanio.enchanttuner.feature.tuning.EffectDefinition;
import io.github.oceanio.enchanttuner.feature.tuning.EnchantDefinition;
import io.github.oceanio.enchanttuner.feature.tuning.TuningService;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 弓エンチャントの実処理（発射時スナップショット方式）。
 *
 * 発射時（EntityShootBowEvent）に弓のエンチャントLvを読み取り、
 * 付与する効果リスト・拡散/伝播/標的の情報を矢の PDC にシリアライズして保持する。
 * 命中時（EntityDamageByEntityEvent）は矢の PDC から復元して適用するため、
 * 着弾までに持ち替えても発射時点の弓の内容が正しく反映される。
 *
 * - 効果付与（effect_arrow）：プール（YAML args.types）から、Lvに応じた種類数・増幅で効果を載せる
 * - 持続延長（extend_applied）：持続を +50%/Lv
 * - 二重付与（dual_effect）：載せる効果の種類 +1
 * - 拡散（spread_effect）：命中点の半径（既定3）内の他個体にも同じ効果
 * - 伝播（chain_effect）：最も近い別個体1体（半径はYAML、既定6）にも同じ効果
 * - 標的（mark_target）：発光を付け、持続中は全ダメージにボーナス（既定+25%）。
 *   標的を付けた命中そのものにはボーナスを適用しない。
 *
 * 付与した効果はすべて EffectAttribution に記録され、剣エンチャントの
 * 「自分／他人」判定と連携する。
 */
public final class EffectArrowService implements Listener {

    private record Snapshot(UUID shooter, List<PotionEffect> effects,
                            int spreadLevel, double spreadRadius,
                            int chainLevel, double chainRadius,
                            int markDurationTicks, int markBonusPercent) {
    }

    private record Mark(long expiresAtMillis, int bonusPercent) {
    }

    private final JavaPlugin plugin;
    private final TuningService service;
    private final NamespacedKey dataKey;
    private final Map<UUID, Mark> marks = new ConcurrentHashMap<>();

    public EffectArrowService(JavaPlugin plugin, TuningService service) {
        this.plugin = plugin;
        this.service = service;
        this.dataKey = new NamespacedKey(plugin, "effect_arrow_data");
    }

    // ===== 発射時：スナップショットを矢に保存 =====

    @EventHandler
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        ItemStack bow = event.getBow();
        if (bow == null) return;
        if (!(event.getProjectile() instanceof Projectile projectile)) return;

        int grant = service.getEnchantLevel(bow, "effect_grant");
        int mark = service.getEnchantLevel(bow, "mark");
        if (grant < 1 && mark < 1) return;

        List<PotionEffect> effects = new ArrayList<>();
        if (grant >= 1) {
            effects = buildEffects(bow, grant);
        }

        int spread = service.getEnchantLevel(bow, "spread");
        int chain = service.getEnchantLevel(bow, "chain");
        double spreadRadius = effectArgDouble("spread", "spread_effect", "radius", 3.0);
        double chainRadius = effectArgDouble("chain", "chain_effect", "radius", 6.0);
        int markDuration = effectArgInt("mark", "mark_target", "duration-seconds", 5) * 20;
        int markBonus = effectArgInt("mark", "mark_target", "damage-bonus-percent", 25);

        Snapshot snapshot = new Snapshot(player.getUniqueId(), effects,
                spread, spreadRadius, chain, chainRadius,
                mark > 0 ? markDuration : 0, markBonus);
        projectile.getPersistentDataContainer().set(dataKey, PersistentDataType.STRING, serialize(snapshot));
    }

    private List<PotionEffect> buildEffects(ItemStack bow, int grantLevel) {
        EnchantDefinition definition = service.getDefinition("effect_grant");
        if (definition == null) return List.of();
        Map<String, Object> args = Map.of();
        for (EffectDefinition effect : definition.getEffects()) {
            if (effect.id().equals("effect_arrow")) {
                args = effect.args();
                break;
            }
        }

        List<String> types = splitCsv(stringArg(args, "types", "SLOWNESS,POISON,WEAKNESS"));
        int[] typesPerLevel = parseIntList(stringArg(args, "types-per-level", "1,1,2"), new int[]{1, 1, 2});
        int[] ampPerLevel = parseIntList(stringArg(args, "amplifier-per-level", "0,1,1"), new int[]{0, 1, 1});
        int index = Math.min(grantLevel, 3) - 1;

        int count = typesPerLevel[index];
        if (service.getEnchantLevel(bow, "dual") >= 1) count++;
        count = Math.min(count, types.size());

        int extend = service.getEnchantLevel(bow, "duration_extend");
        int extendPercent = effectArgInt("duration_extend", "extend_applied", "percent-per-level", 50);
        int durationTicks = (int) (integerArg(args, "duration-seconds", 6) * 20
                * (1.0 + extendPercent * extend / 100.0));
        int amplifier = ampPerLevel[index];

        List<PotionEffect> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            PotionEffectType type = resolveType(types.get(i));
            if (type != null) {
                result.add(new PotionEffect(type, Math.max(1, durationTicks), amplifier));
            }
        }
        return result;
    }

    // ===== 命中時：スナップショットを適用 =====

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Projectile projectile)) return;
        String raw = projectile.getPersistentDataContainer().get(dataKey, PersistentDataType.STRING);
        if (raw == null) return;
        if (!(event.getEntity() instanceof LivingEntity victim)) return;

        Snapshot snapshot = deserialize(raw);
        if (snapshot == null) return;

        Player shooter = Bukkit.getPlayer(snapshot.shooter());
        boolean pierce = shooter != null && EffectAttribution.hasPierce(shooter);

        applyEffects(victim, snapshot, pierce);

        if (snapshot.spreadLevel() > 0 && !snapshot.effects().isEmpty()) {
            double r = snapshot.spreadRadius();
            for (Entity nearby : victim.getNearbyEntities(r, r, r)) {
                if (nearby instanceof LivingEntity other && other != victim
                        && !other.getUniqueId().equals(snapshot.shooter())
                        && other.getLocation().distanceSquared(victim.getLocation()) <= r * r) {
                    applyEffects(other, snapshot, pierce);
                }
            }
        }

        if (snapshot.chainLevel() > 0 && !snapshot.effects().isEmpty()) {
            double r = snapshot.chainRadius();
            LivingEntity nearest = null;
            double nearestSq = r * r;
            for (Entity nearby : victim.getNearbyEntities(r, r, r)) {
                if (nearby instanceof LivingEntity other && other != victim
                        && !other.getUniqueId().equals(snapshot.shooter())) {
                    double sq = other.getLocation().distanceSquared(victim.getLocation());
                    if (sq < nearestSq) {
                        nearestSq = sq;
                        nearest = other;
                    }
                }
            }
            if (nearest != null) applyEffects(nearest, snapshot, pierce);
        }

        if (snapshot.markDurationTicks() > 0) {
            victim.addPotionEffect(new PotionEffect(
                    PotionEffectType.GLOWING, snapshot.markDurationTicks(), 0));
            marks.put(victim.getUniqueId(),
                    new Mark(System.currentTimeMillis() + snapshot.markDurationTicks() * 50L,
                            snapshot.markBonusPercent()));
            EffectAttribution.record(victim, PotionEffectType.GLOWING, snapshot.shooter(),
                    0, snapshot.markDurationTicks(), pierce);
        }
    }

    private void applyEffects(LivingEntity target, Snapshot snapshot, boolean pierce) {
        for (PotionEffect effect : snapshot.effects()) {
            target.addPotionEffect(effect);
            EffectAttribution.record(target, effect.getType(), snapshot.shooter(),
                    effect.getAmplifier(), effect.getDuration(), pierce);
        }
    }

    /** 標的（mark_target）の被ダメージボーナス。 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent event) {
        Mark mark = marks.get(event.getEntity().getUniqueId());
        if (mark == null) return;
        if (System.currentTimeMillis() > mark.expiresAtMillis()) {
            marks.remove(event.getEntity().getUniqueId());
            return;
        }
        event.setDamage(event.getDamage() * (1.0 + mark.bonusPercent() / 100.0));
    }

    // ===== シリアライズ =====
    // 形式: v1|<shooter>|<spread>|<spreadRadius>|<chain>|<chainRadius>|<markDur>|<markBonus>|<NAME:amp:dur,...>

    private String serialize(Snapshot snapshot) {
        StringBuilder sb = new StringBuilder("v1|");
        sb.append(snapshot.shooter()).append('|')
                .append(snapshot.spreadLevel()).append('|')
                .append(snapshot.spreadRadius()).append('|')
                .append(snapshot.chainLevel()).append('|')
                .append(snapshot.chainRadius()).append('|')
                .append(snapshot.markDurationTicks()).append('|')
                .append(snapshot.markBonusPercent()).append('|');
        List<String> parts = new ArrayList<>();
        for (PotionEffect effect : snapshot.effects()) {
            parts.add(effect.getType().getKey().getKey().toUpperCase()
                    + ":" + effect.getAmplifier() + ":" + effect.getDuration());
        }
        sb.append(String.join(",", parts));
        return sb.toString();
    }

    private Snapshot deserialize(String raw) {
        try {
            String[] fields = raw.split("\\|", -1);
            if (fields.length != 9 || !fields[0].equals("v1")) return null;
            List<PotionEffect> effects = new ArrayList<>();
            if (!fields[8].isEmpty()) {
                for (String part : fields[8].split(",")) {
                    String[] kv = part.split(":");
                    PotionEffectType type = resolveType(kv[0]);
                    if (type != null) {
                        effects.add(new PotionEffect(type,
                                Integer.parseInt(kv[2]), Integer.parseInt(kv[1])));
                    }
                }
            }
            return new Snapshot(
                    UUID.fromString(fields[1]), effects,
                    Integer.parseInt(fields[2]), Double.parseDouble(fields[3]),
                    Integer.parseInt(fields[4]), Double.parseDouble(fields[5]),
                    Integer.parseInt(fields[6]), Integer.parseInt(fields[7]));
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Failed to parse effect arrow snapshot: " + raw);
            return null;
        }
    }

    // ===== 定義args参照ヘルパー =====

    private Map<String, Object> effectArgs(String enchantId, String effectId) {
        EnchantDefinition definition = service.getDefinition(enchantId);
        if (definition == null) return Map.of();
        for (EffectDefinition effect : definition.getEffects()) {
            if (effect.id().equals(effectId)) return effect.args();
        }
        return Map.of();
    }

    private int effectArgInt(String enchantId, String effectId, String key, int fallback) {
        return integerArg(effectArgs(enchantId, effectId), key, fallback);
    }

    private double effectArgDouble(String enchantId, String effectId, String key, double fallback) {
        Object value = effectArgs(enchantId, effectId).get(key);
        if (value instanceof Number number) return number.doubleValue();
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    private static int integerArg(Map<String, Object> args, String key, int fallback) {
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

    private static String stringArg(Map<String, Object> args, String key, String fallback) {
        Object value = args.get(key);
        return value == null ? fallback : String.valueOf(value);
    }

    private static List<String> splitCsv(String csv) {
        List<String> result = new ArrayList<>();
        for (String part : csv.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) result.add(trimmed.toUpperCase());
        }
        return result;
    }

    private static int[] parseIntList(String csv, int[] fallback) {
        List<String> parts = splitCsv(csv);
        if (parts.isEmpty()) return fallback;
        int[] result = new int[parts.size()];
        for (int i = 0; i < parts.size(); i++) {
            try {
                result[i] = Integer.parseInt(parts.get(i));
            } catch (NumberFormatException exception) {
                return fallback;
            }
        }
        return result;
    }

    private static PotionEffectType resolveType(String name) {
        PotionEffectType byKey = PotionEffectType.getByKey(NamespacedKey.minecraft(name.toLowerCase()));
        if (byKey != null) return byKey;
        @SuppressWarnings("deprecation")
        PotionEffectType byName = PotionEffectType.getByName(name);
        return byName;
    }
}
