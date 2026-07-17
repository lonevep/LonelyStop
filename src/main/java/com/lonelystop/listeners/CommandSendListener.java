package com.lonelystop.listeners;

import com.lonelystop.ConfigManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandSendEvent;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;

/**
 * Tab 补全过滤监听器 (仅 1.13+)
 * 当服务器向非OP玩家发送可用指令列表时，过滤掉未授权的指令
 * 此类仅在 PlayerCommandSendEvent 存在时 (1.13+) 才会被加载
 */
public class CommandSendListener implements Listener {

    private final ConfigManager configManager;

    public CommandSendListener(ConfigManager configManager) {
        this.configManager = configManager;
    }

    @EventHandler
    public void onCommandSend(PlayerCommandSendEvent event) {
        if (!configManager.isCommandControlEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (player.isOp()) {
            return;
        }

        Collection<String> commands = event.getCommands();
        List<String> allowedCommands = configManager.getAllowedCommands();
        if (allowedCommands == null || allowedCommands.isEmpty()) {
            // 没有允许的指令，清空所有
            commands.clear();
            return;
        }

        Iterator<String> iterator = commands.iterator();
        while (iterator.hasNext()) {
            String cmd = iterator.next();
            if (!isAllowedCommand(cmd, allowedCommands)) {
                iterator.remove();
            }
        }
    }

    /**
     * 检查指令是否在允许列表中 (忽略大小写和命名空间)
     */
    private boolean isAllowedCommand(String commandName, List<String> allowedCommands) {
        for (String allowed : allowedCommands) {
            if (allowed == null) {
                continue;
            }
            String normalized = allowed.trim();
            if (normalized.startsWith("/")) {
                normalized = normalized.substring(1);
            }
            int colonIndex = normalized.indexOf(':');
            if (colonIndex >= 0) {
                normalized = normalized.substring(colonIndex + 1);
            }
            // 同时检查带命名空间和不带命名空间的指令名
            String cmdStripped = commandName;
            int cmdColon = cmdStripped.indexOf(':');
            if (cmdColon >= 0) {
                cmdStripped = cmdStripped.substring(cmdColon + 1);
            }
            if (normalized.equalsIgnoreCase(commandName) || normalized.equalsIgnoreCase(cmdStripped)) {
                return true;
            }
        }
        return false;
    }
}
