package com.lonelystop;

import org.bukkit.configuration.ConfigurationSection;

/**
 * 受保护区域数据类
 * 以两个对角顶角定义一个 3D 矩形区域
 */
public class Region {

    private final String name;
    private final int minX, minY, minZ;
    private final int maxX, maxY, maxZ;

    public Region(String name, int x1, int y1, int z1, int x2, int y2, int z2) {
        this.name = name;
        this.minX = Math.min(x1, x2);
        this.minY = Math.min(y1, y2);
        this.minZ = Math.min(z1, z2);
        this.maxX = Math.max(x1, x2);
        this.maxY = Math.max(y1, y2);
        this.maxZ = Math.max(z1, z2);
    }

    /**
     * 从配置节加载区域
     */
    public static Region fromConfig(String name, ConfigurationSection section) {
        if (section == null) return null;
        int x1 = section.getInt("pos1.x");
        int y1 = section.getInt("pos1.y");
        int z1 = section.getInt("pos1.z");
        int x2 = section.getInt("pos2.x");
        int y2 = section.getInt("pos2.y");
        int z2 = section.getInt("pos2.z");
        return new Region(name, x1, y1, z1, x2, y2, z2);
    }

    /**
     * 判断坐标是否在此区域内
     */
    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX
                && y >= minY && y <= maxY
                && z >= minZ && z <= maxZ;
    }

    public String getName() {
        return name;
    }

    public int getMinX() { return minX; }
    public int getMinY() { return minY; }
    public int getMinZ() { return minZ; }
    public int getMaxX() { return maxX; }
    public int getMaxY() { return maxY; }
    public int getMaxZ() { return maxZ; }
}
