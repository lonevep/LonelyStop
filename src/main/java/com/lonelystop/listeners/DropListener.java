package com.lonelystop.listeners;

import com.lonelystop.ConfigManager;
import com.lonelystop.LoreUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;

/**
 * 监听玩家丢弃物品事件
 * 当物品 lore 匹配到关键词时阻止丢弃
 */
public class DropListener implements Listener {

    private final ConfigManager configManager;

    public DropListener(ConfigManager configManager) {
        this.configManager = configManager;
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItemDrop().getItemStack();

        if (LoreUtil.hasLoreKeyword(item, configManager.getCannotDropTexts(), configManager.isCannotDropFuzzy())) {
            event.setCancelled(true);
            configManager.sendMessage(player, "lore.cannot-drop");
        }
    }
}
