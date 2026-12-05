package com.xing_yu_dragon.sweeprob.tone;

import net.minecraft.server.MinecraftServer;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 从语气配置里随机抽一条文案。 */
public final class ToneLibrary {

    /** 提示类别。 */
    public enum Category {
        AFTER_SWEEP,
        NO_SANCTUM,
        PROTECTED,
        DISCARD,
        /** 计时设置完成时的提示，$1 = 换算后的地球秒数。 */
        TIMER_SET
    }

    private ToneLibrary() {
    }

    /** 按服务器当前语气抽一条并替换 $1。 */
    public static String message(MinecraftServer server, Category category, String amount) {
        Tone tone = ToneSavedData.get(server).tone();
        List<? extends String> lines = ToneConfig.lines(tone, category);
        if (lines.isEmpty()) {
            return "";
        }
        String template = lines.get(ThreadLocalRandom.current().nextInt(lines.size()));
        return template.replace("$1", amount);
    }
}
