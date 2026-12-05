package com.xing_yu_dragon.sweeprob.tone;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 语气文案库配置：单独一个文件 {@code sweep_rob-tones.toml}。
 *
 * <p>每个语气一个 section，下面按提示类别各有一个字符串列表。
 */
public final class ToneConfig {

    public static final ModConfigSpec SPEC;
    private static final Map<Tone, Map<ToneLibrary.Category, ModConfigSpec.ConfigValue<List<? extends String>>>> VALUES =
            new EnumMap<>(Tone.class);

    private static final String ID_AFTER_SWEEP = "afterSweep";
    private static final String ID_NO_SANCTUM = "noSanctum";
    private static final String ID_PROTECTED = "protected";
    private static final String ID_DISCARD = "discard";
    private static final String ID_TIMER_SET = "timerSet";

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        for (Tone tone : Tone.values()) {
            builder.comment(tone.displayName() + " 语气的文案").push(tone.id());
            Map<ToneLibrary.Category, ModConfigSpec.ConfigValue<List<? extends String>>> byCategory =
                    new EnumMap<>(ToneLibrary.Category.class);

            byCategory.put(ToneLibrary.Category.AFTER_SWEEP, builder
                    .comment("清扫完成，$1 = 清除数量")
                    .defineListAllowEmpty(ID_AFTER_SWEEP, defaults(tone, ToneLibrary.Category.AFTER_SWEEP),
                            o -> o instanceof String));
            byCategory.put(ToneLibrary.Category.NO_SANCTUM, builder
                    .comment("没有工作中的维度解离总站，$1 = 清空数量")
                    .defineListAllowEmpty(ID_NO_SANCTUM, defaults(tone, ToneLibrary.Category.NO_SANCTUM),
                            o -> o instanceof String));
            byCategory.put(ToneLibrary.Category.PROTECTED, builder
                    .comment("总站无法解离的物品被清除，$1 = 数量")
                    .defineListAllowEmpty(ID_PROTECTED, defaults(tone, ToneLibrary.Category.PROTECTED),
                            o -> o instanceof String));
            byCategory.put(ToneLibrary.Category.DISCARD, builder
                    .comment("上次投放未完成、残余被丢弃，$1 = 数量")
                    .defineListAllowEmpty(ID_DISCARD, defaults(tone, ToneLibrary.Category.DISCARD),
                            o -> o instanceof String));
            byCategory.put(ToneLibrary.Category.TIMER_SET, builder
                    .comment("计时设置完成，$1 = 换算后的地球秒数")
                    .defineListAllowEmpty(ID_TIMER_SET, defaults(tone, ToneLibrary.Category.TIMER_SET),
                            o -> o instanceof String));

            VALUES.put(tone, byCategory);
            builder.pop();
        }

        SPEC = builder.build();
    }

    private ToneConfig() {
    }

    /** 取某语气某类别的文案列表（取不到返回空列表）。 */
    public static List<? extends String> lines(Tone tone, ToneLibrary.Category category) {
        Map<ToneLibrary.Category, ModConfigSpec.ConfigValue<List<? extends String>>> byCategory = VALUES.get(tone);
        if (byCategory == null) {
            return List.of();
        }
        ModConfigSpec.ConfigValue<List<? extends String>> value = byCategory.get(category);
        if (value == null) {
            return List.of();
        }
        try {
            List<? extends String> list = value.get();
            return list == null ? List.of() : list;
        } catch (Throwable ignored) {
            return List.of();
        }
    }

    /** 默认文案（首次生成配置文件时写入）。 */
    private static List<String> defaults(Tone tone, ToneLibrary.Category category) {
        return switch (tone) {
            case DEFAULT -> switch (category) {
                case AFTER_SWEEP -> List.of(
                        "[Sweep Rob] 本次清扫了 $1 个掉落物",
                        "[Sweep Rob] 地面上 $1 个掉落物已被扫进垃圾桶",
                        "[Sweep Rob] 又清走 $1 个掉落物，整洁多了",
                        "[Sweep Rob] $1 个掉落物进垃圾桶了，需要的话自己去翻",
                        "[Sweep Rob] 清扫完毕，$1 个掉落物被收走了");
                case NO_SANCTUM -> List.of(
                        "[Sweep Rob] 没有工作中的维度解离总站，已清空 $1 个待投放物品",
                        "[Sweep Rob] 找不到正在工作的总站，$1 个物品直接处理掉了",
                        "[Sweep Rob] 总站没在工作，$1 个待投放物品被清空");
                case PROTECTED -> List.of(
                        "[Sweep Rob] 有 $1 个物品总站无法解离，已直接清除",
                        "[Sweep Rob] $1 个物品被总站拒绝解离，直接处理掉了");
                case DISCARD -> List.of(
                        "[Sweep Rob] 上次投放未完成，剩余 $1 个物品已丢弃",
                        "[Sweep Rob] 上一轮还没投完，$1 个残留物品清掉了");
                case TIMER_SET -> List.of(
                        "当前设置的间隔换算后约为 $1 地球秒",
                        "已记下：换算后约 $1 地球秒一次");
            };
            case CATGIRL -> switch (category) {
                case AFTER_SWEEP -> List.of(
                        "[Sweep Rob] 清扫完毕喵~ 收走了 $1 个掉落物",
                        "[Sweep Rob] 地上的 $1 个掉落物都扫进垃圾桶了喵",
                        "[Sweep Rob] 又清理了 $1 个掉落物，主人真会弄乱喵",
                        "[Sweep Rob] $1 个掉落物被我收好啦喵~");
                case NO_SANCTUM -> List.of(
                        "[Sweep Rob] 总站没在工作喵，$1 个待投放物品只好清掉啦",
                        "[Sweep Rob] 找不到工作中的总站喵…$1 个物品直接处理掉了");
                case PROTECTED -> List.of(
                        "[Sweep Rob] $1 个物品总站咬不动喵，直接清掉啦");
                case DISCARD -> List.of(
                        "[Sweep Rob] 上回的 $1 个物品还没投完喵，先丢掉啦");
                case TIMER_SET -> List.of(
                        "间隔设好啦喵~换算后约 $1 地球秒");
            };
            case ONEE -> switch (category) {
                case AFTER_SWEEP -> List.of(
                        "[Sweep Rob] 清理完毕，$1 个掉落物已进垃圾桶",
                        "[Sweep Rob] 地面我扫干净了，$1 个掉落物在垃圾桶里",
                        "[Sweep Rob] 又是 $1 个掉落物，下次记得自己收好",
                        "[Sweep Rob] 这 $1 个掉落物，我替你收着了");
                case NO_SANCTUM -> List.of(
                        "[Sweep Rob] 总站不在工作状态，$1 个待投放物品我清掉了",
                        "[Sweep Rob] 没找到能用的总站，$1 个物品已处理");
                case PROTECTED -> List.of(
                        "[Sweep Rob] $1 个物品总站消化不了，直接清掉了");
                case DISCARD -> List.of(
                        "[Sweep Rob] 上一轮的 $1 个物品没投完，丢了");
                case TIMER_SET -> List.of(
                        "这个节奏我记下了，换算后约 $1 地球秒");
            };
            case SHOTA -> switch (category) {
                case AFTER_SWEEP -> List.of(
                        "[Sweep Rob] 清扫完啦！$1 个掉落物全收走了",
                        "[Sweep Rob] 嘿嘿，$1 个掉落物都进垃圾桶了",
                        "[Sweep Rob] 地面干净了，$1 个掉落物归我管",
                        "[Sweep Rob] $1 个掉落物收好咯~");
                case NO_SANCTUM -> List.of(
                        "[Sweep Rob] 总站好像没开工诶，$1 个物品我先清掉了",
                        "[Sweep Rob] 找不到工作中的总站啦，$1 个物品处理掉咯");
                case PROTECTED -> List.of(
                        "[Sweep Rob] 有 $1 个物品总站吃不下，我直接清掉啦");
                case DISCARD -> List.of(
                        "[Sweep Rob] 上次没投完的 $1 个物品，丢掉啦");
                case TIMER_SET -> List.of(
                        "记住啦！换算后约 $1 地球秒");
            };
        };
    }
}
