package com.xing_yu_dragon.sweeprob.client;

import com.xing_yu_dragon.sweeprob.dustbin.DustbinMenu;
import com.xing_yu_dragon.sweeprob.network.DustbinSyncPayload;

import net.minecraft.client.Minecraft;

/** 客户端处理：把服务端发来的垃圾桶快照写入当前打开的菜单容器。 */
public final class DustbinSyncClient {

    private DustbinSyncClient() {
    }

    public static void apply(DustbinSyncPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        if (minecraft.player.containerMenu instanceof DustbinMenu menu
                && menu.containerId == payload.containerId()) {
            menu.applySnapshot(payload.stacks());
        }
    }
}
