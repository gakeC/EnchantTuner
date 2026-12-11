package io.github.oceanio.enchanttuner.feature.tuning.Enchant.customEnchant;


import io.github.oceanio.enchanttuner.feature.tuning.EnchantDefinition;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class EnchantUtils {

    /**
     * 特殊エンチャント行の色。バニラエンチャント行（灰色）と見分けが付き、
     * lore 再生成時に「どの行が特殊エンチャント行か」を判定できるよう
     * 専用色（薄紫）を使う。確定ストーンGUIの候補名と同じ色。
     */
    public static final NamedTextColor ENCHANT_LORE_COLOR = NamedTextColor.LIGHT_PURPLE;

    /** 旧形式（灰色・表示名なし含む）の特殊エンチャント行の末尾パターン。 */
    private static final Pattern LEGACY_LINE_PATTERN =
            Pattern.compile("^.*\\s(I|II|III|IV|V|VI|VII|VIII|IX|X)$");

    private EnchantUtils() {
    }

    public static String toRoman(int number) {
        int[] values = {
                1000, 900, 500, 400,
                100, 90, 50, 40,
                10, 9, 5, 4, 1
        };

        String[] symbols = {
                "M", "CM", "D", "CD",
                "C", "XC", "L", "XL",
                "X", "IX", "V", "IV", "I"
        };

        StringBuilder result = new StringBuilder();

        for (int i = 0; i < values.length; i++) {
            while (number >= values[i]) {
                number -= values[i];
                result.append(symbols[i]);
            }
        }

        return result.toString();
    }

    /**
     * 表示名。サーバー側 enchants.yml に display-name が無い定義でも
     * 「 II」のような名前なし行にならないよう、空なら定義IDにフォールバックする。
     */
    public static String displayNameOf(EnchantDefinition definition) {
        String name = definition.getDisplayName();
        if (name != null && !name.isBlank()) {
            return name;
        }
        return definition.getId();
    }

    /** 特殊エンチャント1件分の lore 行。 */
    public static Component loreLine(EnchantDefinition definition, int level) {
        return Component.text(displayNameOf(definition) + " " + toRoman(level))
                .color(ENCHANT_LORE_COLOR)
                .decoration(TextDecoration.ITALIC, false);
    }

    /**
     * lore 行が特殊エンチャント行かどうか。
     * 新形式（薄紫）に加え、旧形式（灰色で「名前 ローマ数字」、
     * 表示名が空だった「 II」等）も既知の定義名・IDと照合して拾う。
     * 他プラグインの灰色 lore（特殊武器の素材行など）は消さない。
     */
    public static boolean isEnchantLoreLine(Component component,
                                             Collection<EnchantDefinition> definitions) {
        if (ENCHANT_LORE_COLOR.equals(component.color())) {
            return true;
        }
        if (!NamedTextColor.GRAY.equals(component.color())) {
            return false;
        }
        String text = PlainTextComponentSerializer.plainText().serialize(component).trim();
        if (!LEGACY_LINE_PATTERN.matcher(text).matches()) {
            return false;
        }
        String namePart = text.substring(0, text.lastIndexOf(' ')).trim();
        if (namePart.isEmpty()) {
            // 表示名が空のまま付与された旧行（例:「II」）
            return true;
        }
        for (EnchantDefinition definition : definitions) {
            if (namePart.equals(definition.getDisplayName())
                    || namePart.equals(definition.getId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * lore 再生成で消してよい特殊エンチャント行かどうか。
     * 現在読み込めている定義（表示名・ID）に帰属できる行と、
     * 表示名が空だった旧行（「II」等）だけを対象にする。
     * 定義が読み込めていないエンチャントの行は、復元できないので残す。
     */
    private static boolean isRefreshableEnchantLine(Component component,
                                                    Collection<EnchantDefinition> definitions) {
        boolean lightPurple = ENCHANT_LORE_COLOR.equals(component.color());
        if (!lightPurple && !NamedTextColor.GRAY.equals(component.color())) {
            return false;
        }
        String text = PlainTextComponentSerializer.plainText().serialize(component).trim();
        if (!LEGACY_LINE_PATTERN.matcher(text).matches()) {
            return false;
        }
        String namePart = text.substring(0, text.lastIndexOf(' ')).trim();
        if (namePart.isEmpty()) {
            return true;
        }
        for (EnchantDefinition definition : definitions) {
            if (namePart.equals(definition.getDisplayName())
                    || namePart.equals(definition.getId())) {
                return true;
            }
        }
        return false;
    }

    /** 特殊エンチャント行だけを lore から取り除く（他の lore は残す）。 */
    public static void removeEnchantLore(ItemStack item,
                                         Collection<EnchantDefinition> definitions) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;

        List<Component> lore = meta.lore();
        if (lore == null) {
            return;
        }
        lore.removeIf(component -> isEnchantLoreLine(component, definitions));
        meta.lore(lore.isEmpty() ? null : lore);
        item.setItemMeta(meta);
    }

    /**
     * 特殊エンチャント行を現在の付与状態（PDC）から作り直す。
     * 既存の特殊エンチャント行を消してから lore 先頭に並べ直すので、
     * 名前なし行や消えた表示も、持ったタイミング等で復旧する。
     *
     * @param applied 付与済み特殊エンチャント（定義 → レベル）。表示順はこの順。
     */
    public static void refreshLore(ItemStack item,
                                   Map<EnchantDefinition, Integer> applied,
                                   Collection<EnchantDefinition> definitions) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;

        List<Component> lore = meta.lore();
        if (lore == null) {
            lore = new ArrayList<>();
        }
        // 定義が読み込めていない（YAML 差し替え・定義スキップ等）エンチャントの行は
        // 復元できないため、消さずに残す。薄紫行を無条件に消すと、
        // 「付いているのに表示だけ消える」状態になる（2026-12-10 実機報告）。
        lore.removeIf(component -> isRefreshableEnchantLine(component, definitions));

        List<Component> enchantLines = new ArrayList<>();
        applied.forEach((definition, level) -> {
            if (level != null && level >= 1) {
                enchantLines.add(loreLine(definition, level));
            }
        });
        lore.addAll(0, enchantLines);

        meta.lore(lore.isEmpty() ? null : lore);
        item.setItemMeta(meta);
    }

    public static void updateLore(
            ItemStack item,
            EnchantDefinition definition,
            int level
    ) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;

        List<Component> lore = meta.lore();
        if (lore == null) {
            lore = new ArrayList<>();
        }
        lore.add(loreLine(definition, level));

        meta.lore(lore);
        item.setItemMeta(meta);
    }
}
