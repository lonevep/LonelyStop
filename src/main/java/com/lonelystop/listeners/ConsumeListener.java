package com.lonelystop.listeners;

import com.lonelystop.ConfigManager;
import com.lonelystop.LoreUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;

/**
 * 监听玩家食用物品事件
 * 当物品 lore 匹配到关键词时打断食用
 */
public class ConsumeListener implements Listener {

    private final ConfigManager configManager;

    public ConsumeListener(ConfigManager configManager) {
        this.configManager = configManager;
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        if (LoreUtil.hasLoreKeyword(item, configManager.getCannotEatTexts(), configManager.isCannotEatFuzzy())) {
            event.setCancelled(true);
            configManager.sendMessage(player, "lore.cannot-eat");
        }
    }
}
