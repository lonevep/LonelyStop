package com.lonelystop;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 世界保护管理器
 * 管理每个世界的保护配置文件和玩家选区
 */
public class WorldProtectionManager {

    // 所有支持的保护类型
    public static final String[] PROTECTION_TYPES = {
            "block-break", "block-place", "farmland", "water-scoop", "crop-plant",
            "pvp", "pve", "item-drop", "item-use", "item-eat",
            "crafting-table", "anvil", "furnace", "blast-furnace", "smoker"
    };

    // 全局默认保护 (全世界范围): 除破坏/放置方块外，其他操作都禁止
    private static final boolean[] GLOBAL_DEFAULTS = {
            false, false, true, true, true, false, false,
            false, false, false, false, false, false, false, false
    };

    // 区域默认保护 (指定区域): 全部禁止
    private static final boolean[] REGION_DEFAULTS = {
            true, true, true, true, true, true, true,
            true, true, true, true, true, true, true, true
    };

    private final JavaPlugin plugin;
    private final File worldsDir;
    private final Map<String, FileConfiguration> worldConfigs = new HashMap<String, FileConfiguration>();
    private final Map<UUID, Location[]> selections = new HashMap<UUID, Location[]>();

    public WorldProtectionManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.worldsDir = new File(plugin.getDataFolder(), "worlds");
        if (!worldsDir.exists()) {
            worldsDir.mkdirs();
        }
    }

    /**
     * 加载所有世界配置
     */
    public void loadAll() {
        worldConfigs.clear();
        File[] files = worldsDir.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.getName().endsWith(".yml")) {
                String worldName = file.getName().substring(0, file.getName().length() - 4);
                FileConfiguration config = YamlConfiguration.loadConfiguration(file);
                migrateConfig(config, worldName);
                worldConfigs.put(worldName, config);
            }
        }
    }

    /**
     * 迁移旧版配置:
     * 1. 移除区域中的 mob-spawn/mythicmob-spawn/chest-open (区域应继承全局)
     * 2. 修复全局默认值 (旧版 mob-spawn/chest-open 默认 true，新版默认 false)
     */
    private void migrateConfig(FileConfiguration config, String worldName) {
        boolean changed = false;

        // 修复全局默认值: mob-spawn 和 chest-open 旧默认 true (允许)，新默认 false (禁止)
        if (!config.isSet("global.mythicmob-spawn")) {
            config.set("global.mythicmob-spawn", true);
            changed = true;
        }
        if (config.getBoolean("global.mob-spawn", true)) {
            config.set("global.mob-spawn", false);
            changed = true;
        }
        if (config.getBoolean("global.chest-open", true)) {
            config.set("global.chest-open", false);
            changed = true;
        }

        // 移除区域中的 mob-spawn/mythicmob-spawn/chest-open (区域应继承全局)
        ConfigurationSection regions = config.getConfigurationSection("regions");
        if (regions != null) {
            for (String regionName : regions.getKeys(false)) {
                ConfigurationSection regionSec = regions.getConfigurationSection(regionName);
                if (regionSec == null) continue;
                if (regionSec.isSet("mob-spawn")) {
                    regionSec.set("mob-spawn", null);
                    changed = true;
                }
                if (regionSec.isSet("mythicmob-spawn")) {
                    regionSec.set("mythicmob-spawn", null);
                    changed = true;
                }
                if (regionSec.isSet("chest-open")) {
                    regionSec.set("chest-open", null);
                    changed = true;
                }
            }
        }

        if (changed) {
            saveWorldConfig(worldName);
        }
    }

    /**
     * 为指定世界创建保护配置文件
     */
    public boolean enableProtection(String worldName) {
        if (worldConfigs.containsKey(worldName)) {
            // 已存在，仅启用
            FileConfiguration config = worldConfigs.get(worldName);
            config.set("global.enabled", true);
            saveWorldConfig(worldName);
            return false;
        }
        // 创建新配置
        FileConfiguration config = new YamlConfiguration();
        config.set("world", worldName);
        config.set("global.enabled", true);
        for (int i = 0; i < PROTECTION_TYPES.length; i++) {
            config.set("global.protections." + PROTECTION_TYPES[i], GLOBAL_DEFAULTS[i]);
        }
        config.set("regions", null);
        // mob-spawn / mythicmob-spawn / chest-open: true=允许, false=禁止 (与 protections 语义相反)
        // 默认: 禁止原版生物生成 / 允许 MythicMobs 生成 / 禁止箱子开启
        config.set("global.mob-spawn", false);
        config.set("global.mythicmob-spawn", true);
        config.set("global.chest-open", false);
        worldConfigs.put(worldName, config);
        saveWorldConfig(worldName);
        return true;
    }

    /**
     * 关闭指定世界的保护
     */
    public boolean disableProtection(String worldName) {
        if (!worldConfigs.containsKey(worldName)) {
            return false;
        }
        FileConfiguration config = worldConfigs.get(worldName);
        config.set("global.enabled", false);
        saveWorldConfig(worldName);
        return true;
    }

    /**
     * 基于权重系统获取有效保护状态
     * 权重更大的区域覆盖权重更小的区域，整个世界(全局)权重为0(最小)
     *
     * @param loc 位置
     * @param configPath 配置路径 (如 "protections.block-break" 或 "mob-spawn")
     * @param defaultValue 默认值 (配置未设置时使用)
     * @param invert 是否反转语义 (true: 配置值 true=允许→不阻止, false=禁止→阻止)
     * @return true 表示该操作被阻止
     */
    private boolean getEffectiveBlocked(Location loc, String configPath, boolean defaultValue, boolean invert) {
        if (loc == null || loc.getWorld() == null) return false;
        String worldName = loc.getWorld().getName();
        FileConfiguration config = worldConfigs.get(worldName);
        if (config == null) return false;

        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();

        int highestWeight = Integer.MIN_VALUE;
        boolean highestBlocked = false;
        boolean found = false;

        // 全局保护 (权重 0，最小)
        if (config.getBoolean("global.enabled", false)) {
            highestWeight = 0;
            boolean rawValue = config.getBoolean("global." + configPath, defaultValue);
            highestBlocked = invert ? !rawValue : rawValue;
            found = true;
        }

        // 区域保护 (权重 >= 1，覆盖全局)
        ConfigurationSection regions = config.getConfigurationSection("regions");
        if (regions != null) {
            for (String regionName : regions.getKeys(false)) {
                ConfigurationSection regionSec = regions.getConfigurationSection(regionName);
                if (regionSec == null) continue;
                Region region = Region.fromConfig(regionName, regionSec);
                if (region != null && region.contains(x, y, z)) {
                    // 区域未显式设置该配置项时，继承全局设置 (不覆盖)
                    if (!regionSec.isSet(configPath)) continue;
                    int weight = regionSec.getInt("weight", 1);
                    boolean rawValue = regionSec.getBoolean(configPath, defaultValue);
                    boolean blocked = invert ? !rawValue : rawValue;

                    if (!found || weight > highestWeight) {
                        highestWeight = weight;
                        highestBlocked = blocked;
                        found = true;
                    } else if (weight == highestWeight) {
                        // 相同权重: 任一阻止即阻止
                        highestBlocked = highestBlocked || blocked;
                    }
                }
            }
        }

        return found && highestBlocked;
    }

    /**
     * 检查指定位置的操作是否被保护阻止 (基于权重系统)
     * 配置语义: protections.<type>: true=阻止, false=允许
     */
    public boolean isActionBlocked(Location loc, String protectionType) {
        return getEffectiveBlocked(loc, "protections." + protectionType, false, false);
    }

    /**
     * 检查指定位置是否禁止原版生物生成
     * 配置语义: mob-spawn: true=可以生成, false=禁止生成 (与 protections 相反)
     */
    public boolean isMobSpawningBlocked(Location loc) {
        return getEffectiveBlocked(loc, "mob-spawn", true, true);
    }

    /**
     * 检查指定位置是否禁止 MythicMobs 怪物生成
     * 配置语义: mythicmob-spawn: true=可以生成, false=禁止生成 (与 protections 相反)
     */
    public boolean isMythicMobSpawnBlocked(Location loc) {
        return getEffectiveBlocked(loc, "mythicmob-spawn", true, true);
    }

    /**
     * 检查指定位置是否禁止开启箱子
     * 配置语义: chest-open: true=可以开启, false=禁止开启 (与 protections 相反)
     */
    public boolean isChestOpenBlocked(Location loc) {
        return getEffectiveBlocked(loc, "chest-open", true, true);
    }

    /**
     * 设置玩家选区点
     * @param corner 1 = pos1 (左键), 2 = pos2 (右键)
     */
    public void setSelection(UUID playerId, int corner, Location loc) {
        Location[] sel = selections.get(playerId);
        if (sel == null) {
            sel = new Location[2];
            selections.put(playerId, sel);
        }
        sel[corner - 1] = loc.clone();
    }

    /**
     * 检查玩家是否已完成选区 (两个点都已设置)
     */
    public boolean hasCompleteSelection(UUID playerId) {
        Location[] sel = selections.get(playerId);
        return sel != null && sel[0] != null && sel[1] != null;
    }

    /**
     * 从玩家选区创建区域
     */
    public boolean createRegion(UUID playerId, String regionName) {
        Location[] sel = selections.get(playerId);
        if (sel == null || sel[0] == null || sel[1] == null) {
            return false;
        }
        if (sel[0].getWorld() == null) return false;

        String worldName = sel[0].getWorld().getName();
        FileConfiguration config = worldConfigs.get(worldName);
        if (config == null) {
            // 自动创建世界配置
            enableProtection(worldName);
            config = worldConfigs.get(worldName);
        }

        // 保存区域数据 (Y 范围默认 0-320)
        String basePath = "regions." + regionName;
        config.set(basePath + ".pos1.x", sel[0].getBlockX());
        config.set(basePath + ".pos1.y", 0);
        config.set(basePath + ".pos1.z", sel[0].getBlockZ());
        config.set(basePath + ".pos2.x", sel[1].getBlockX());
        config.set(basePath + ".pos2.y", 320);
        config.set(basePath + ".pos2.z", sel[1].getBlockZ());

        for (int i = 0; i < PROTECTION_TYPES.length; i++) {
            config.set(basePath + ".protections." + PROTECTION_TYPES[i], REGION_DEFAULTS[i]);
        }
        // mob-spawn / mythicmob-spawn / chest-open 不在区域中设置，由全局继承
        // 如需区域单独覆盖，用户可手动在区域下添加这些键
        // 区域权重 (越大越高，整个世界默认权重 0)
        config.set(basePath + ".weight", 1);

        saveWorldConfig(worldName);
        selections.remove(playerId);
        return true;
    }

    /**
     * 删除区域
     */
    public boolean deleteRegion(String worldName, String regionName) {
        FileConfiguration config = worldConfigs.get(worldName);
        if (config == null) return false;
        if (config.getConfigurationSection("regions." + regionName) == null) return false;
        config.set("regions." + regionName, null);
        saveWorldConfig(worldName);
        return true;
    }

    /**
     * 获取指定世界的所有区域名称
     */
    public List<String> getRegionNames(String worldName) {
        List<String> result = new ArrayList<String>();
        FileConfiguration config = worldConfigs.get(worldName);
        if (config == null) return result;
        ConfigurationSection regions = config.getConfigurationSection("regions");
        if (regions == null) return result;
        result.addAll(regions.getKeys(false));
        return result;
    }

    /**
     * 检查世界是否已开启保护
     */
    public boolean isWorldProtected(String worldName) {
        FileConfiguration config = worldConfigs.get(worldName);
        return config != null && config.getBoolean("global.enabled", false);
    }

    /**
     * 获取玩家选区信息
     */
    public Location[] getSelection(UUID playerId) {
        return selections.get(playerId);
    }

    /**
     * 保存世界配置到文件
     */
    private void saveWorldConfig(String worldName) {
        FileConfiguration config = worldConfigs.get(worldName);
        if (config == null) return;
        File file = new File(worldsDir, worldName + ".yml");
        try {
            config.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("无法保存世界配置: " + worldName + " - " + e.getMessage());
        }
    }
}
