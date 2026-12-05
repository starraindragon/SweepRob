package com.xing_yu_dragon.sweeprob;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.xing_yu_dragon.sweeprob.dustbin.DustbinMenu;
import com.xing_yu_dragon.sweeprob.dustbin.DustbinStorage;
import com.xing_yu_dragon.sweeprob.timer.PlanetClock;
import com.xing_yu_dragon.sweeprob.timer.TimerSettings;
import com.xing_yu_dragon.sweeprob.tone.Tone;
import com.xing_yu_dragon.sweeprob.tone.ToneLibrary;
import com.xing_yu_dragon.sweeprob.tone.ToneSavedData;

import net.minecraft.ChatFormatting;

import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import com.xing_yu_dragon.sweeprob.network.DustbinSyncPayload;

/** 模组事件入口：命令、服务器启动、每 tick 清扫。 */
public final class SweepRobEvents {

    private SweepRobEvents() {
    }

    /** 注册命令：/sweeprob clean <on|off>、/sweeprob dustbin */
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("sweeprob")
                .then(Commands.literal("clean")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("on").executes(context -> {
                            Sweeper.requestClean(10);
                            context.getSource().sendSuccess(
                                    () -> Component.literal("10 秒后开始清扫"), true);
                            return 1;
                        }))
                        .then(Commands.literal("off").executes(context -> {
                            int count = Sweeper.doSweep(context.getSource().getServer());
                            context.getSource().sendSuccess(
                                    () -> Component.literal("已立即清扫 " + count + " 个掉落物"), true);
                            return count;
                        })))
                .then(Commands.literal("timer")
                        .executes(context -> showTimer(context.getSource()))
                        .then(Commands.literal("interval")
                                .requires(source -> source.hasPermission(2))
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(0, 86400))
                                        .executes(context -> setTimerInterval(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "seconds")))))
                        .then(Commands.argument("mode", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    builder.suggest("tick");
                                    for (PlanetClock planet : PlanetClock.values()) {
                                        builder.suggest(planet.id());
                                        builder.suggest(planet.displayName());
                                    }
                                    return builder.buildFuture();
                                })
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> setTimerMode(context.getSource(),
                                        StringArgumentType.getString(context, "mode"), -1))
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(0, 86400))
                                        .executes(context -> setTimerMode(context.getSource(),
                                                StringArgumentType.getString(context, "mode"),
                                                IntegerArgumentType.getInteger(context, "seconds"))))))
                .then(Commands.literal("dustbin")
                        .executes(context -> openDustbin(context.getSource())))
                .then(Commands.literal("tone")
                        .executes(context -> showTone(context.getSource()))
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (Tone tone : Tone.values()) {
                                        builder.suggest(tone.id());
                                        builder.suggest(tone.displayName());
                                    }
                                    return builder.buildFuture();
                                })
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> setTone(context.getSource(),
                                        StringArgumentType.getString(context, "name"))))));
    }

    /** 查看当前语气。 */
    private static int showTone(CommandSourceStack source) {
        Tone tone = ToneSavedData.get(source.getServer()).tone();
        source.sendSuccess(() -> Component.literal("当前语气：" + tone.displayName()
                + "（" + tone.id() + "）"), false);
        return 1;
    }

    /** 切换语气。 */
    private static int setTone(CommandSourceStack source, String name) {
        Tone tone = Tone.byName(name);
        if (tone == null) {
            source.sendFailure(Component.literal("未知语气：" + name
                    + "，可用：default / catgirl / onee / shota"));
            return 0;
        }
        ToneSavedData.get(source.getServer()).setTone(tone);
        source.sendSuccess(() -> Component.literal("语气已切换为：" + tone.displayName()), true);
        return 1;
    }

    /** 查看当前计时方式与间隔（配置为唯一来源）。 */
    private static int showTimer(CommandSourceStack source) {
        String message;
        if (TimerSettings.isGameTick()) {
            message = "当前计时：游戏刻（tick）· 间隔 " + TimerSettings.localSeconds() + " 秒（"
                    + TimerSettings.localSeconds() * SharedConstants.TICKS_PER_SECOND
                    + " 游戏刻，来源：sweep_rob-common.toml）";
        } else {
            PlanetClock planet = TimerSettings.planet();
            message = "当前计时：" + planet.displayName() + "（" + planet.id() + "）· 当地 "
                    + TimerSettings.localSeconds() + " 秒 = 现实 " + TimerSettings.realIntervalSeconds()
                    + " 秒（1 当地秒 ≈ " + fmt(planet.factor())
                    + " 现实秒，来源：sweep_rob-common.toml）";
        }
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    /** 切换计时方式（tick 或星球）；seconds < 0 表示保持当前间隔。 */
    private static int setTimerMode(CommandSourceStack source, String name, int seconds) {
        boolean gameTick = "tick".equalsIgnoreCase(name);
        PlanetClock planet = gameTick ? null : PlanetClock.byName(name);
        if (!gameTick && planet == null) {
            source.sendFailure(Component.literal("未知计时方式：" + name
                    + "，可用：tick / earth / mars / moon / mercury / venus / jupiter / saturn / uranus / neptune"));
            return 0;
        }
        int interval = seconds >= 0 ? seconds : TimerSettings.localSeconds();
        TimerSettings.set(gameTick ? "tick" : planet.id(), interval);
        Sweeper.reset();
        String message;
        if (gameTick) {
            message = "计时方式已切换为：游戏刻（tick）· 间隔 " + interval
                    + " 秒 = " + interval * SharedConstants.TICKS_PER_SECOND
                    + " 游戏刻（已写回配置文件）";
        } else {
            long real = TimerSettings.realIntervalSeconds();
            message = "计时方式已切换为：" + planet.displayName() + "（" + planet.id() + "）· 当地 "
                    + interval + " 秒 = 现实 " + real + " 秒（1 当地秒 ≈ "
                    + fmt(planet.factor()) + " 现实秒）" + planetNote(real) + "（已写回配置文件）";
        }
        source.sendSuccess(() -> Component.literal(message), true);
        sendTimerTone(source);
        return 1;
    }

    /** 只改间隔（当前星球下的当地秒），计时方式不变。 */
    private static int setTimerInterval(CommandSourceStack source, int seconds) {
        TimerSettings.setSeconds(seconds);
        Sweeper.reset();
        String message;
        if (seconds <= 0) {
            message = "已关闭自动清扫（手动命令仍可用），倒计时已重置（已写回配置文件）";
        } else if (TimerSettings.isGameTick()) {
            message = "清扫间隔已设为 " + seconds + " 秒（"
                    + seconds * SharedConstants.TICKS_PER_SECOND + " 游戏刻），倒计时已重置（已写回配置文件）";
        } else {
            message = "清扫间隔已设为当地 " + seconds + " 秒（" + TimerSettings.planet().displayName()
                    + "）= 现实 " + TimerSettings.realIntervalSeconds() + " 秒"
                    + planetNote(TimerSettings.realIntervalSeconds()) + "，倒计时已重置（已写回配置文件）";
        }
        source.sendSuccess(() -> Component.literal(message), true);
        sendTimerTone(source);
        return 1;
    }

    /** 计时设置后的语气提示：$1 = 换算后的地球秒数（tick 模式即间隔秒数）。 */
    private static void sendTimerTone(CommandSourceStack source) {
        long earthSeconds = TimerSettings.isGameTick()
                ? TimerSettings.localSeconds()
                : TimerSettings.realIntervalSeconds();
        String message = ToneLibrary.message(source.getServer(),
                ToneLibrary.Category.TIMER_SET, String.valueOf(earthSeconds));
        if (message.isBlank()) {
            return;
        }
        source.sendSuccess(() -> Component.literal(message).withStyle(ChatFormatting.YELLOW), false);
    }

    private static String fmt(double factor) {
        return String.format(java.util.Locale.ROOT, "%.4f", factor);
    }

    /** 换算后超过一天时加一句彩蛋提示。 */
    private static String planetNote(long realSeconds) {
        if (realSeconds >= 86400L) {
            return "（≈ " + (realSeconds / 86400L) + " 个地球日，下个世纪见）";
        }
        return "";
    }

    /** 打开所有维度的垃圾桶。 */
    private static int openDustbin(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        // 纯服务端安装时，原版客户端没有我们的界面与同步通道
        if (!player.connection.hasChannel(DustbinSyncPayload.TYPE)) {
            source.sendFailure(Component.literal("你的客户端没有安装 Sweep Rob，无法打开垃圾桶界面"));
            return 0;
        }
        DustbinStorage storage = DustbinStorage.get(player.getServer());
        // 确保所有已加载维度都至少出现在列表里（各自 27 格）
        for (var level : player.getServer().getAllLevels()) {
            storage.slots(level.dimension().location());
        }
        var dimensions = storage.dimensions();
        player.openMenu(
                new SimpleMenuProvider(
                        (id, inventory, p) -> new DustbinMenu(id, inventory),
                        Component.literal("垃圾桶")),
                buf -> {
                    buf.writeVarInt(dimensions.size());
                    for (var id : dimensions) {
                        buf.writeUtf(id.toString());
                        buf.writeVarInt(storage.rows(id));
                    }
                });
        // 打开后立即同步全部内容，滚动时不会出现空行
        if (player.containerMenu instanceof DustbinMenu menu) {
            PacketDistributor.sendToPlayer(player, new DustbinSyncPayload(menu.containerId, menu.snapshot()));
        }
        return 1;
    }

    /** 服务器启动/切换世界时重置倒计时。 */
    public static void onServerStarted(ServerStartedEvent event) {
        Sweeper.reset();
    }

    /** 每个服务端 tick 结束时检查清扫。 */
    public static void onServerTick(ServerTickEvent.Post event) {
        Sweeper.tick(event.getServer());
    }
}
