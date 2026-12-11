package io.github.oceanio.enchanttuner.feature.enchantstone;

// ===== 確定のエンチャントストーン（2026-12-10追加） =====
// エンチャントストーン使用GUIのホルダー。見た目は TuningHolder に合わせる。
// - スロット20：対象アイテム置き場
// - スロット25：「候補を表示」ボタン
// - スロット28-34 / 37-43：候補ボタン（最大14個）

import com.destroystokyo.paper.profile.PlayerProfile;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerTextures;

import java.net.URI;
import java.util.Set;
import java.util.UUID;

public class EnchantStoneHolder implements InventoryHolder {

    public static final int TARGET_SLOT = 20;
    public static final int SHOW_SLOT = 25;
    public static final Set<Integer> CANDIDATE_SLOTS = Set.of(
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43);

    private final Inventory inv;

    public EnchantStoneHolder() {
        this.inv = Bukkit.createInventory(this, 45, "エンチャント確定");
        setup();
    }

    private void setup() {
        //FrameGen
        ItemStack border = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta borderMeta = border.getItemMeta();
        borderMeta.displayName(Component.text(""));
        border.setItemMeta(borderMeta);

        ItemStack frame = new ItemStack(Material.LIME_STAINED_GLASS_PANE);
        ItemMeta frameMeta = frame.getItemMeta();
        frameMeta.displayName(Component.text(""));
        frame.setItemMeta(frameMeta);

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta headMeta = (SkullMeta) head.getItemMeta();
        headMeta.displayName(Component.text("§l§a候補を表示"));

        PlayerProfile profile = (PlayerProfile) Bukkit.createPlayerProfile(UUID.randomUUID());

        PlayerTextures textures = profile.getTextures();

        try {
            textures.setSkin(
                    URI.create(
                            "https://textures.minecraft.net/texture/6e42cc14b12e1515cde506f7bc35463b72c4f8a939f48ef1eef6e7e75d86fc0b"
                    ).toURL()
            );
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        profile.setTextures(textures);
        headMeta.setPlayerProfile(profile);
        head.setItemMeta(headMeta);

        //FrameSetup（対象スロットの周囲だけフレーム、残りは枠）
        int[] FRAME_SLOTS = {10, 11, 12, 19, 21};

        for (int slot = 0; slot < inv.getSize(); slot++) {
            if (slot == TARGET_SLOT || slot == SHOW_SLOT || CANDIDATE_SLOTS.contains(slot)) {
                continue;
            }
            inv.setItem(slot, border);
        }
        for (int slot : FRAME_SLOTS) {
            inv.setItem(slot, frame);
        }
        inv.setItem(SHOW_SLOT, head);
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
