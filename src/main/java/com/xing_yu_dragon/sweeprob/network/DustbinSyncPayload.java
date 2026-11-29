package com.xing_yu_dragon.sweeprob.network;

import com.xing_yu_dragon.sweeprob.SweepRob;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** 打开垃圾桶时把全部内容一次性同步给客户端，保证滚动时不会看到空行。 */
public record DustbinSyncPayload(int containerId, List<ItemStack> stacks)
        implements CustomPacketPayload {

    public static final Type<DustbinSyncPayload> TYPE =
            new Type<>(SweepRob.id("dustbin_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DustbinSyncPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, DustbinSyncPayload::containerId,
                    ItemStack.OPTIONAL_LIST_STREAM_CODEC, DustbinSyncPayload::stacks,
                    DustbinSyncPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
