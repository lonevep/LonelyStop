package com.lonelystop.listeners;

import com.lonelystop.WorldProtectionManager;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * 钻石锄选区监听器
 * OP 持钻石锄左键设置 pos1，右键设置 pos2
 */
@SuppressWarnings("deprecation")
public class RegionSelectionListener implements Listener {

    private final WorldProtectionManager protectionManager;

    public RegionSelectionListener(WorldProtectionManager protectionManager) {
        this.protectionManager = protectionManager;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        // 仅 OP 可使用钻石锄选区
        if (!player.isOp()) {
            return;
        }

        Action action = event.getAction();
        // 左键方块 = pos1，右键方块 = pos2
        if (action != Action.LEFT_CLICK_BLOCK && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        ItemStack item = player.getInventory().getItemInHand();
        if (item == null || item.getType() != Material.DIAMOND_HOE) {
            return;
        }

        // 取消事件防止破坏方块 / 使用锄头耕地
        event.setCancelled(true);

        Location clicked = event.getClickedBlock().getLocation();
        UUID id = player.getUniqueId();
        if (action == Action.LEFT_CLICK_BLOCK) {
            protectionManager.setSelection(id, 1, clicked);
            player.sendMessage(ChatColor.GREEN + "[选区] 已设置第一个点: "
                    + ChatColor.AQUA + "x=" + clicked.getBlockX()
                    + ", y=" + clicked.getBlockY()
                    + ", z=" + clicked.getBlockZ()
                    + ChatColor.GREEN + " (世界: " + clicked.getWorld().getName() + ")");
        } else {
            protectionManager.setSelection(id, 2, clicked);
            player.sendMessage(ChatColor.GREEN + "[选区] 已设置第二个点: "
                    + ChatColor.AQUA + "x=" + clicked.getBlockX()
                    + ", y=" + clicked.getBlockY()
                    + ", z=" + clicked.getBlockZ()
                    + ChatColor.GREEN + " (世界: " + clicked.getWorld().getName() + ")");
        }

        // 若两点都已设置，提示可创建区域
        if (protectionManager.hasCompleteSelection(id)) {
            player.sendMessage(ChatColor.YELLOW + "[选区] 两点已设置完成，请使用 "
                    + ChatColor.GOLD + "/lsp region create <名称>"
                    + ChatColor.YELLOW + " 创建区域");
        }
    }
}
