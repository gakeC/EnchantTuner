// <== リポジトリ修復(dea9f48): このファイルは dea9f48 で削除されたため、直前コミット(dea9f48^)から復元したもの。ストーン機能の一部ではない。
// <== 復元にあたり package は現行規約の customEnchant（大文字E）に合わせて変更した。原文のパッケージは同じ綴りを全小文字にしたものだったが、Windows（大文字小文字を区別しないファイルシステム）では既存の customEnchant フォルダと共存できないため。中身・APIは原文のまま。
package io.github.oceanio.enchanttuner.feature.tuning.Enchant.customEnchant;

import org.bukkit.inventory.ItemStack;
import org.bukkit.event.Event;

import java.util.Map;

public interface CustomEnchant {
    void apply(ItemStack item, int level);
    default void apply(ItemStack item, int level, Map<String, Object> args) {
        apply(item, level);
    }
    boolean hasTuning(ItemStack item);

    /** Handle an event trigger configured for this effect in enchants.yml. */
    default void onTrigger(ItemStack item, int level, Event event, Map<String, Object> args) {
    }
}
