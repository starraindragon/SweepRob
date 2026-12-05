package com.xing_yu_dragon.sweeprob.timer;

import java.util.Locale;

/**
 * 星球计时彩蛋：以地球自转（24 小时）为基准，把「当地秒」换算成现实秒。
 *
 * <p>换算：当地 1 秒 = 现实 (自转周期 / 24h) 秒。
 * 例如火星自转约 24.62 小时，1 火星秒 ≈ 1.026 现实秒。
 */
public enum PlanetClock {

    EARTH("earth", "地球", 24.0D),
    MARS("mars", "火星", 24.6229D),
    MOON("moon", "月球", 655.72D),
    MERCURY("mercury", "水星", 1407.6D),
    VENUS("venus", "金星", 5832.5D),
    JUPITER("jupiter", "木星", 9.925D),
    SATURN("saturn", "土星", 10.656D),
    URANUS("uranus", "天王星", 17.24D),
    NEPTUNE("neptune", "海王星", 16.11D);

    private final String id;
    private final String displayName;
    /** 自转一周所需的地球小时数。 */
    private final double rotationHours;

    PlanetClock(String id, String displayName, double rotationHours) {
        this.id = id;
        this.displayName = displayName;
        this.rotationHours = rotationHours;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public double rotationHours() {
        return rotationHours;
    }

    /** 当地 1 秒 = 现实多少秒。 */
    public double factor() {
        return rotationHours / 24.0D;
    }

    /** 当地秒 → 现实毫秒。 */
    public long toRealMillis(long localSeconds) {
        return Math.round(localSeconds * factor() * 1000.0D);
    }

    /** 按 id / 中文名解析；无法识别返回 null。 */
    public static PlanetClock byName(String name) {
        if (name == null) {
            return null;
        }
        String key = name.trim().toLowerCase(Locale.ROOT);
        for (PlanetClock planet : values()) {
            if (planet.id.equals(key) || planet.displayName.equals(name.trim())) {
                return planet;
            }
        }
        // 常见别名
        return switch (key) {
            case "地球", "terra" -> EARTH;
            case "火星", "ares" -> MARS;
            default -> null;
        };
    }
}
