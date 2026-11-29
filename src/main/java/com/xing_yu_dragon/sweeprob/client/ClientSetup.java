package com.xing_yu_dragon.sweeprob.client;

import com.xing_yu_dragon.sweeprob.SweepRob;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** 客户端注册：垃圾桶界面。 */
@EventBusSubscriber(modid = SweepRob.MODID, value = Dist.CLIENT)
public final class ClientSetup {

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(SweepRob.DUSTBIN_MENU.get(), DustbinScreen::new);
    }
}
