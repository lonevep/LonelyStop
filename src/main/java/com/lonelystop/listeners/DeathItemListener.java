package com.lonelystop.listeners;

import com.lonelystop.ConfigManager;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 死亡物品删除监听器
 * 玩家死亡重生后，从背包中删除名称匹配指定文本的物品
 * - keepInventory=false: 从死亡掉落物中移除 (不散落地面)
 * - keepInventory=true: 重生后从背包中移除
 */
public class DeathItemListener implements Listener {

    private final ConfigManager configManager;
    private final JavaPlugin plugin;
    private final Map<UUID, Integer> pendingRemovalCount = new HashMap<UUID, Integer>();

    public DeathItemListener(ConfigManager configManager, JavaPlugin plugin) {
        this.configManager = configManager;
        this.plugin = plugin;
    }

    /**
     * 玩家死亡: 从掉落物中移除匹配的物品 (keepInventory=false 时生效)
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        if (!configManager.isDeathItemEnabled()) return;

        int removed = 0;
        List<ItemStack> drops = event.getDrops();
        for (int i = drops.size() - 1; i >= 0; i--) {
            ItemStack item = drops.get(i);
            if (matchesItem(item)) {
                removed += item.getAmount();
                drops.remove(i);
            }
        }
        if (removed > 0) {
            pendingRemovalCount.put(event.getEntity().getUniqueId(), removed);
        }
    }

    /**
     * 玩家重生: 延迟 1 tick 从背包中移除匹配的物品 (keepInventory=true 时生效)
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        if (!configManager.isDeathItemEnabled()) return;

        final Player player = event.getPlayer();
        final UUID playerId = player.getUniqueId();

        plugin.getServer().getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                int removed = pendingRemovalCount.getOrDefault(playerId, 0);
                pendingRemovalCount.remove(playerId);

                removed += removeFromInventory(player);

                if (removed > 0) {
                    player.updateInventory();
                }
            }
        });
    }

    /**
     * 从玩家背包中移除匹配的物品
     * @return 移除的物品总数量
     */
    private int removeFromInventory(Player player) {
        int removed = 0;

        // 主背包
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (matchesItem(contents[i])) {
                removed += contents[i].getAmount();
                player.getInventory().setItem(i, null);
            }
        }

        // 护甲
        ItemStack[] armor = player.getInventory().getArmorContents();
        boolean armorChanged = false;
        for (int i = 0; i < armor.length; i++) {
            if (matchesItem(armor[i])) {
                removed += armor[i].getAmount();
                armor[i] = null;
                armorChanged = true;
            }
        }
        if (armorChanged) {
            player.getInventory().setArmorContents(armor);
        }

        // 副手 (1.9+，1.8 无此槽位)
        try {
            java.lang.reflect.Method getter = player.getInventory().getClass().getMethod("getItemInOffHand");
            ItemStack offhand = (ItemStack) getter.invoke(player.getInventory());
            if (matchesItem(offhand)) {
                removed += offhand.getAmount();
                java.lang.reflect.Method setter = player.getInventory().getClass()
                        .getMethod("setItemInOffHand", ItemStack.class);
                setter.invoke(player.getInventory(), (ItemStack) null);
            }
        } catch (Exception e) {
            // 1.8 无副手槽位，忽略
        }

        return removed;
    }

    /**
     * 检查物品是否匹配删除条件 (基于显示名称)
     */
    private boolean matchesItem(ItemStack item) {
        if (item == null) return false;
        if (!item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) return false;

        String displayName = ChatColor.stripColor(meta.getDisplayName());
        List<String> texts = configManager.getDeathItemTexts();
        boolean fuzzy = configManager.isDeathItemFuzzy();

        for (String rawText : texts) {
            String text = ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', rawText));
            if (text.isEmpty()) continue;
            if (fuzzy) {
                if (displayName.contains(text)) return true;
            } else {
                if (displayName.equals(text)) return true;
            }
        }
        return false;
    }
}
