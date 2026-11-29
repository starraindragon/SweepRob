package com.xing_yu_dragon.sweeprob;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.xing_yu_dragon.sweeprob.dustbin.DustbinMenu;
import com.xing_yu_dragon.sweeprob.dustbin.DustbinStorage;
import com.xing_yu_dragon.sweeprob.tone.Tone;
import com.xing_yu_dragon.sweeprob.tone.ToneSavedData;

import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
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
