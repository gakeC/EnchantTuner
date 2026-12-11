package io.github.oceanio.enchanttuner.feature.tuning;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

public class TargetMatcher {
    // ===== 特殊武器エンチャント（2026-12-10追加）: 杖カテゴリ =====
    // 杖の対象素材は targets.yml の staff-materials で変更可能（TuningFeature が読み込んで差し替える）。
    private static final Set<Material> DEFAULT_STAFF_MATERIALS = EnumSet.of(
            Material.END_ROD, Material.BLAZE_ROD, Material.BREEZE_ROD, Material.STICK);
    private static Set<Material> staffMaterials = DEFAULT_STAFF_MATERIALS;
    private static final NamespacedKey SPECIAL_WEAPON_ID_KEY =
            NamespacedKey.fromString("specialweapon:weapon_id");

    public static void setStaffMaterials(Set<Material> materials) {
        if (materials != null && !materials.isEmpty()) {
            staffMaterials = Set.copyOf(materials);
        }
    }

    public static boolean isStaffMaterial(Material material) {
        return staffMaterials.contains(material);
    }
    /** SpecialWeapon の特殊武器かどうかを PDC の武器IDで判定する。 */
    public static boolean isSpecialWeapon(ItemStack item) {
        return item != null && item.hasItemMeta()
                && SPECIAL_WEAPON_ID_KEY != null
                && item.getItemMeta().getPersistentDataContainer()
                        .has(SPECIAL_WEAPON_ID_KEY, PersistentDataType.STRING);
    }

    public static boolean canEnchant(String target, ItemStack item) {
        String  material = item.getType().name();

        switch (target) {
            case "sword" -> {
                if (material.endsWith("_SWORD")) return true;
            }
            case "pickaxe" -> {
                if (material.endsWith("_PICKAXE")) return true;
            }
            case "shovel" -> {
                if (material.endsWith("_SHOVEL")) return true;
            }
            case "axe" -> {
                if (material.endsWith("_AXE") && !material.endsWith("_PICKAXE")) return true;
            }
            case "hoe" -> {
                if (material.endsWith("_HOE")) return true;
            }
            case "trident" -> {
                if (material.endsWith("TRIDENT")) return true;
            }
            case "fishing_rod" -> {
                if (material.endsWith("FISHING_ROD")) return true;
            }
            case "shears" -> {
                if (material.endsWith("SHEARS")) return true;
            }
            case "spear" -> {
                if (material.endsWith("_SPEAR")) return true;
            }
            case "bow" -> {
                if (material.endsWith("BOW") && !material.endsWith("CROSSBOW")) return true;
            }
            case "crossbow" -> {
                if (material.endsWith("CROSSBOW")) return true;
            }
            case "mace" -> {
                if (material.endsWith("MACE")) return true;
            }
            case "helmet" -> {
                if (material.endsWith("_HELMET")) return true;
            }
            case "chestplate" -> {
                if (material.endsWith("_CHESTPLATE")) return true;
            }
            case "leggings" -> {
                if (material.endsWith("_LEGGINGS")) return true;
            }
            case "boots" -> {
                if (material.endsWith("_BOOTS")) return true;
            }
            case "shield" -> {
                if (material.endsWith("SHIELD")) return true;
            }
            case "leather_helmet" -> {
                if (Material.LEATHER_HELMET.equals(item.getType())) return true;
            }
            // ===== 特殊武器エンチャント（2026-12-10追加） =====
            case "staff" -> {
                if (staffMaterials.contains(item.getType())) return true;
                // サーバーの targets.yml が古く STICK 等を含まなくても、
                // SpecialWeapon の杖（PDC付き＋既定の杖素材）は候補対象にする。
                if (DEFAULT_STAFF_MATERIALS.contains(item.getType())
                        && isSpecialWeapon(item)) return true;
            }
        }
        return false;
    }
}
