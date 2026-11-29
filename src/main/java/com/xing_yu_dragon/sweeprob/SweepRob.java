package com.xing_yu_dragon.sweeprob;

import com.xing_yu_dragon.sweeprob.dustbin.DustbinMenu;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import com.xing_yu_dragon.sweeprob.network.DustbinSyncPayload;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sweep Rob —— 模组入口。
 *
 * <p>基础版本：定时清除掉落物 + 按维度分开的垃圾桶 + 手动清扫命令。
 */
@Mod(SweepRob.MODID)
public class SweepRob {

    public static final String MODID = "sweep_rob";
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<DustbinMenu>> DUSTBIN_MENU =
            MENUS.register("dustbin",
                    () -> IMenuTypeExtension.create(
                            (id, inventory, buf) -> new DustbinMenu(id, inventory, buf)));

    public SweepRob(IEventBus modEventBus, ModContainer container) {
        MENUS.register(modEventBus);
        container.registerConfig(ModConfig.Type.COMMON, SweepRobConfig.SPEC);
        // 语气文案库单独一个文件，方便服主直接改
        container.registerConfig(ModConfig.Type.COMMON,
                com.xing_yu_dragon.sweeprob.tone.ToneConfig.SPEC, "sweep_rob-tones.toml");

        modEventBus.addListener((RegisterPayloadHandlersEvent event) ->
                event.registrar("1").playToClient(
                        DustbinSyncPayload.TYPE,
                        DustbinSyncPayload.CODEC,
                        (payload, context) -> context.enqueueWork(() ->
                                com.xing_yu_dragon.sweeprob.client.DustbinSyncClient.apply(payload))));

        NeoForge.EVENT_BUS.addListener(SweepRobEvents::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(SweepRobEvents::onServerStarted);
        NeoForge.EVENT_BUS.addListener(SweepRobEvents::onServerTick);

        LOGGER.info("[sweep_rob] 已加载");
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
