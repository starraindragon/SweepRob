package com.xing_yu_dragon.sweeprob.dustbin;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 所有维度垃圾桶的合并视图：把各维度的槽位首尾相接成一个连续序列。
 *
 * <p>行布局：每个维度至少 3 行（27 格），超出部分按 9 格（一行）增长，
 * 因此整个序列的总槽数一定是 9 的倍数。
 */
public final class CombinedDustbinContainer implements Container {

    private final DustbinStorage storage;
    private final List<ResourceLocation> dimensions;
    private final int[] starts;
    private final int totalSlots;

    public CombinedDustbinContainer(DustbinStorage storage) {
        this.storage = storage;
        this.dimensions = new ArrayList<>(storage.dimensions());
        this.dimensions.sort(Comparator.comparing(ResourceLocation::toString));
        this.starts = new int[dimensions.size()];
        int offset = 0;
        for (int i = 0; i < dimensions.size(); i++) {
            starts[i] = offset;
            offset += storage.slots(dimensions.get(i)).size();
        }
        this.totalSlots = offset;
    }

    public List<ResourceLocation> dimensions() {
        return dimensions;
    }

    public int startOf(int dimensionIndex) {
        return starts[dimensionIndex];
    }

    public int slotsOf(int dimensionIndex) {
        return storage.slots(dimensions.get(dimensionIndex)).size();
    }

    /** 该槽位属于哪个维度（找不到返回 -1）。 */
    public int dimensionIndexOf(int globalSlot) {
        for (int i = dimensions.size() - 1; i >= 0; i--) {
            if (globalSlot >= starts[i]) {
                return i;
            }
        }
        return -1;
    }

    private int localIndex(int globalSlot) {
        int dim = dimensionIndexOf(globalSlot);
        if (dim < 0) {
            return -1;
        }
        int local = globalSlot - starts[dim];
        return local < slotsOf(dim) ? local : -1;
    }

    @Override
    public int getContainerSize() {
        return totalSlots;
    }

    @Override
    public boolean isEmpty() {
        for (ResourceLocation id : dimensions) {
            if (storage.slots(id).stream().anyMatch(stack -> !stack.isEmpty())) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        int dim = dimensionIndexOf(slot);
        int local = localIndex(slot);
        if (dim < 0 || local < 0) {
            return ItemStack.EMPTY;
        }
        return storage.slots(dimensions.get(dim)).get(local);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        int dim = dimensionIndexOf(slot);
        int local = localIndex(slot);
        if (dim < 0 || local < 0) {
            return ItemStack.EMPTY;
        }
        List<ItemStack> slots = storage.slots(dimensions.get(dim));
        ItemStack current = slots.get(local);
        if (current.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = current.split(amount);
        if (current.isEmpty()) {
            slots.set(local, ItemStack.EMPTY);
        }
        setChanged();
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        int dim = dimensionIndexOf(slot);
        int local = localIndex(slot);
        if (dim < 0 || local < 0) {
            return ItemStack.EMPTY;
        }
        List<ItemStack> slots = storage.slots(dimensions.get(dim));
        ItemStack current = slots.get(local);
        slots.set(local, ItemStack.EMPTY);
        return current;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        int dim = dimensionIndexOf(slot);
        int local = localIndex(slot);
        if (dim < 0 || local < 0) {
            return;
        }
        storage.slots(dimensions.get(dim)).set(local, stack);
        setChanged();
    }

    @Override
    public void setChanged() {
        storage.setDirty();
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void clearContent() {
        for (ResourceLocation id : dimensions) {
            List<ItemStack> slots = storage.slots(id);
            for (int i = 0; i < slots.size(); i++) {
                slots.set(i, ItemStack.EMPTY);
            }
        }
        setChanged();
    }
}
