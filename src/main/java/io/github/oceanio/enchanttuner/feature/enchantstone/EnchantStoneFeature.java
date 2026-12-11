package io.github.oceanio.enchanttuner.feature.enchantstone;

// ===== 確定のエンチャントストーン（2026-12-10追加） =====
// Feature 登録用クラス。TuningService は TuningFeature 経由で都度取得するため、
// FeatureManager の有効化順には依存しない。

import io.github.oceanio.enchanttuner.core.Feature;
import io.github.oceanio.enchanttuner.feature.tuning.TuningFeature;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

public class EnchantStoneFeature implements Feature {

    private EnchantStoneListener listener;

    @Override
    public String getName() {
        return "EnchantStone";
    }

    @Override
    public void enable(JavaPlugin plugin) {
        //listener
        this.listener = new EnchantStoneListener(plugin, TuningFeature::getService);
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        //コマンド登録
        PluginCommand pluginCommand = plugin.getCommand("enchant_stone");
        if (pluginCommand != null) {
            EnchantStoneCommand command = new EnchantStoneCommand(plugin);
            pluginCommand.setExecutor(command);
            pluginCommand.setTabCompleter(command);
        }
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
        }
    }
}
