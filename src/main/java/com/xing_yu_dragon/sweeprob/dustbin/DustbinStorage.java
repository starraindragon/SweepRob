package com.xing_yu_dragon.sweeprob.dustbin;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 按维度分开的垃圾桶存储。
 *
 * <p>每个维度最少 {@link #MIN_SLOTS} 格；放满后按 {@link #GROW_STEP} 格（一行）增加。
 */
public final class DustbinStorage extends SavedData {

    public static final int MIN_SLOTS = 27;
    public static final int GROW_STEP = 9;
    private static final String DATA_NAME = "sweep_rob_dustbin";
    private static final String TAG_DIMENSIONS = "dimensions";
    private static final String TAG_ITEMS = "items";

    private final Map<ResourceLocation, List<ItemStack>> bins = new HashMap<>();

    public DustbinStorage() {
    }

    public static DustbinStorage get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(DustbinStorage::new, DustbinStorage::load, null), DATA_NAME);
    }

    private static DustbinStorage load(CompoundTag tag, HolderLookup.Provider provider) {
        DustbinStorage data = new DustbinStorage();
        ListTag dimensions = tag.getList(TAG_DIMENSIONS, Tag.TAG_COMPOUND);
        for (int i = 0; i < dimensions.size(); i++) {
            CompoundTag entry = dimensions.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(entry.getString("id"));
            if (id == null) {
                continue;
            }
            List<ItemStack> slots = new ArrayList<>();
            ListTag items = entry.getList(TAG_ITEMS, Tag.TAG_COMPOUND);
            for (int j = 0; j < items.size(); j++) {
                CompoundTag itemTag = items.getCompound(j);
                slots.add(itemTag.isEmpty() ? ItemStack.EMPTY
                        : ItemStack.parseOptional(provider, itemTag));
            }
            data.bins.put(id, slots);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag dimensions = new ListTag();
        bins.forEach((id, slots) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("id", id.toString());
            ListTag items = new ListTag();
            for (ItemStack stack : slots) {
                items.add(stack.isEmpty() ? new CompoundTag() : stack.save(provider));
            }
            entry.put(TAG_ITEMS, items);
            dimensions.add(entry);
        });
        tag.put(TAG_DIMENSIONS, dimensions);
        return tag;
    }

    /** 清空所有维度的垃圾桶（保留各维度最少格数）。 */
    public void clearAll() {
        for (ResourceLocation id : new ArrayList<>(bins.keySet())) {
            bins.put(id, emptyList(MIN_SLOTS));
        }
        setDirty();
    }

    /** 取出所有维度的物品并清空垃圾桶，返回取出的物品堆。 */
    public List<ItemStack> drainAll() {
        List<ItemStack> drained = new ArrayList<>();
        for (ResourceLocation id : new ArrayList<>(bins.keySet())) {
            List<ItemStack> slots = slots(id);
            for (int i = 0; i < slots.size(); i++) {
                ItemStack stack = slots.get(i);
                if (!stack.isEmpty()) {
                    drained.add(stack.copy());
                    slots.set(i, ItemStack.EMPTY);
                }
            }
        }
        setDirty();
        return drained;
    }

    /** 整理所有维度：合并同类、去掉空槽、按需收缩行数（最少 3 行）。 */
    public void normalizeAll() {
        for (ResourceLocation id : new ArrayList<>(bins.keySet())) {
            normalize(id);
        }
    }

    /** 整理单个维度。 */
    public void normalize(ResourceLocation dimension) {
        List<ItemStack> old = slots(dimension);

        // 1. 取出非空堆
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack stack : old) {
            if (!stack.isEmpty()) {
                merged.add(stack.copy());
            }
        }

        // 2. 合并同类
        for (int i = 0; i < merged.size(); i++) {
            ItemStack base = merged.get(i);
            if (base.isEmpty()) {
                continue;
            }
            for (int j = i + 1; j < merged.size(); j++) {
                ItemStack other = merged.get(j);
                if (other.isEmpty() || !ItemStack.isSameItemSameComponents(base, other)) {
                    continue;
                }
                int space = base.getMaxStackSize() - base.getCount();
                if (space <= 0) {
                    break;
                }
                int move = Math.min(space, other.getCount());
                base.grow(move);
                other.shrink(move);
                if (other.isEmpty()) {
                    merged.set(j, ItemStack.EMPTY);
                }
            }
        }

        // 3. 去掉空堆
        List<ItemStack> compact = new ArrayList<>();
        for (ItemStack stack : merged) {
            if (!stack.isEmpty()) {
                compact.add(stack);
            }
        }

        // 4. 行数：最少 3 行，超出部分按 9 格凑整
        int rows = Math.max(MIN_SLOTS / GROW_STEP, (compact.size() + GROW_STEP - 1) / GROW_STEP);
        int size = rows * GROW_STEP;

        List<ItemStack> normalized = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            normalized.add(i < compact.size() ? compact.get(i) : ItemStack.EMPTY);
        }

        bins.put(dimension, normalized);
        setDirty();
    }

    /** 已有数据的维度（按字符串排序，保证客户端/服务端一致）。 */
    public java.util.List<ResourceLocation> dimensions() {
        java.util.List<ResourceLocation> list = new ArrayList<>(bins.keySet());
        list.sort(java.util.Comparator.comparing(ResourceLocation::toString));
        return list;
    }

    /** 取某维度的槽位列表，最少 27 格。 */
    public List<ItemStack> slots(ResourceLocation dimension) {
        return bins.computeIfAbsent(dimension, id -> emptyList(MIN_SLOTS));
    }

    /** 把物品放进垃圾桶，必要时按行扩容。 */
    public void addItem(ResourceLocation dimension, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        List<ItemStack> slots = slots(dimension);

        // 先合并到同类堆
        ItemStack remaining = stack.copy();
        for (ItemStack slot : slots) {
            if (slot.isEmpty() || !ItemStack.isSameItemSameComponents(slot, remaining)) {
                continue;
            }
            int space = slot.getMaxStackSize() - slot.getCount();
            if (space <= 0) {
                continue;
            }
            int move = Math.min(space, remaining.getCount());
            slot.grow(move);
            remaining.shrink(move);
            if (remaining.isEmpty()) {
                setDirty();
                return;
            }
        }

        // 放到空槽；27 格之后每次扩一行
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).isEmpty()) {
                slots.set(i, remaining.copy());
                setDirty();
                return;
            }
        }
        for (int i = 0; i < GROW_STEP; i++) {
            slots.add(ItemStack.EMPTY);
        }
        slots.set(slots.size() - GROW_STEP, remaining.copy());
        setDirty();
    }

    /** 当前维度已占用的行数（最少 3 行）。 */
    public int rows(ResourceLocation dimension) {
        return Math.max(3, slots(dimension).size() / GROW_STEP);
    }

    private static List<ItemStack> emptyList(int size) {
        List<ItemStack> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(ItemStack.EMPTY);
        }
        return list;
    }
}
