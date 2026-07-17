package com.lonelystop.listeners;

import com.lonelystop.ConfigManager;
import com.lonelystop.WorldProtectionManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.Event.Result;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.projectiles.ProjectileSource;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * 世界保护事件监听器
 * 处理全部 15 种保护类型 + 原版/MythicMobs 生物生成 + 箱子开启的检查与拦截
 * OP 玩家无视所有区域保护
 */
public class WorldProtectionListener implements Listener {

    private final ConfigManager configManager;
    private final WorldProtectionManager protectionManager;
    private static Boolean mythicMobsInstalled = null;

    public WorldProtectionListener(ConfigManager configManager, WorldProtectionManager protectionManager) {
        this.configManager = configManager;
        this.protectionManager = protectionManager;
    }

    /**
     * 检查指定位置的保护状态，若被保护则发送提示消息
     * OP 玩家直接跳过
     * @return true 表示已被保护
     */
    private boolean checkProtection(Player player, Location loc, String type) {
        if (player.isOp()) return false;
        if (protectionManager.isActionBlocked(loc, type)) {
            configManager.sendMessage(player, "world-protection." + type);
            return true;
        }
        return false;
    }

    // ==================== MythicMobs 检测 (兼容 4.x / 5.x) ====================

    /**
     * 检测实体是否为 MythicMobs 怪物
     * 兼容 MythicMobs 4.x (xikage) 和 5.x (lumine) 以及各衍生版本
     */
    public static boolean isMythicMob(Entity entity) {
        if (entity == null || !isMythicMobsInstalled()) return false;

        // MythicMobs 5.x API: io.lumine.mythic.api.MythicProvider
        try {
            Class<?> providerClass = Class.forName("io.lumine.mythic.api.MythicProvider");
            Object provider = providerClass.getMethod("get").invoke(null);
            Object mobManager = provider.getClass().getMethod("getMobManager").invoke(provider);
            Method method = mobManager.getClass().getMethod("getMythicMobInstance", Entity.class);
            Object instance = method.invoke(mobManager, entity);
            return instance != null;
        } catch (Exception ignored) {}

        // MythicMobs 4.x API: io.lumine.xikage.mythicmobs.MythicMobs
        try {
            Class<?> mythicClass = Class.forName("io.lumine.xikage.mythicmobs.MythicMobs");
            Object inst = mythicClass.getMethod("inst").invoke(null);
            Object mobManager = inst.getClass().getMethod("getMobManager").invoke(inst);
            Method method = mobManager.getClass().getMethod("getActiveMob", UUID.class);
            Object activeMob = method.invoke(mobManager, entity.getUniqueId());
            if (activeMob != null) {
                Method isPresent = activeMob.getClass().getMethod("isPresent");
                return (Boolean) isPresent.invoke(activeMob);
            }
            return false;
        } catch (Exception ignored) {}

        // 兜底: 检测 metadata
        return entity.hasMetadata("mythicmob");
    }

    private static boolean isMythicMobsInstalled() {
        if (mythicMobsInstalled == null) {
            try {
                mythicMobsInstalled = Bukkit.getPluginManager().getPlugin("MythicMobs") != null;
            } catch (Exception e) {
                mythicMobsInstalled = false;
            }
        }
        return mythicMobsInstalled;
    }

    // ==================== 方块破坏 ====================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (checkProtection(player, event.getBlock().getLocation(), "block-break")) {
            event.setCancelled(true);
        }
    }

    // ==================== 方块放置 ====================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (checkProtection(player, event.getBlockPlaced().getLocation(), "block-place")) {
            event.setCancelled(true);
        }
    }

    // ==================== 玩家交互 (耕地/舀水/种植/工作台/物品使用) ====================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();

        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        ItemStack item = event.getItem();

        // ---- 右键方块: 检查方块相关保护 ----
        if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            Location blockLoc = event.getClickedBlock().getLocation();
            String blockName = event.getClickedBlock().getType().name();

            // 工作台 / 铁砧 / 熔炉 / 高炉 / 烟熏炉
            String blockUseKey = getBlockUseKey(blockName);
            if (blockUseKey != null) {
                if (checkProtection(player, blockLoc, blockUseKey)) {
                    event.setUseInteractedBlock(Result.DENY);
                    return;
                }
            }

            // 箱子开启保护 (箱子/陷阱箱/末影箱/木桶/潜影盒)
            if (isChest(blockName) && !player.isOp()) {
                if (protectionManager.isChestOpenBlocked(blockLoc)) {
                    configManager.sendMessage(player, "world-protection.chest-open");
                    event.setUseInteractedBlock(Result.DENY);
                    event.setCancelled(true);
                    return;
                }
            }

            // 耕地保护 (锄头右键草方块/泥土) — setCancelled 确保锄头不损耗
            if (isHoe(item) && isGrassOrDirt(blockName)) {
                if (checkProtection(player, blockLoc, "farmland")) {
                    event.setCancelled(true);
                    return;
                }
            }

            // 舀水保护 (桶右键水) — setCancelled 确保桶中物品不减少
            if (isBucket(item) && isWater(blockName)) {
                if (checkProtection(player, blockLoc, "water-scoop")) {
                    event.setCancelled(true);
                    return;
                }
            }

            // 种植农作物保护 (种子右键农田) — setCancelled 确保种子不减少
            if (isSeed(item) && isFarmland(blockName)) {
                if (checkProtection(player, blockLoc, "crop-plant")) {
                    event.setCancelled(true);
                    return;
                }
            }

            // ---- 通用物品使用保护 (仅右键方块时检查，不阻止可食用物品) ----
            // 只有当物品与方块交互(可能改变世界)时才触发，空气中右键不触发
            if (item != null && item.getType() != Material.AIR) {
                if (!item.getType().isEdible()) {
                    if (checkProtection(player, blockLoc, "item-use")) {
                        event.setUseItemInHand(Result.DENY);
                    }
                }
            }
        }
    }

    // ==================== PVP / PVE ====================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        Entity victim = event.getEntity();

        Player attacker = null;
        if (damager instanceof Player) {
            attacker = (Player) damager;
        } else if (damager instanceof Projectile) {
            ProjectileSource source = ((Projectile) damager).getShooter();
            if (source instanceof Player) {
                attacker = (Player) source;
            }
        }

        if (attacker == null) return;

        Location victimLoc = victim.getLocation();
        if (victim instanceof Player) {
            // PVP: 玩家攻击玩家
            if (checkProtection(attacker, victimLoc, "pvp")) {
                event.setCancelled(true);
            }
        } else {
            // PVE: 玩家攻击非玩家实体
            if (checkProtection(attacker, victimLoc, "pve")) {
                event.setCancelled(true);
            }
        }
    }

    // ==================== 丢弃物品 ====================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        if (checkProtection(player, player.getLocation(), "item-drop")) {
            event.setCancelled(true);
        }
    }

    // ==================== 食用物品 ====================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        if (checkProtection(player, player.getLocation(), "item-eat")) {
            event.setCancelled(true);
        }
    }

    // ==================== 生物生成 (不发送提示) ====================
    // 原版生物和 MythicMobs 分别检测，互不干扰
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        Entity entity = event.getEntity();
        Location loc = event.getLocation();

        if (isMythicMob(entity)) {
            // MythicMobs 怪物: 仅检查 mythicmob-spawn
            if (protectionManager.isMythicMobSpawnBlocked(loc)) {
                event.setCancelled(true);
            }
        } else {
            // 原版生物: 仅检查 mob-spawn (不影响 MythicMobs)
            if (protectionManager.isMobSpawningBlocked(loc)) {
                event.setCancelled(true);
            }
        }
    }

    // ==================== 箱子开启 (备用拦截，确保 PlayerInteractEvent 漏网时仍生效) ====================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player)) return;
        Player player = (Player) event.getPlayer();
        if (player.isOp()) return;

        InventoryHolder holder = event.getInventory().getHolder();
        Location loc = null;

        if (holder instanceof BlockState) {
            loc = ((BlockState) holder).getLocation();
        } else if (holder instanceof DoubleChest) {
            loc = ((DoubleChest) holder).getLocation();
        }

        if (loc != null) {
            String blockName = loc.getBlock().getType().name();
            if (isChest(blockName) && protectionManager.isChestOpenBlocked(loc)) {
                event.setCancelled(true);
                configManager.sendMessage(player, "world-protection.chest-open");
            }
        }
    }

    // ==================== 物品类型判断辅助方法 ====================

    /**
     * 将方块名映射到保护类型键名
     */
    private String getBlockUseKey(String blockName) {
        switch (blockName) {
            case "CRAFTING_TABLE":
            case "WORKBENCH": // 1.8
                return "crafting-table";
            case "ANVIL":
            case "CHIPPED_ANVIL":  // 1.13+
            case "DAMAGED_ANVIL":  // 1.13+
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

    /**
     * 判断是否为锄头 (字符串比较兼容 1.8 ~ 1.21)
     */
    private boolean isHoe(ItemStack item) {
        if (item == null) return false;
        String name = item.getType().name();
        return name.equals("DIAMOND_HOE") || name.equals("IRON_HOE") || name.equals("GOLD_HOE")
                || name.equals("STONE_HOE") || name.equals("WOOD_HOE") || name.equals("NETHERITE_HOE");
    }

    /**
     * 判断是否为草方块或泥土 (可被锄头耕作)
     */
    private boolean isGrassOrDirt(String blockName) {
        return blockName.equals("GRASS") || blockName.equals("GRASS_BLOCK") || blockName.equals("DIRT");
    }

    /**
     * 判断是否为空桶
     */
    private boolean isBucket(ItemStack item) {
        if (item == null) return false;
        return item.getType().name().equals("BUCKET");
    }

    /**
     * 判断是否为水方块 (1.8: STATIONARY_WATER, 1.13+: WATER)
     */
    private boolean isWater(String blockName) {
        return blockName.equals("WATER") || blockName.equals("STATIONARY_WATER");
    }

    /**
     * 判断是否为种子/农作物 (可种植在农田上)
     */
    private boolean isSeed(ItemStack item) {
        if (item == null) return false;
        String name = item.getType().name();
        return name.equals("WHEAT_SEEDS") || name.equals("BEETROOT_SEEDS")
                || name.equals("MELON_SEEDS") || name.equals("PUMPKIN_SEEDS")
                || name.equals("CARROT") || name.equals("CARROT_ITEM")
                || name.equals("POTATO") || name.equals("POTATO_ITEM")
                || name.equals("NETHER_WART") || name.equals("NETHER_STALK")
                || name.equals("SWEET_BERRIES") || name.equals("GLOW_BERRIES");
    }

    /**
     * 判断是否为农田方块 (1.8: SOIL, 1.13+: FARMLAND)
     */
    private boolean isFarmland(String blockName) {
        return blockName.equals("FARMLAND") || blockName.equals("SOIL");
    }

    /**
     * 判断是否为箱子类方块 (箱子/陷阱箱/末影箱/木桶/潜影盒)
     */
    private boolean isChest(String blockName) {
        return blockName.equals("CHEST") || blockName.equals("TRAPPED_CHEST")
                || blockName.equals("ENDER_CHEST") || blockName.equals("BARREL")
                || blockName.contains("SHULKER_BOX");
    }
}
