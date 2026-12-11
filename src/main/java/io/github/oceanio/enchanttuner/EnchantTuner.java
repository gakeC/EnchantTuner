package io.github.oceanio.enchanttuner;

import io.github.oceanio.enchanttuner.core.FeatureManager;
import io.github.oceanio.enchanttuner.feature.banenchant.BanEnchantFeature;
import io.github.oceanio.enchanttuner.feature.enchantstone.EnchantStoneFeature; // 確定のエンチャントストーン対応（2026-12-10追加）
import io.github.oceanio.enchanttuner.feature.tuning.TuningFeature;
import org.bukkit.plugin.java.JavaPlugin;


public final class EnchantTuner extends JavaPlugin {
    private FeatureManager featureManager;
    @Override
    public void onEnable() {
        // Plugin startup logic
        featureManager = new FeatureManager(this);

        //ここでfeature登録
        featureManager.register(new TuningFeature());
        featureManager.register(new BanEnchantFeature());
        featureManager.register(new EnchantStoneFeature()); // 確定のエンチャントストーン対応（2026-12-10追加）
        //要素許可
        featureManager.enableAll();

    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
    }
}
