package io.github.oceanio.enchanttuner.feature.enchantstone;

// ===== 確定のエンチャントストーン（2026-12-10追加） =====
// 受け渡し用コマンド：/enchant_stone give <player> [amount]
// コンソールからも実行可能（他プラグインからの dispatch 連携用）。
// 権限は enchantstone.give（既定 op）。

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class EnchantStoneCommand implements CommandExecutor, TabCompleter {

    private final JavaPlugin plugin;

    public EnchantStoneCommand(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("enchantstone.give")) {
            sender.sendMessage("権限がありません");
            return true;
        }
        if (args.length < 2 || !args[0].equalsIgnoreCase("give")) {
            sender.sendMessage("/enchant_stone give <player> [amount]");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("プレイヤーが見つかりません: " + args[1]);
            return true;
        }
        int amount = 1;
        if (args.length >= 3) {
            try {
                amount = Math.max(1, Integer.parseInt(args[2]));
            } catch (NumberFormatException e) {
                sender.sendMessage("個数は数値で指定してください: " + args[2]);
                return true;
            }
        }
        ItemStack stone = EnchantStoneItems.createStone(plugin, amount);
        Map<Integer, ItemStack> leftover = target.getInventory().addItem(stone);
        for (ItemStack remaining : leftover.values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), remaining);
        }
        sender.sendMessage(target.getName() + " に " + EnchantStoneItems.DISPLAY_NAME
                + " を " + amount + " 個渡しました");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> candidates = new ArrayList<>();
        if (args.length == 1) {
            candidates.add("give");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                candidates.add(player.getName());
            }
        }
        return StringUtil.copyPartialMatches(args[args.length - 1], candidates, new ArrayList<>());
    }
}
