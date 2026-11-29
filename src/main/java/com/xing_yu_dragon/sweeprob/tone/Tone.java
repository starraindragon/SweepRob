package com.xing_yu_dragon.sweeprob.tone;

import java.util.Locale;

/** 语气风格。 */
public enum Tone {

    DEFAULT("default", "默认"),
    CATGIRL("catgirl", "猫娘"),
    ONEE("onee", "御姐"),
    SHOTA("shota", "正太");

    private final String id;
    private final String displayName;

    Tone(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    /** 按 id / 中文名解析；无法识别返回 null。 */
    public static Tone byName(String name) {
        if (name == null) {
            return null;
        }
        String key = name.trim().toLowerCase(Locale.ROOT);
        for (Tone tone : values()) {
            if (tone.id.equals(key) || tone.displayName.equals(name.trim())) {
                return tone;
            }
        }
        // 常见别名
        return switch (key) {
            case "default", "默认", "普通" -> DEFAULT;
            case "catgirl", "猫娘", "喵" -> CATGIRL;
            case "onee", "御姐", "姐姐" -> ONEE;
            case "shota", "正太", "弟弟" -> SHOTA;
            default -> null;
        };
    }
}
