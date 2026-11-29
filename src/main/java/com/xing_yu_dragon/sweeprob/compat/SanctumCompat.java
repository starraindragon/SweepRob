package com.xing_yu_dragon.sweeprob.compat;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * 数据能源学联动（软依赖，只通过注册名识别，不引用它的类）。
 *
 * <p>清扫时把垃圾桶内容按 576 个/游戏刻投放到「维度解离总站」黑洞中心，
 * 只选工作中（active=true）的总站；总站黑洞无法吞噬的命名空间直接清除。
 */
public final class SanctumCompat {

    /** 维度解离总站中心方块的方块实体注册名。 */
    private static final String SANCTUM_BLOCK_ENTITY = "data_energistics:data_sanctum";
    /** 退路：每个玩家/出生点周围扫描的区块半径。 */
    private static final int SCAN_RADIUS = 16;
    /** 每游戏刻最多投放 576 个物品。 */
    private static final int ITEMS_PER_TICK = 576;

    /** 找到的总站：所在维度 + 中心方块坐标。 */
    public record Sanctum(ServerLevel level, BlockPos pos) {
    }

    private static Sanctum cached;

    /** 待投放的物品队列（分帧生成）。 */
    private static final List<ItemStack> pending = new ArrayList<>();

    private SanctumCompat() {
    }

    // ------------------------------------------------------------------
    // 待投放队列
    // ------------------------------------------------------------------

    public static void queue(List<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                pending.add(stack.copy());
            }
        }
    }

    public static boolean hasPending() {
        return !pending.isEmpty();
    }

    /** 丢弃尚未投放完的物品（下一次清扫开始时调用）。 */
    public static int discardPending() {
        int count = 0;
        for (ItemStack stack : pending) {
            count += stack.getCount();
        }
        pending.clear();
        return count;
    }

    /** 每个服务端 tick 推进投放。 */
    public static void tick(MinecraftServer server) {
        if (pending.isEmpty()) {
            return;
        }
        Sanctum sanctum = findSanctum(server);
        if (sanctum == null) {
            // 没有工作中的总站：直接清除
            int cleared = 0;
            for (ItemStack stack : pending) {
                cleared += stack.getCount();
            }
            pending.clear();
            if (cleared > 0) {
                com.xing_yu_dragon.sweeprob.SweepRob.LOGGER.warn(
                        "[sweep_rob] 没有工作中的维度解离总站，已直接清除 {} 个待投放物品", cleared);
                notify(server, com.xing_yu_dragon.sweeprob.tone.ToneLibrary.message(server,
                        com.xing_yu_dragon.sweeprob.tone.ToneLibrary.Category.NO_SANCTUM,
                        String.valueOf(cleared)));
            }
            return;
        }

        ServerLevel level = sanctum.level();
        BlockPos target = sanctum.pos().above(2);
        int budget = ITEMS_PER_TICK;
        int cleared = 0;
        Iterator<ItemStack> iterator = pending.iterator();
        while (iterator.hasNext() && budget > 0) {
            ItemStack stack = iterator.next();
            int move = Math.min(budget, stack.getCount());
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (isProtectedNamespace(itemId.getNamespace())) {
                // 总站黑洞不会吞噬这些物品，直接清除，避免堆在地上
                stack.shrink(move);
                cleared += move;
            } else {
                ItemStack dropped = stack.copy();
                dropped.setCount(move);
                spawn(level, target, dropped);
                stack.shrink(move);
            }
            budget -= move;
            if (stack.isEmpty()) {
                iterator.remove();
            }
        }
        if (cleared > 0) {
            com.xing_yu_dragon.sweeprob.SweepRob.LOGGER.info(
                    "[sweep_rob] 维度解离总站无法解离的 {} 个物品已直接清除", cleared);
            notify(server, com.xing_yu_dragon.sweeprob.tone.ToneLibrary.message(server,
                    com.xing_yu_dragon.sweeprob.tone.ToneLibrary.Category.PROTECTED,
                    String.valueOf(cleared)));
        }
    }

    /** 给所有玩家发一条系统提示。 */
    private static void notify(MinecraftServer server, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        Component component = Component.literal(text).withStyle(ChatFormatting.YELLOW);
        server.getPlayerList().getPlayers().forEach(player -> player.sendSystemMessage(component));
    }

    private static void spawn(ServerLevel level, BlockPos target, ItemStack stack) {
        double x = target.getX() + 0.5D + (level.random.nextDouble() - 0.5D) * 0.6D;
        double y = target.getY() + 0.2D;
        double z = target.getZ() + 0.5D + (level.random.nextDouble() - 0.5D) * 0.6D;
        ItemEntity entity = new ItemEntity(level, x, y, z, stack);
        entity.setDefaultPickUpDelay();
        level.addFreshEntity(entity);
    }

    // ------------------------------------------------------------------
    // 定位工作中的总站
    // ------------------------------------------------------------------

    public static Sanctum findSanctum(MinecraftServer server) {
        if (cached != null && isWorkingSanctum(cached.level(), cached.pos())) {
            return cached;
        }
        for (ServerLevel level : server.getAllLevels()) {
            BlockPos found = scanAllLoadedChunks(level);
            if (found != null) {
                cached = new Sanctum(level, found);
                return cached;
            }
        }
        return null;
    }

    /** 枚举该维度所有已加载（含强制加载）的区块。 */
    private static BlockPos scanAllLoadedChunks(ServerLevel level) {
        for (ChunkHolder holder : level.getChunkSource().chunkMap.visibleChunkMap.values()) {
            if (holder == null) {
                continue;
            }
            LevelChunk chunk = holder.getTickingChunk();
            if (chunk == null) {
                continue;
            }
            BlockPos found = scanChunk(chunk);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static BlockPos scanChunk(LevelChunk chunk) {
        for (var blockEntity : chunk.getBlockEntities().values()) {
            var id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType());
            if (id != null && SANCTUM_BLOCK_ENTITY.equals(id.toString())) {
                BlockPos pos = blockEntity.getBlockPos().immutable();
                if (isWorking((ServerLevel) chunk.getLevel(), pos)) {
                    return pos;
                }
            }
        }
        return null;
    }

    /** 退路：只扫描出生点与玩家附近的区块（区块枚举不可用时）。 */
    @SuppressWarnings("unused")
    private static BlockPos scanNearbyChunks(ServerLevel level) {
        Set<Long> visited = new HashSet<>();
        BlockPos spawn = level.getSharedSpawnPos();
        BlockPos found = scanArea(level, spawn.getX() >> 4, spawn.getZ() >> 4, visited);
        if (found != null) {
            return found;
        }
        for (ServerPlayer player : level.players()) {
            found = scanArea(level, player.chunkPosition().x, player.chunkPosition().z, visited);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static BlockPos scanArea(ServerLevel level, int centerChunkX, int centerChunkZ, Set<Long> visited) {
        for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx++) {
            for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz++) {
                int cx = centerChunkX + dx;
                int cz = centerChunkZ + dz;
                long key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
                if (!visited.add(key)) {
                    continue;
                }
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk != null) {
                    BlockPos found = scanChunk(chunk);
                    if (found != null) {
                        return found;
                    }
                }
            }
        }
        return null;
    }

    private static boolean isWorkingSanctum(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        var blockEntity = level.getBlockEntity(pos);
        if (blockEntity == null) {
            return false;
        }
        var id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType());
        return id != null && SANCTUM_BLOCK_ENTITY.equals(id.toString()) && isWorking(level, pos);
    }

    /** 方块状态里 active=true 视为工作中。 */
    private static boolean isWorking(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        for (var property : state.getProperties()) {
            if (property.getName().equals("active")
                    && property instanceof net.minecraft.world.level.block.state.properties.BooleanProperty bool
                    && Boolean.TRUE.equals(state.getValue(bool))) {
                return true;
            }
        }
        return false;
    }

    /** 与总站黑洞一致：这两个命名空间的物品不会被吞噬，直接清除。 */
    private static boolean isProtectedNamespace(String namespace) {
        return "ae2".equals(namespace) || "data_energistics".equals(namespace);
    }
}
