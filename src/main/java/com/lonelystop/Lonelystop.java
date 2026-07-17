package com.lonelystop;

import com.lonelystop.listeners.CommandControlListener;
import com.lonelystop.listeners.CommandSendListener;
import com.lonelystop.listeners.ConsumeListener;
import com.lonelystop.listeners.DeathItemListener;
import com.lonelystop.listeners.DropListener;
import com.lonelystop.listeners.RegionSelectionListener;
import com.lonelystop.listeners.UseListener;
import com.lonelystop.listeners.WorldProtectionListener;
import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Lonelystop 插件主类
 * 1. 基于 lore 检测的物品使用限制 (丢弃/食用/使用/工作台/熔炉)
 * 2. 指令控制 (非OP指令白名单 + 自定义 /help)
 * 3. 世界保护 (全局保护 + 区域保护，钻石锄圈地)
 * 4. 死亡物品删除 (玩家死亡重生后删除指定名称的物品)
 */
@SuppressWarnings("deprecation")
public final class Lonelystop extends JavaPlugin {

    private ConfigManager configManager;
    private WorldProtectionManager protectionManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("messages.yml", false);

        configManager = new ConfigManager(this);
        configManager.load();

        // 初始化世界保护管理器并加载所有世界配置
        protectionManager = new WorldProtectionManager(this);
        protectionManager.loadAll();

        // 注册物品限制监听器
        getServer().getPluginManager().registerEvents(new DropListener(configManager), this);
        getServer().getPluginManager().registerEvents(new ConsumeListener(configManager), this);
        getServer().getPluginManager().registerEvents(new UseListener(configManager), this);
        getServer().getPluginManager().registerEvents(new CommandControlListener(configManager), this);

        // 1.13+ 才有 PlayerCommandSendEvent，条件注册 Tab 补全过滤
        try {
            Class.forName("org.bukkit.event.player.PlayerCommandSendEvent");
            getServer().getPluginManager().registerEvents(new CommandSendListener(configManager), this);
        } catch (ClassNotFoundException e) {
            // 1.8-1.12 无此事件，跳过
        }

        // 注册世界保护监听器
        getServer().getPluginManager().registerEvents(new RegionSelectionListener(protectionManager), this);
        getServer().getPluginManager().registerEvents(new WorldProtectionListener(configManager, protectionManager), this);

        // 注册死亡物品删除监听器
        getServer().getPluginManager().registerEvents(new DeathItemListener(configManager, this), this);

        // 启动时输出绿色提示信息
        String green = ChatColor.GREEN + "";
        getServer().getConsoleSender().sendMessage(green + "插件作者: lone_vep");
        getServer().getConsoleSender().sendMessage(green + "感谢您能支持该插件");
        getServer().getConsoleSender().sendMessage(green + "若有问题请及时反馈!");
        getServer().getConsoleSender().sendMessage(green + "插件已启动!");

        // 服务器启动后自动清除所有生物 (仅触发一次，不清除 MythicMobs)
        // 延迟 100L (5秒) 等待所有区块加载完成
        if (configManager.isStartupClearMobsEnabled()) {
            getServer().getScheduler().runTaskLater(this, new Runnable() {
                @Override
                public void run() {
                    int count = 0;
                    for (World world : getServer().getWorlds()) {
                        for (LivingEntity entity : world.getLivingEntities()) {
                            if (entity instanceof Player) continue;
                            if (entity instanceof org.bukkit.entity.ArmorStand) continue;
                            if (WorldProtectionListener.isMythicMob(entity)) continue;
                            entity.remove();
                            count++;
                        }
                    }
                    getLogger().info("已自动清除 " + count + " 个生物 (MythicMobs 怪物已保留)");
                }
            }, 100L);
        }
    }

    @Override
    public void onDisable() {
        String green = ChatColor.GREEN + "";
        getServer().getConsoleSender().sendMessage(green + "插件作者: lone_vep");
        getServer().getConsoleSender().sendMessage(green + "感谢您能支持该插件");
        getServer().getConsoleSender().sendMessage(green + "若有问题请及时反馈!");
        getServer().getConsoleSender().sendMessage(green + "插件已关闭!");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("lonelystop")) {
            return false;
        }

        if (!sender.isOp()) {
            sender.sendMessage(ChatColor.RED + "你没有权限使用此命令!");
            return true;
        }

        // /lsp reload
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            configManager.load();
            protectionManager.loadAll();
            sender.sendMessage(ChatColor.GREEN + "Lonelystop 配置已重载!");
            return true;
        }

        // /lsp world protect <world>
        // /lsp world unprotect <world>
        if (args.length >= 2 && args[0].equalsIgnoreCase("world")) {
            String action = args[1].toLowerCase();
            if (action.equals("protect") && args.length >= 3) {
                String worldName = args[2];
                boolean created = protectionManager.enableProtection(worldName);
                if (created) {
                    sender.sendMessage(ChatColor.GREEN + "已为世界 " + ChatColor.AQUA + worldName
                            + ChatColor.GREEN + " 创建保护配置文件并启用保护!");
                } else {
                    sender.sendMessage(ChatColor.GREEN + "世界 " + ChatColor.AQUA + worldName
                            + ChatColor.GREEN + " 的保护已启用!");
                }
                return true;
            }
            if (action.equals("unprotect") && args.length >= 3) {
                String worldName = args[2];
                boolean success = protectionManager.disableProtection(worldName);
                if (success) {
                    sender.sendMessage(ChatColor.YELLOW + "世界 " + ChatColor.AQUA + worldName
                            + ChatColor.YELLOW + " 的保护已关闭!");
                } else {
                    sender.sendMessage(ChatColor.RED + "世界 " + worldName + " 未开启保护!");
                }
                return true;
            }
            sender.sendMessage(ChatColor.YELLOW + "用法: /" + label + " world protect <世界名>");
            sender.sendMessage(ChatColor.YELLOW + "用法: /" + label + " world unprotect <世界名>");
            return true;
        }

        // /lsp region create <name>
        // /lsp region delete <name>
        // /lsp region list
        if (args.length >= 1 && args[0].equalsIgnoreCase("region")) {
            if (!(sender instanceof Player)) {
                sender.sendMessage(ChatColor.RED + "此命令只能由玩家执行!");
                return true;
            }
            Player player = (Player) sender;
            String worldName = player.getWorld().getName();

            if (args.length >= 2 && args[1].equalsIgnoreCase("create")) {
                if (args.length < 3) {
                    player.sendMessage(ChatColor.RED + "请指定区域名称! 用法: /lsp region create <名称>");
                    return true;
                }
                String regionName = args[2];
                if (!protectionManager.hasCompleteSelection(player.getUniqueId())) {
                    player.sendMessage(ChatColor.RED + "请先用钻石锄选定两个对角顶点!");
                    return true;
                }
                boolean success = protectionManager.createRegion(player.getUniqueId(), regionName);
                if (success) {
                    player.sendMessage(ChatColor.GREEN + "区域 " + ChatColor.AQUA + regionName
                            + ChatColor.GREEN + " 已在世界 " + ChatColor.AQUA + worldName
                            + ChatColor.GREEN + " 中创建! (Y: 0~320)");
                } else {
                    player.sendMessage(ChatColor.RED + "区域创建失败!");
                }
                return true;
            }

            if (args.length >= 2 && args[1].equalsIgnoreCase("delete")) {
                if (args.length < 3) {
                    player.sendMessage(ChatColor.RED + "请指定区域名称! 用法: /lsp region delete <名称>");
                    return true;
                }
                String regionName = args[2];
                boolean success = protectionManager.deleteRegion(worldName, regionName);
                if (success) {
                    player.sendMessage(ChatColor.GREEN + "区域 " + ChatColor.AQUA + regionName
                            + ChatColor.GREEN + " 已从世界 " + ChatColor.AQUA + worldName
                            + ChatColor.GREEN + " 中删除!");
                } else {
                    player.sendMessage(ChatColor.RED + "未找到区域 " + regionName + " (世界: " + worldName + ")");
                }
                return true;
            }

            if (args.length >= 2 && args[1].equalsIgnoreCase("list")) {
                java.util.List<String> regions = protectionManager.getRegionNames(worldName);
                if (regions.isEmpty()) {
                    player.sendMessage(ChatColor.YELLOW + "世界 " + worldName + " 中没有任何区域");
                } else {
                    player.sendMessage(ChatColor.GREEN + "世界 " + ChatColor.AQUA + worldName
                            + ChatColor.GREEN + " 中的区域 (" + regions.size() + "):");
                    for (String r : regions) {
                        player.sendMessage(ChatColor.GOLD + "  - " + r);
                    }
                }
                return true;
            }

            player.sendMessage(ChatColor.YELLOW + "用法:");
            player.sendMessage(ChatColor.YELLOW + "  /lsp region create <名称>  - 从选区创建区域");
            player.sendMessage(ChatColor.YELLOW + "  /lsp region delete <名称>  - 删除指定区域");
            player.sendMessage(ChatColor.YELLOW + "  /lsp region list          - 列出当前世界所有区域");
            return true;
        }

        // 帮助信息
        sender.sendMessage(ChatColor.YELLOW + "===== Lonelystop 指令 =====");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " reload" + ChatColor.GRAY + " - 重载配置");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " world protect <世界>" + ChatColor.GRAY + " - 开启世界保护");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " world unprotect <世界>" + ChatColor.GRAY + " - 关闭世界保护");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " region create <名称>" + ChatColor.GRAY + " - 创建区域");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " region delete <名称>" + ChatColor.GRAY + " - 删除区域");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " region list" + ChatColor.GRAY + " - 列出区域");
        sender.sendMessage(ChatColor.YELLOW + "提示: OP 持钻石锄左键设点1，右键设点2");
        return true;
    }
}
