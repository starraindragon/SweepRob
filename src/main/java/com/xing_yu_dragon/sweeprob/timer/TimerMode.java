package com.xing_yu_dragon.sweeprob.timer;

import java.util.Locale;

/** 清扫倒计时的计时基准。 */
public enum TimerMode {

    TICK("tick", "游戏刻", "跟随游戏刻：/tick 加速时倒计时同步加速"),
    REAL("real", "现实时间", "跟随现实时间：不受 /tick 加速影响");

    private final String id;
    private final String displayName;
    private final String description;

    TimerMode(String id, String displayName, String description) {
        this.id = id;
        this.displayName = displayName;
        this.description = description;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String description() {
        return description;
    }

    /** 按 id / 中文名解析；无法识别返回 null。 */
    public static TimerMode byName(String name) {
        if (name == null) {
            return null;
        }
        String key = name.trim().toLowerCase(Locale.ROOT);
        for (TimerMode mode : values()) {
            if (mode.id.equals(key) || mode.displayName.equals(name.trim())) {
                return mode;
            }
        }
        // 常见别名
        return switch (key) {
            case "ticks", "游戏刻", "刻" -> TICK;
            case "realtime", "real-time", "wall", "现实", "现实时间", "秒" -> REAL;
            default -> null;
        };
    }
}
