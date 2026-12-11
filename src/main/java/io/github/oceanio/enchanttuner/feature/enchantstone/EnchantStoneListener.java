package io.github.oceanio.enchanttuner.feature.enchantstone;

// ===== 確定のエンチャントストーン（2026-12-10追加） =====
// エンチャントストーンの使用フロー。
// - ストーンを手に右クリックでGUIを開く（スニーク＋金床は厳選GUIの操作なのでそちらを優先）
// - 対象アイテムを置いて「候補を表示」を押すと、TuningService の抽選候補と
//   同一条件の候補が並ぶ
// - 候補をクリックすると確定付与され、成功したときだけストーンを1個消費する
// - レベルは TuningService.rollLevel の確率表どおり（選べるのは種類のみ。
//   パーセント型チェーン系は累乗反比例分布で % を抽選）
// - 閉じると対象アイテムはプレイヤーへ返却される

import io.github.oceanio.enchanttuner.feature.tuning.EnchantDefinition;
import io.github.oceanio.enchanttuner.feature.tuning.TuningService;
import io.github.oceanio.enchanttuner.feature.tuning.customEnchant.EnchantUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public class EnchantStoneListener implements Listener {

    private final JavaPlugin plugin;
    private final Supplier<TuningService> serviceSupplier;
    private final NamespacedKey candidateKey;

    public EnchantStoneListener(JavaPlugin plugin, Supplier<TuningService> serviceSupplier) {
        this.plugin = plugin;
        this.serviceSupplier = serviceSupplier;
        this.candidateKey = new NamespacedKey(plugin, "stone_candidate");
    }

    // ================= 開く操作 =================

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        if (!EnchantStoneItems.isStone(plugin, player.getInventory().getItemInMainHand())) return;
        // スニーク＋金床は厳選GUI（TuningListener）の操作なのでそちらを優先する
        if (player.isSneaking() && event.getClickedBlock() != null
                && event.getClickedBlock().getType() == Material.ANVIL) return;
        event.setCancelled(true);
        if (serviceSupplier.get() == null) {
            player.sendMessage(ChatColor.RED + "エンチャント調整が有効化されていないため使用できません");
            return;
        }
        player.openInventory(new EnchantStoneHolder().getInventory());
    }

    // ================= クリック処理 =================

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory inv = event.getInventory();
        if (!(inv.getHolder() instanceof EnchantStoneHolder)) return;
        if (event.getRawSlot() >= inv.getSize()) {
            // 自分のインベントリからのシフト移動は禁止（対象スロットへの通常移動は許可）
            if (event.isShiftClick()) {
                event.setCancelled(true);
            }
            return;
        }
        if (event.getClick() == ClickType.WINDOW_BORDER_LEFT
                || event.getClick() == ClickType.WINDOW_BORDER_RIGHT) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot == EnchantStoneHolder.TARGET_SLOT) {
            // 対象スロットへの出し入れだけ許可（事故りやすい操作は禁止）
            ClickType click = event.getClick();
            if (click != ClickType.LEFT && click != ClickType.RIGHT) {
                event.setCancelled(true);
                return;
            }
            // アイテムが入れ替わった後に候補をクリアする
            plugin.getServer().getScheduler().runTask(plugin, () -> clearCandidates(inv));
            return;
        }
        event.setCancelled(true);
        if (slot == EnchantStoneHolder.SHOW_SLOT) {
            showCandidates(player, inv);
            return;
        }
        if (EnchantStoneHolder.CANDIDATE_SLOTS.contains(slot)) {
            ItemStack icon = inv.getItem(slot);
            if (icon == null || !icon.hasItemMeta()) return;
            String defId = icon.getItemMeta().getPersistentDataContainer()
                    .get(candidateKey, PersistentDataType.STRING);
            if (defId != null) {
                applyCandidate(player, inv, defId);
            }
        }
    }

    private void showCandidates(Player player, Inventory inv) {
        TuningService service = serviceSupplier.get();
        if (service == null) {
            player.sendMessage(ChatColor.RED + "エンチャント調整が有効化されていないため使用できません");
            return;
        }
        ItemStack target = inv.getItem(EnchantStoneHolder.TARGET_SLOT);
        if (target == null || target.getType().isAir()) {
            player.sendMessage(ChatColor.RED + "先に対象アイテムを置いてください");
            return;
        }
        if (service.isFull(target)) {
            player.sendMessage(ChatColor.RED + "このアイテムには既に5つのエンチャントが付いています！");
            return;
        }
        List<EnchantDefinition> candidates = service.getCandidates(target);
        clearCandidates(inv);
        if (candidates.isEmpty()) {
            player.sendMessage(ChatColor.RED + "これ以上付与できるエンチャントがありません！");
            return;
        }
        int index = 0;
        for (int slot : EnchantStoneHolder.CANDIDATE_SLOTS.stream().sorted().toList()) {
            if (index >= candidates.size()) {
                break;
            }
            inv.setItem(slot, candidateIcon(candidates.get(index)));
            index++;
        }
        player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.5f, 1.0f);
    }

    private void applyCandidate(Player player, Inventory inv, String defId) {
        TuningService service = serviceSupplier.get();
        if (service == null) {
            player.sendMessage(ChatColor.RED + "エンチャント調整が有効化されていないため使用できません");
            return;
        }
        ItemStack target = inv.getItem(EnchantStoneHolder.TARGET_SLOT);
        if (target == null || target.getType().isAir()) {
            player.sendMessage(ChatColor.RED + "先に対象アイテムを置いてください");
            return;
        }
        // 開いた後に状態が変わっている可能性があるため、候補に残っているか再確認
        EnchantDefinition definition = service.getCandidates(target).stream()
                .filter(def -> def.getId().equals(defId))
                .findFirst()
                .orElse(null);
        if (definition == null) {
            player.sendMessage(ChatColor.RED + "そのエンチャントはこのアイテムに付与できません");
            clearCandidates(inv);
            return;
        }
        if (EnchantStoneItems.countStones(plugin, player) < 1) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            player.sendMessage(ChatColor.RED + EnchantStoneItems.DISPLAY_NAME + "がありません");
            return;
        }
        int level = service.applyEnchantment(target, definition);
        if (level <= 0) {
            player.sendMessage(ChatColor.RED + "付与に失敗しました");
            return;
        }
        // 消費は付与成功時のみ
        EnchantStoneItems.consumeStones(plugin, player, 1);
        player.playSound(player.getLocation(),
                Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1.0f, 1.0f);
        player.sendMessage(Component.text("「" + displayNameOf(definition) + " "
                        + (definition.isPercent()
                                ? EnchantUtils.formatPercent(level)
                                : EnchantUtils.toRoman(level))
                        + "」を付与しました（"
                        + EnchantStoneItems.DISPLAY_NAME + "を1個消費）",
                NamedTextColor.GREEN));
        clearCandidates(inv);
    }

    private void clearCandidates(Inventory inv) {
        for (int slot : EnchantStoneHolder.CANDIDATE_SLOTS) {
            inv.setItem(slot, null);
        }
    }

    private ItemStack candidateIcon(EnchantDefinition definition) {
        ItemStack icon = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = icon.getItemMeta();
        meta.displayName(candidateName(definition));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text(definition.getType() == EnchantDefinition.EnchantType.CUSTOM
                        ? "カスタムエンチャント" : "通常エンチャント", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text(definition.isPercent()
                        ? "最大: 100.0%（基準効果の2倍）"
                        : "最大レベル: " + definition.getMaxLevel(), NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text(definition.isPercent()
                        ? "▶ クリックで付与（パーセントは抽選・高値ほどレア）"
                        : "▶ クリックで付与（レベルは抽選）", NamedTextColor.DARK_GREEN)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(candidateKey, PersistentDataType.STRING, definition.getId());
        icon.setItemMeta(meta);
        return icon;
    }

    /** 候補表示用の名前コンポーネント（バニラは翻訳名、カスタムは定義の表示名）。 */
    private Component candidateName(EnchantDefinition definition) {
        if (definition.getDisplayName() != null && !definition.getDisplayName().isBlank()) {
            return Component.text(definition.getDisplayName(), NamedTextColor.LIGHT_PURPLE)
                    .decoration(TextDecoration.ITALIC, false);
        }
        if (definition.getType() == EnchantDefinition.EnchantType.VANILLA) {
            Enchantment enchant = Registry.ENCHANTMENT.get(definition.getKey());
            if (enchant != null) {
                return enchant.description().color(NamedTextColor.LIGHT_PURPLE)
                        .decoration(TextDecoration.ITALIC, false);
            }
        }
        return Component.text(definition.getId(), NamedTextColor.LIGHT_PURPLE)
                .decoration(TextDecoration.ITALIC, false);
    }

    /** 成功メッセージ用の表示名（平文）。 */
    private String displayNameOf(EnchantDefinition definition) {
        if (definition.getDisplayName() != null && !definition.getDisplayName().isBlank()) {
            return definition.getDisplayName();
        }
        return definition.getId();
    }

    // ================= ドラッグ・終了処理 =================

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof EnchantStoneHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        Inventory inv = event.getInventory();
        if (!(inv.getHolder() instanceof EnchantStoneHolder)) return;
        ItemStack target = inv.getItem(EnchantStoneHolder.TARGET_SLOT);
        if (target == null || target.getType().isAir()) {
            return;
        }
        inv.setItem(EnchantStoneHolder.TARGET_SLOT, null);
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(target);
        for (ItemStack remaining : leftover.values()) {
            player.getWorld().dropItemNaturally(
                    player.getLocation(),
                    remaining
            );
        }
    }
}
