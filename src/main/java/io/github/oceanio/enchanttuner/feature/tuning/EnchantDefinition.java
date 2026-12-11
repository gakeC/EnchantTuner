package io.github.oceanio.enchanttuner.feature.tuning;

import org.bukkit.NamespacedKey;

import java.util.List;

public class EnchantDefinition {
    public enum EnchantType {
        VANILLA,
        CUSTOM
    }

    private final String id;
    private final EnchantType type;
    private final NamespacedKey key;
    private final boolean enabled;
    private final int maxLevel;
    private final List<String> targets;
    private final List<NamespacedKey> conflicts;
    private final String displayName;
    private final List<EffectDefinition> effects;
    /**
     * パーセント型（チェーン系15種）かどうか。true の場合、PDC の INTEGER 値は
     * レベルではなくパーセントの10倍（123 = 12.3%、1000 = 100.0%）を表し、
     * maxLevel は旧レベル形式からの移行換算にだけ使う。
     */
    private final boolean percent;

    public EnchantDefinition(String id, EnchantType type, NamespacedKey key, boolean enabled, int maxLevel, List<String> targets, List<NamespacedKey> conflicts, String displayName, List<EffectDefinition> effects, boolean percent) {
        this.id = id;
        this.type = type;
        this.key = key;
        this.enabled = enabled;
        this.maxLevel = maxLevel;
        this.targets = List.copyOf(targets);
        this.conflicts = List.copyOf(conflicts);
        this.displayName = displayName;
        this.effects = List.copyOf(effects);
        this.percent = percent;
    }

    public String getId() {
        return id;
    }

    public EnchantType getType() {
        return type;
    }

    public NamespacedKey getKey() {
        return key;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getMaxLevel() {
        return maxLevel;
    }

    public List<String> getTargets() {
        return targets;
    }

    public List<NamespacedKey> getConflicts() {
        return conflicts;
    }

    public String getDisplayName() {
        return displayName;
    }

    public List<EffectDefinition> getEffects() {
        return effects;
    }

    /** パーセント型（値 = パーセント×10、lore は「名前 12.3%」）かどうか。 */
    public boolean isPercent() {
        return percent;
    }
}
