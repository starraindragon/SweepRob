package com.xing_yu_dragon.sweeprob;

import net.minecraft.SharedConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

import com.xing_yu_dragon.sweeprob.compat.SanctumCompat;
import com.xing_yu_dragon.sweeprob.dustbin.DustbinStorage;

import java.util.ArrayList;
import java.util.List;

/**
 * 基础清扫逻辑：定期清除所有维度的掉落物。
 *
 * <p>只做三件事：倒计时提示、清扫掉落物、清扫后提示。
 * 垃圾桶、黑名单、过载检测等后续再加。
 */
public final class Sweeper {

    private static int ticksRemain = 0;
    private static boolean sweepNow = false;
    /** 手动触发的倒计时剩余刻数，>0 时优先处理。 */
    private static int forcedCountdownTicks = 0;

    private Sweeper() {
    }

    /** 服务器启动时重置倒计时。 */
    public static void reset() {
        ticksRemain = intervalTicks();
        sweepNow = false;
        forcedCountdownTicks = 0;
    }

    /** 手动触发一次清扫，seconds 为 0 时立即执行。 */
    public static void requestClean(int seconds) {
        if (seconds <= 0) {
            sweepNow = true;
        } else {
            forcedCountdownTicks = seconds * SharedConstants.TICKS_PER_SECOND;
        }
    }

    /** 每个服务端 tick 调用（Post）。 */
    public static void tick(MinecraftServer server) {
        if (!SweepRobConfig.ENABLED.get()) {
            return;
        }
        // 继续把待投放物品吐到总站（576 个/t）
        SanctumCompat.tick(server);
        // 手动倒计时优先
        if (forcedCountdownTicks > 0) {
            forcedCountdownTicks--;
            if (forcedCountdownTicks % SharedConstants.TICKS_PER_SECOND == 0) {
                int seconds = forcedCountdownTicks / SharedConstants.TICKS_PER_SECOND;
                if (seconds >= 1) {
                    announceCountdown(server, seconds, 10);
                }
            }
            if (forcedCountdownTicks == 0) {
                ticksRemain = Math.max(intervalTicks(), 0);
                doSweep(server, true);
            }
            return;
        }
        if (sweepNow) {
            sweepNow = false;
            // 防止手动清扫后立刻又触发自动清扫
            ticksRemain = intervalTicks();
            doSweep(server, false);
            return;
        }
        int interval = intervalTicks();
        if (interval <= 0) {
            return;
        }
        if (ticksRemain <= 0) {
            ticksRemain = interval;
        }
        ticksRemain--;
        int seconds = ticksRemain / SharedConstants.TICKS_PER_SECOND;
        if (ticksRemain % SharedConstants.TICKS_PER_SECOND == 0) {
            announceCountdown(server, seconds, interval / SharedConstants.TICKS_PER_SECOND);
        }
        if (ticksRemain == 0) {
            doSweep(server, true);
            ticksRemain = interval;
        }
    }

    /** 执行一次清扫，返回清除的掉落物数量。 */
    public static int doSweep(MinecraftServer server) {
        return doSweep(server, false);
    }

    /**
     * 执行一次清扫。
     *
     * @param clearDustbin 倒计时触发的清扫会先清空垃圾桶，只保留本次清扫的物品
     */
    public static int doSweep(MinecraftServer server, boolean clearDustbin) {
        int count = 0;
        DustbinStorage storage = DustbinStorage.get(server);
        if (clearDustbin) {
            if (net.neoforged.fml.ModList.get().isLoaded("data_energistics")) {
                // 上一次投放还没完成 → 直接丢弃，避免无限堆积
                if (SanctumCompat.hasPending()) {
                    int discarded = SanctumCompat.discardPending();
                    SweepRob.LOGGER.info("[sweep_rob] 上次投放尚未完成，丢弃剩余 {} 个物品", discarded);
                    if (discarded > 0) {
                        String message = com.xing_yu_dragon.sweeprob.tone.ToneLibrary.message(server,
                                com.xing_yu_dragon.sweeprob.tone.ToneLibrary.Category.DISCARD,
                                String.valueOf(discarded));
                        if (!message.isBlank()) {
                            broadcast(server, Component.literal(message).withStyle(ChatFormatting.YELLOW));
                        }
                    }
                }
                // 先取出内容，等世界扫描结束后再按 576 个/t 投放
                SanctumCompat.queue(storage.drainAll());
            } else {
                storage.clearAll();
            }
        }
        for (ServerLevel level : server.getAllLevels()) {
            List<Entity> toRemove = new ArrayList<>();
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof ItemEntity itemEntity) {
                    storage.addItem(level.dimension().location(), itemEntity.getItem());
                    count += itemEntity.getItem().getCount();
                    toRemove.add(entity);
                }
            }
            toRemove.forEach(Entity::discard);
        }
        String message = com.xing_yu_dragon.sweeprob.tone.ToneLibrary.message(server,
                com.xing_yu_dragon.sweeprob.tone.ToneLibrary.Category.AFTER_SWEEP,
                String.valueOf(count));
        if (!message.isBlank()) {
            MutableComponent text = Component.literal(message);
            text.append(Component.literal(" [打开垃圾桶]").withStyle(style -> style
                    .withColor(ChatFormatting.GREEN)
                    .withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sweeprob dustbin"))
                    .withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                            net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                            Component.literal("点击查看被清扫的物品")))));
            broadcast(server, text);
        }
        SweepRob.LOGGER.info("[sweep_rob] 清扫完成，共清除 {} 个掉落物", count);
        // 清扫结束后开始投放垃圾桶内容（每次最多 576 个，剩余下个 tick 继续）
        SanctumCompat.tick(server);
        return count;
    }

    /** 在 60/30/15 秒以及最后 10 秒逐秒播报；颜色由绿渐变到红。 */
    private static void announceCountdown(MinecraftServer server, int seconds, int totalSeconds) {
        if (seconds <= 0) {
            return;
        }
        boolean special = seconds == 60 || seconds == 30 || seconds == 15;
        boolean lastTen = seconds <= 10;
        if (special || lastTen) {
            String text = SweepRobConfig.MESSAGE_BEFORE_SWEEP.get()
                    .replace("$1", String.valueOf(seconds));
            int color = countdownColor(seconds, totalSeconds);
            broadcast(server, Component.literal(text).withStyle(style -> style.withColor(color)));
        }
    }

    /** 剩余越多越绿（0x55FF55），越接近 0 越红（0xFF5555）。 */
    private static int countdownColor(int seconds, int totalSeconds) {
        // 以 60 秒为绿色起点：60s 绿 → 30s 黄 → 15s 橙 → 10s 以下红
        int anchor = Math.min(Math.max(totalSeconds, 1), 60);
        float ratio = Math.max(0.0F, Math.min(1.0F, seconds / (float) anchor));
        // 色相：0 = 红，1/3 = 绿
        float hue = ratio * (1.0F / 3.0F);
        return hsvToRgb(hue, 0.85F, 1.0F);
    }

    private static int hsvToRgb(float hue, float saturation, float value) {
        float h = (hue % 1.0F) * 6.0F;
        int sector = (int) Math.floor(h);
        float f = h - sector;
        float p = value * (1.0F - saturation);
        float q = value * (1.0F - saturation * f);
        float t = value * (1.0F - saturation * (1.0F - f));
        float r;
        float g;
        float b;
        switch (sector % 6) {
            case 0 -> { r = value; g = t; b = p; }
            case 1 -> { r = q; g = value; b = p; }
            case 2 -> { r = p; g = value; b = t; }
            case 3 -> { r = p; g = q; b = value; }
            case 4 -> { r = t; g = p; b = value; }
            default -> { r = value; g = p; b = q; }
        }
        int ri = Math.round(r * 255.0F);
        int gi = Math.round(g * 255.0F);
        int bi = Math.round(b * 255.0F);
        return (ri << 16) | (gi << 8) | bi;
    }

    private static int intervalTicks() {
        return SweepRobConfig.INTERVAL_SECONDS.get() * SharedConstants.TICKS_PER_SECOND;
    }

    private static void broadcast(MinecraftServer server, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        broadcast(server, Component.literal(text));
    }

    private static void broadcast(MinecraftServer server, Component component) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            // 用聊天栏发送，保证在日志里也能看到（方便服主排查）
            player.sendSystemMessage(component);
        }
    }
}
