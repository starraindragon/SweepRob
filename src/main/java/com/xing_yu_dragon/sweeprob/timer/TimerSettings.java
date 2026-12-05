package com.xing_yu_dragon.sweeprob.timer;

import com.xing_yu_dragon.sweeprob.SweepRob;
import com.xing_yu_dragon.sweeprob.SweepRobConfig;

/**
 * 计时设置：直接读写通用配置。
 *
 * <p>命令和手改 {@code sweep_rob-common.toml} 作用于同一份数据；
 * 命令改完会立即调用 {@code SPEC.save()} 写回文件。
 */
public final class TimerSettings {

    private static boolean warnedUnknownMode;

    private TimerSettings() {
    }

    /** 配置里的原始参数（tick 或星球 id）。 */
    public static String modeId() {
        String raw = SweepRobConfig.TIMER_MODE.get();
        return raw == null || raw.isBlank() ? "earth" : raw.trim();
    }

    public static boolean isGameTick() {
        return "tick".equalsIgnoreCase(modeId());
    }

    /** 解析出的星球；无法识别时回退地球，并且只警告一次。 */
    public static PlanetClock planet() {
        PlanetClock planet = PlanetClock.byName(modeId());
        if (planet != null) {
            return planet;
        }
        if (!warnedUnknownMode) {
            warnedUnknownMode = true;
            SweepRob.LOGGER.warn("[sweep_rob] 配置里的 timerMode=\"{}\" 无法识别，按 earth 处理", modeId());
        }
        return PlanetClock.EARTH;
    }

    /** 当前生效的间隔（当地秒）。 */
    public static int localSeconds() {
        return Math.max(0, SweepRobConfig.INTERVAL_SECONDS.get());
    }

    /** 换算成现实秒。 */
    public static long realIntervalSeconds() {
        return Math.round(localSeconds() * planet().factor());
    }

    /** 换算成现实毫秒。 */
    public static long realIntervalMillis() {
        return planet().toRealMillis(localSeconds());
    }

    /** 写入配置并立即保存（命令用）。 */
    public static void set(String mode, int localSeconds) {
        SweepRobConfig.TIMER_MODE.set(mode);
        SweepRobConfig.INTERVAL_SECONDS.set(Math.max(0, localSeconds));
        SweepRobConfig.SPEC.save();
    }

    /** 只改间隔并保存。 */
    public static void setSeconds(int localSeconds) {
        SweepRobConfig.INTERVAL_SECONDS.set(Math.max(0, localSeconds));
        SweepRobConfig.SPEC.save();
    }
}
