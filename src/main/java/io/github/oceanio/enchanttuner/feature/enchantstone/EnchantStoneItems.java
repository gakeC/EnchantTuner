package io.github.oceanio.enchanttuner.feature.enchantstone;

// ===== 確定のエンチャントストーン（2026-12-10追加） =====
// 強敵報酬アイテム「確定のエンチャントストーン」の生成・識別・所持数管理。
// このアイテムは EnchantTuner 自身のアイテムであり、識別は
// PDC `enchanttuner:enchant_stone`（BYTE）で行う。

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class EnchantStoneItems {

    /** 報酬アイテムの表示名 */
    public static final String DISPLAY_NAME = "確定のエンチャントストーン";

    private EnchantStoneItems() {
    }

    public static NamespacedKey stoneKey(JavaPlugin plugin) {
        return new NamespacedKey(plugin, "enchant_stone");
    }

    /** エンチャントストーンを生成する。 */
    public static ItemStack createStone(JavaPlugin plugin, int amount) {
        ItemStack item = new ItemStack(Material.ECHO_SHARD, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(DISPLAY_NAME, NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("強敵が落とした報酬", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("右クリックで使用：エンチャントを1つ選んで", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("対象アイテムに確定付与できる（レベルは抽選）", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(stoneKey(plugin), PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    /** アイテムがエンチャントストーンなら true。 */
    public static boolean isStone(JavaPlugin plugin, ItemStack item) {
        if (item == null || item.getType() != Material.ECHO_SHARD || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer()
                .has(stoneKey(plugin), PersistentDataType.BYTE);
    }

    /** プレイヤーのインベントリ内にあるエンチャントストーンの総数。 */
    public static int countStones(JavaPlugin plugin, Player player) {
        int total = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (isStone(plugin, item)) {
                total += item.getAmount();
            }
        }
        return total;
    }

    /**
     * エンチャントストーンを amount 個消費する。
     * 所持数が足りない場合は何もせず false を返す。
     */
    public static boolean consumeStones(JavaPlugin plugin, Player player, int amount) {
        if (countStones(plugin, player) < amount) {
            return false;
        }
        int remaining = amount;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack item = contents[i];
            if (!isStone(plugin, item)) {
                continue;
            }
            int take = Math.min(remaining, item.getAmount());
            remaining -= take;
            if (take >= item.getAmount()) {
                player.getInventory().setItem(i, null);
            } else {
                item.setAmount(item.getAmount() - take);
                player.getInventory().setItem(i, item);
            }
        }
        return remaining == 0;
    }
}
