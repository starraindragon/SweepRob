package com.xing_yu_dragon.sweeprob;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 通用配置：语气文案在单独的 sweep_rob-tones.toml 里。 */
public final class SweepRobConfig {

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.IntValue INTERVAL_SECONDS;
    /** 计时基准：tick 或星球 id（earth / mars / ...）。 */
    public static final ModConfigSpec.ConfigValue<String> TIMER_MODE;

    /** 倒计时文案（统一，不随机）。 */
    public static final ModConfigSpec.ConfigValue<String> MESSAGE_BEFORE_SWEEP;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Sweep Rob 通用配置").push("general");

        ENABLED = builder
                .comment("模组功能总开关")
                .define("enabled", true);

        TIMER_MODE = builder
                .comment("计时基准。tick = 游戏刻（/tick 加速时倒计时同步加速）；",
                        "其余写星球 id：intervalSeconds 按「当地秒」计，换算成现实秒后按现实时间倒计时。",
                        "换算比例 = 自转周期 ÷ 24 小时（可用参数见下表）：",
                        "  earth    24.00 h | 当地 1 秒 = 现实 1.0000 秒",
                        "  mars     24.62 h | 当地 1 秒 = 现实 1.0260 秒",
                        "  jupiter   9.93 h | 当地 1 秒 = 现实 0.4135 秒",
                        "  saturn    10.66 h | 当地 1 秒 = 现实 0.4440 秒",
                        "  neptune   16.11 h | 当地 1 秒 = 现实 0.6713 秒",
                        "  uranus   17.24 h | 当地 1 秒 = 现实 0.7183 秒",
                        "  moon    655.72 h | 当地 1 秒 = 现实 27.3183 秒",
                        "  mercury 1407.60 h | 当地 1 秒 = 现实 58.6500 秒",
                        "  venus   5832.50 h | 当地 1 秒 = 现实 243.0208 秒")
                .define("timerMode", "earth");

        INTERVAL_SECONDS = builder
                .comment("自动清扫间隔（按 timerMode 的当地秒计；tick 模式下 1 秒 = 20 游戏刻）。",
                        "0 = 关闭自动清扫，手动命令仍然可用。")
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
