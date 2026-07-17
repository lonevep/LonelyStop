package com.lonelystop.listeners;

import com.lonelystop.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * 指令控制监听器
 * 1. 替换原版 /help 为自定义帮助
 * 2. 非OP玩家只能使用指定指令
 * 3. 拦截不存在的指令并发送自定义提示
 */
public class CommandControlListener implements Listener {

    private final ConfigManager configManager;

    public CommandControlListener(ConfigManager configManager) {
        this.configManager = configManager;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        String message = event.getMessage();

        String commandName = extractCommandName(message);
        if (commandName.isEmpty()) {
            return;
        }

        // ---- 1. 替换 /help ----
        if (configManager.isReplaceHelp() && "help".equalsIgnoreCase(commandName)) {
            event.setCancelled(true);
            configManager.sendHelpMessage(player);
            return;
        }

        // ---- 2. 非OP指令控制 ----
        if (configManager.isCommandControlEnabled() && !player.isOp()) {
            if (!isAllowedCommand(commandName, configManager.getAllowedCommands())) {
                event.setCancelled(true);
                configManager.sendMessage(player, "unknown-command");
                return;
            }
        }

        // ---- 3. 拦截不存在的指令 ----
        if (!isCommandRegistered(commandName)) {
            event.setCancelled(true);
            configManager.sendMessage(player, "unknown-command");
        }
    }

    /**
     * 从消息中提取指令名称 (去除 / 前缀和命名空间)
     */
    private String extractCommandName(String message) {
        if (message == null || message.length() <= 1) {
            return "";
        }
        String trimmed = message.substring(1).trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String[] parts = trimmed.split(" ");
        String cmd = parts[0];
        int colonIndex = cmd.indexOf(':');
        if (colonIndex >= 0) {
            cmd = cmd.substring(colonIndex + 1);
        }
        return cmd;
    }

    /**
     * 检查指令是否在允许列表中 (忽略大小写和命名空间)
     */
    private boolean isAllowedCommand(String commandName, List<String> allowedCommands) {
        if (allowedCommands == null || allowedCommands.isEmpty()) {
            return false;
        }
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
            if (normalized.equalsIgnoreCase(commandName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 通过反射检查指令是否已注册
     * 如果反射失败则假定指令存在 (不拦截)
     */
    private boolean isCommandRegistered(String name) {
        try {
            Object server = Bukkit.getServer();
            Field commandMapField = server.getClass().getDeclaredField("commandMap");
            commandMapField.setAccessible(true);
            Object commandMap = commandMapField.get(server);
            Method getCommandMethod = commandMap.getClass().getMethod("getCommand", String.class);
            Object command = getCommandMethod.invoke(commandMap, name);
            return command != null;
        } catch (Exception e) {
            // 反射失败，检查是否为插件指令
            if (Bukkit.getServer().getPluginCommand(name) != null) {
                return true;
            }
            // 仍无法确定，不拦截
            return true;
        }
    }
}
