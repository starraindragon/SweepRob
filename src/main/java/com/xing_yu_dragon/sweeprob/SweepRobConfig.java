package com.xing_yu_dragon.sweeprob;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 通用配置：语气文案在单独的 sweep_rob-tones.toml 里。 */
public final class SweepRobConfig {

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.IntValue INTERVAL_SECONDS;

    /** 倒计时文案（统一，不随机）。 */
    public static final ModConfigSpec.ConfigValue<String> MESSAGE_BEFORE_SWEEP;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Sweep Rob 通用配置").push("general");

        ENABLED = builder
                .comment("模组功能总开关")
                .define("enabled", true);

        INTERVAL_SECONDS = builder
                .comment("自动清扫间隔（秒）。0 = 关闭自动清扫，手动命令仍然可用。")
                .defineInRange("intervalSeconds", 300, 0, 86400);

        MESSAGE_BEFORE_SWEEP = builder
                .comment("倒计时提示（保持统一，不随机），$1 为剩余秒数。留空则不提示。")
                .define("messageBeforeSweep", "[Sweep Rob] $1 秒后清扫掉落物");

        builder.pop();
        SPEC = builder.build();
    }

    private SweepRobConfig() {
    }
}
