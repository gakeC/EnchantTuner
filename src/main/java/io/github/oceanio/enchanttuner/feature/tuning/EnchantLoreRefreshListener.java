package io.github.oceanio.enchanttuner.feature.tuning;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * 特殊エンチャントの lore 表示を、付与状態（PDC）から作り直すリスナー。
 * 既存アイテムで名前行が欠けていたり名前なし（「 II」等）になっていても、
 * ログイン時・手に持ったとき・拾ったときに表示が復旧する。
 * 付与自体は PDC に残っている前提で、表示だけを直す。
 */
public class EnchantLoreRefreshListener implements Listener {

    private final TuningService service;

    public EnchantLoreRefreshListener(TuningService service) {
        this.service = service;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        PlayerInventory inventory = event.getPlayer().getInventory();
        // 0-35: メイン、36-39: 防具、40: オフハンド
        for (int slot = 0; slot <= 40; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType().isAir()) {
                continue;
            }
            service.refreshEnchantLore(item);
            inventory.setItem(slot, item);
        }
    }

    @EventHandler
    public void onItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItem(event.getNewSlot());
        if (item == null || item.getType().isAir()) {
            return;
        }
        service.refreshEnchantLore(item);
        player.getInventory().setItem(event.getNewSlot(), item);
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        service.refreshEnchantLore(event.getItem().getItemStack());
    }
}
