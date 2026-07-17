package com.lonelystop.listeners;

import com.lonelystop.ConfigManager;
import com.lonelystop.LoreUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.Event.Result;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;

/**
 * 监听玩家使用物品 / 交互方块事件
 * 1. 物品 lore 匹配关键词 → 阻止物品功能 (锄头耕地、剪刀剪羊毛、放置方块等)
 * 2. 工作台 / 熔炉被禁用 → 阻止玩家打开对应方块界面
 */
@SuppressWarnings("deprecation")
public class UseListener implements Listener {

    private final ConfigManager configManager;

    public UseListener(ConfigManager configManager) {
        this.configManager = configManager;
    }

    /**
     * 玩家右键交互方块 / 空气
     */
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        // ---- 检查 "无法使用" lore ----
        if (item != null && LoreUtil.hasLoreKeyword(item, configManager.getCannotUseTexts(), configManager.isCannotUseFuzzy())) {
            event.setUseItemInHand(Result.DENY);
            configManager.sendMessage(player, "lore.cannot-use");
        }

        // ---- 检查工作台 / 熔炉限制 ----
        if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            String blockKey = getBlockUseKey(event.getClickedBlock().getType());
            if (blockKey != null && !configManager.isBlockUseAllowed(blockKey)) {
                event.setUseInteractedBlock(Result.DENY);
                configManager.sendMessage(player, "block-use." + blockKey);
            }
        }
    }

    /**
     * 玩家右键交互实体 (如用剪刀剪羊毛)
     */
    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInHand();

        if (LoreUtil.hasLoreKeyword(item, configManager.getCannotUseTexts(), configManager.isCannotUseFuzzy())) {
            event.setCancelled(true);
            configManager.sendMessage(player, "lore.cannot-use");
        }
    }

    /**
     * 将方块 Material 映射到配置键，返回 null 表示该方块不在限制范围内
     * 使用字符串比较以兼容 1.8 (部分 Material 枚举值在 1.8 中不存在)
     */
    private String getBlockUseKey(Material material) {
        String name = material.name();
        switch (name) {
            case "CRAFTING_TABLE":
            case "WORKBENCH": // 1.8 中工作台的枚举名
                return "crafting-table";
            case "ANVIL":
            case "CHIPPED_ANVIL":  // 1.13+
            case "DAMAGED_ANVIL":   // 1.13+
                return "anvil";
            case "FURNACE":
                return "furnace";
            case "BLAST_FURNACE": // 1.14+
                return "blast-furnace";
            case "SMOKER":         // 1.14+
                return "smoker";
            default:
                return null;
        }
    }
}
