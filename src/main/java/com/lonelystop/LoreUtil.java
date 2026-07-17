package com.lonelystop;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Lore 关键词检测工具类
 * 支持模糊检测 / 精准检测两种模式，以及多文本匹配
 */
@SuppressWarnings("deprecation")
public final class LoreUtil {

    private LoreUtil() {
    }

    /**
     * 检测物品 lore 中是否匹配指定关键词列表中的任意一个
     *
     * @param item     待检测的物品
     * @param keywords 关键词列表 (支持 & 颜色代码，匹配时会剥离颜色)
     * @param fuzzy    true  = 模糊检测 (整个 lore 合并为一段文本，包含关键词即成功)
     *                 false = 精准检测 (逐行检测，某行与关键词完全一致即成功)
     * @return 如果物品 lore 匹配到任意关键词则返回 true
     */
    public static boolean hasLoreKeyword(ItemStack item, List<String> keywords, boolean fuzzy) {
        if (item == null || item.getType() == Material.AIR) {
            return false;
        }
        if (!item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore()) {
            return false;
        }
        List<String> lore = meta.getLore();
        if (lore == null || lore.isEmpty()) {
            return false;
        }

        // 预处理关键词: 翻译颜色代码后剥离，得到纯文本
        List<String> strippedKeywords = new ArrayList<String>();
        if (keywords == null) {
            return false;
        }
        for (String kw : keywords) {
            if (kw == null) {
                continue;
            }
            String stripped = ChatColor.stripColor(
                    ChatColor.translateAlternateColorCodes('&', kw));
            if (stripped != null && !stripped.isEmpty()) {
                strippedKeywords.add(stripped);
            }
        }
        if (strippedKeywords.isEmpty()) {
            return false;
        }

        if (fuzzy) {
            // 模糊检测: 将所有 lore 行合并为一段文本，检查是否包含任一关键词
            StringBuilder sb = new StringBuilder();
            for (String line : lore) {
                String strippedLine = ChatColor.stripColor(line);
                if (strippedLine != null) {
                    sb.append(strippedLine);
                }
            }
            String fullLore = sb.toString();
            for (String kw : strippedKeywords) {
                if (fullLore.contains(kw)) {
                    return true;
                }
            }
        } else {
            // 精准检测: 逐行检查，某行必须与关键词完全一致 (1:1)
            for (String line : lore) {
                String strippedLine = ChatColor.stripColor(line);
                if (strippedLine == null) {
                    continue;
                }
                for (String kw : strippedKeywords) {
                    if (strippedLine.equals(kw)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
