package com.lonelystop;

import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 配置管理器，负责加载 config.yml 和 messages.yml
 */
@SuppressWarnings("deprecation")
public class ConfigManager {

    private final JavaPlugin plugin;
    private FileConfiguration messagesConfig;

    // 每个分类独立的检测模式 (true=fuzzy, false=exact)
    private boolean cannotDropFuzzy;
    private boolean cannotEatFuzzy;
    private boolean cannotUseFuzzy;

    // 每个分类的检测文本列表
    private List<String> cannotDropTexts;
    private List<String> cannotEatTexts;
    private List<String> cannotUseTexts;

    private final Map<String, Boolean> blockUseSettings = new HashMap<String, Boolean>();

    // 指令控制
    private boolean commandControlEnabled;
    private List<String> allowedCommands;
    private boolean replaceHelp;

    // 死亡物品删除
    private boolean deathItemEnabled;
    private boolean deathItemFuzzy;
    private List<String> deathItemTexts;

    // 启动清除生物
    private boolean startupClearMobs;

    private String prefix;

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * (重新)加载 config.yml 和 messages.yml
     */
    public void load() {
        // ---- 加载主配置 ----
        plugin.reloadConfig();
        FileConfiguration config = plugin.getConfig();

        // 加载每个分类的检测模式和文本
        cannotDropFuzzy = loadMode(config, "lore-settings.cannot-drop.mode", "fuzzy");
        cannotDropTexts = loadTexts(config, "lore-settings.cannot-drop.texts", "&c无法丢弃");

        cannotEatFuzzy = loadMode(config, "lore-settings.cannot-eat.mode", "exact");
        cannotEatTexts = loadTexts(config, "lore-settings.cannot-eat.texts", "&c无法食用");

        cannotUseFuzzy = loadMode(config, "lore-settings.cannot-use.mode", "fuzzy");
        cannotUseTexts = loadTexts(config, "lore-settings.cannot-use.texts", "&c无法使用");

        blockUseSettings.clear();
        blockUseSettings.put("crafting-table", config.getBoolean("block-use.crafting-table", true));
        blockUseSettings.put("anvil", config.getBoolean("block-use.anvil", true));
        blockUseSettings.put("furnace", config.getBoolean("block-use.furnace", true));
        blockUseSettings.put("blast-furnace", config.getBoolean("block-use.blast-furnace", true));
        blockUseSettings.put("smoker", config.getBoolean("block-use.smoker", true));

        // ---- 加载指令控制设置 ----
        commandControlEnabled = config.getBoolean("command-control.enabled", false);
        allowedCommands = loadTexts(config, "command-control.allowed-commands", "help");
        replaceHelp = config.getBoolean("replace-help", false);

        // ---- 加载死亡物品删除设置 ----
        deathItemEnabled = config.getBoolean("death-item.enabled", false);
        deathItemFuzzy = loadMode(config, "death-item.mode", "fuzzy");
        deathItemTexts = loadTexts(config, "death-item.texts", "Death Location");

        // ---- 加载启动清除生物设置 ----
        // 配置迁移: 旧版 config.yml 可能没有 startup 段，补写默认值
        if (!config.isSet("startup.clear-mobs")) {
            config.set("startup.clear-mobs", false);
            plugin.saveConfig();
        }
        startupClearMobs = config.getBoolean("startup.clear-mobs", false);

        // ---- 加载消息配置 ----
        File messagesFile = new File(plugin.getDataFolder(), "messages.yml");
        if (!messagesFile.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        messagesConfig = YamlConfiguration.loadConfiguration(messagesFile);
        prefix = messagesConfig.getString("prefix", "");
    }

    /**
     * 加载检测模式，返回 true 表示 fuzzy，false 表示 exact
     */
    private boolean loadMode(FileConfiguration config, String path, String defaultMode) {
        String mode = config.getString(path, defaultMode);
        return "fuzzy".equalsIgnoreCase(mode);
    }

    /**
     * 加载检测文本列表，兼容旧版单字符串配置
     */
    private List<String> loadTexts(FileConfiguration config, String path, String defaultValue) {
        List<String> list = config.getStringList(path);
        if (list == null || list.isEmpty()) {
            String single = config.getString(path, defaultValue);
            if (single != null && !single.isEmpty()) {
                return new ArrayList<String>(Arrays.asList(single));
            }
            return new ArrayList<String>();
        }
        return new ArrayList<String>(list);
    }

    /**
     * 向玩家发送消息 (自动添加前缀，留空不发送)
     */
    public void sendMessage(Player player, String path) {
        String message = messagesConfig.getString(path, "");
        if (message == null || message.isEmpty()) {
            return;
        }
        String fullMessage = prefix + message;
        player.sendMessage(ChatColor.translateAlternateColorCodes('&', fullMessage));
    }

    public boolean isCannotDropFuzzy() {
        return cannotDropFuzzy;
    }

    public boolean isCannotEatFuzzy() {
        return cannotEatFuzzy;
    }

    public boolean isCannotUseFuzzy() {
        return cannotUseFuzzy;
    }

    public List<String> getCannotDropTexts() {
        return cannotDropTexts;
    }

    public List<String> getCannotEatTexts() {
        return cannotEatTexts;
    }

    public List<String> getCannotUseTexts() {
        return cannotUseTexts;
    }

    /**
     * @param key 工作台/熔炉的配置键 (如 "crafting-table")
     * @return true 表示允许使用，false 表示禁止
     */
    public boolean isBlockUseAllowed(String key) {
        return blockUseSettings.getOrDefault(key, true);
    }

    public boolean isCommandControlEnabled() {
        return commandControlEnabled;
    }

    public List<String> getAllowedCommands() {
        return allowedCommands;
    }

    public boolean isReplaceHelp() {
        return replaceHelp;
    }

    public boolean isDeathItemEnabled() {
        return deathItemEnabled;
    }

    public boolean isDeathItemFuzzy() {
        return deathItemFuzzy;
    }

    public List<String> getDeathItemTexts() {
        return deathItemTexts;
    }

    public boolean isStartupClearMobsEnabled() {
        return startupClearMobs;
    }

    /**
     * 获取指定路径的完整消息 (含前缀，颜色代码已翻译)
     * @return 翻译后的消息字符串，若配置为空则返回空字符串
     */
    public String getMessage(String path) {
        String message = messagesConfig.getString(path, "");
        if (message == null || message.isEmpty()) {
            return "";
        }
        String fullMessage = prefix + message;
        return ChatColor.translateAlternateColorCodes('&', fullMessage);
    }

    /**
     * 向玩家发送自定义帮助信息 (逐行发送，不添加前缀)
     */
    public void sendHelpMessage(Player player) {
        List<String> helpLines = messagesConfig.getStringList("help");
        if (helpLines == null || helpLines.isEmpty()) {
            return;
        }
        for (String line : helpLines) {
            if (line == null || line.isEmpty()) {
                continue;
            }
            player.sendMessage(ChatColor.translateAlternateColorCodes('&', line));
        }
    }
}
