package com.xing_yu_dragon.sweeprob.dustbin;

import com.xing_yu_dragon.sweeprob.SweepRob;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import com.xing_yu_dragon.sweeprob.network.DustbinSyncPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * 垃圾桶界面：所有维度拼在一个列表里。
 *
 * <p>每个维度先占一个「标题行」，下面再接它的槽位行；
 * 每个维度最少 3 行（27 格），超出后按 9 格增长。
 */
public final class DustbinMenu extends AbstractContainerMenu {

    public static final int VISIBLE_ROWS = 6;
    public static final int ROW_HEIGHT = 18;
    public static final int LEFT = 8;
    public static final int TOP = 18;

    /** 维度显示信息：资源位置 + 槽位行数。 */
    public record DimInfo(String location, int rows) {
    }

    /** 全局行：标题行（slotRow=-1）或槽位行。 */
    public record Row(int dimension, int slotRow) {
        public boolean isHeader() {
            return slotRow < 0;
        }
    }

    private final Container container;
    private final ContainerData data;
    private final List<DimInfo> dimensions;
    private final boolean clientSide;
    /** 客户端渲染使用的完整快照（避免动态索引与逐槽同步错位）。 */
    private final List<ItemStack> clientSnapshot = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final int[] dimensionStart;

    /** 服务端构造。 */
    public DustbinMenu(int id, Inventory inventory) {
        this(id, inventory, buildServerDimensions(inventory), false);
    }

    /** 客户端构造（网络同步用）。 */
    public DustbinMenu(int id, Inventory inventory, FriendlyByteBuf buf) {
        this(id, inventory, readClientDimensions(buf), true);
    }

    /** 供 MenuType 使用的网络工厂。 */
    public static DustbinMenu fromNetwork(int id, Inventory inventory, FriendlyByteBuf buf) {
        return new DustbinMenu(id, inventory, buf);
    }

    private DustbinMenu(int id, Inventory inventory, List<DimInfo> dimensions, boolean clientSide) {
        super(SweepRob.DUSTBIN_MENU.get(), id);
        this.dimensions = dimensions;
        this.clientSide = clientSide;

        int totalSlots = 0;
        for (DimInfo info : dimensions) {
            totalSlots += info.rows() * 9;
        }
        this.container = createContainer(inventory, totalSlots);

        this.dimensionStart = new int[dimensions.size()];
        int slotOffset = 0;
        for (int i = 0; i < dimensions.size(); i++) {
            dimensionStart[i] = slotOffset;
            slotOffset += dimensions.get(i).rows() * 9;
            rows.add(new Row(i, -1));
            for (int r = 0; r < dimensions.get(i).rows(); r++) {
                rows.add(new Row(i, r));
            }
        }

        this.data = new SimpleContainerData(2);
        this.data.set(0, 0);
        this.data.set(1, rows.size());
        this.addDataSlots(this.data);

        for (int i = 0; i < VISIBLE_ROWS * 9; i++) {
            int row = i / 9;
            int col = i % 9;
            this.addSlot(new DynamicSlot(container, i, LEFT + col * 18, TOP + row * ROW_HEIGHT));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9,
                        LEFT + col * 18, 140 + row * ROW_HEIGHT));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, LEFT + col * 18, 198));
        }
    }

    private static Container createContainer(Inventory inventory, int totalSlots) {
        if (inventory.player.getServer() == null) {
            return new SimpleContainer(totalSlots);
        }
        return new CombinedDustbinContainer(DustbinStorage.get(inventory.player.getServer()));
    }

    private static List<DimInfo> buildServerDimensions(Inventory inventory) {
        DustbinStorage storage = DustbinStorage.get(inventory.player.getServer());
        for (var level : inventory.player.getServer().getAllLevels()) {
            storage.slots(level.dimension().location());
        }
        // 打开前整理：合并同类、去掉空行（东西被拿完时自动收缩回 3 行）
        storage.normalizeAll();
        List<DimInfo> list = new ArrayList<>();
        for (var id : storage.dimensions()) {
            list.add(new DimInfo(id.toString(), storage.rows(id)));
        }
        return list;
    }

    private static List<DimInfo> readClientDimensions(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<DimInfo> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new DimInfo(buf.readUtf(), buf.readVarInt()));
        }
        return list;
    }

    public List<DimInfo> getDimensions() {
        return dimensions;
    }

    /** 服务端：当前全部内容（含标题行占位外的槽位）。 */
    public List<ItemStack> snapshot() {
        List<ItemStack> list = new ArrayList<>(container.getContainerSize());
        for (int i = 0; i < container.getContainerSize(); i++) {
            list.add(container.getItem(i).copy());
        }
        return list;
    }

    /** 客户端：应用服务端快照。 */
    public void applySnapshot(List<ItemStack> stacks) {
        int size = container.getContainerSize();
        clientSnapshot.clear();
        for (int i = 0; i < size; i++) {
            ItemStack stack = i < stacks.size() ? stacks.get(i) : ItemStack.EMPTY;
            clientSnapshot.add(stack);
            container.setItem(i, stack);
        }
    }

    /** 服务端：把当前内容同步给客户端。 */
    private void syncTo(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer,
                    new DustbinSyncPayload(containerId, snapshot()));
        }
    }

    @Override
    public void clicked(int slotId, int button, ClickType input, Player player) {
        super.clicked(slotId, button, input, player);
        if (!clientSide) {
            syncTo(player);
        }
    }

    public int getScrollRow() {
        return data.get(0);
    }

    public int getTotalRows() {
        return data.get(1);
    }

    public int getMaxScroll() {
        return Math.max(0, getTotalRows() - VISIBLE_ROWS);
    }

    /** 全局行信息；越界返回 null。 */
    public Row rowAt(int globalRow) {
        return globalRow >= 0 && globalRow < rows.size() ? rows.get(globalRow) : null;
    }

    /** 槽位行对应的全局槽位索引；标题行返回 -1。 */
    private int realSlotIndex(int globalRow, int column) {
        Row row = rowAt(globalRow);
        if (row == null || row.isHeader()) {
            return -1;
        }
        return dimensionStart[row.dimension()] + row.slotRow() * 9 + column;
    }

    /** 快捷跳转按钮的 id 基址：id - JUMP_BASE = 维度索引。 */
    public static final int JUMP_BASE = 100;

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id >= JUMP_BASE) {
            return jumpToDimension(id - JUMP_BASE);
        }
        int row = getScrollRow();
        if (id == 0) {
            row--;
        } else if (id == 1) {
            row++;
        } else {
            return false;
        }
        data.set(0, Math.max(0, Math.min(getMaxScroll(), row)));
        return true;
    }

    /** 滚到指定维度的第一行（标题行）。 */
    private boolean jumpToDimension(int dimension) {
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (row.dimension() == dimension && row.isHeader()) {
                data.set(0, Math.max(0, Math.min(getMaxScroll(), i)));
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < VISIBLE_ROWS * 9) {
            // 垃圾桶 -> 玩家背包
            if (!moveItemStackTo(stack, VISIBLE_ROWS * 9, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // 玩家背包 -> 垃圾桶（直接写入底层容器，不受可见窗口限制）
            if (!insertIntoDustbin(stack)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (!clientSide) {
            syncTo(player);
        }
        return copy;
    }

    /** 把物品塞进垃圾桶容器（先合并同类，再找空槽）。 */
    private boolean insertIntoDustbin(ItemStack stack) {
        int size = container.getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack existing = container.getItem(i);
            if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, stack)) {
                continue;
            }
            int space = existing.getMaxStackSize() - existing.getCount();
            if (space <= 0) {
                continue;
            }
            int move = Math.min(space, stack.getCount());
            existing.grow(move);
            stack.shrink(move);
            container.setItem(i, existing);
            if (stack.isEmpty()) {
                return true;
            }
        }
        if (stack.isEmpty()) {
            return true;
        }
        for (int i = 0; i < size; i++) {
            if (container.getItem(i).isEmpty()) {
                container.setItem(i, stack.copy());
                stack.setCount(0);
                return true;
            }
        }
        return stack.isEmpty();
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    /** 可见槽位 → 全局索引（标题行为空）。 */
    private final class DynamicSlot extends Slot {
        private final int visibleIndex;

        DynamicSlot(Container container, int visibleIndex, int x, int y) {
            super(container, visibleIndex, x, y);
            this.visibleIndex = visibleIndex;
        }

        private int realIndex() {
            return realSlotIndex(getScrollRow() + visibleIndex / 9, visibleIndex % 9);
        }

        private boolean exists() {
            return realIndex() >= 0 && realIndex() < container.getContainerSize();
        }

        @Override
        public int getContainerSlot() {
            return Math.max(0, realIndex());
        }

        @Override
        public ItemStack getItem() {
            int index = realIndex();
            if (index < 0) {
                return ItemStack.EMPTY;
            }
            if (clientSide) {
                return index < clientSnapshot.size() ? clientSnapshot.get(index) : ItemStack.EMPTY;
            }
            return index < container.getContainerSize() ? container.getItem(index) : ItemStack.EMPTY;
        }

        @Override
        public void set(ItemStack stack) {
            if (exists()) {
                container.setItem(realIndex(), stack);
            }
        }

        @Override
        public ItemStack remove(int amount) {
            return exists() ? container.removeItem(realIndex(), amount) : ItemStack.EMPTY;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return exists();
        }

        @Override
        public boolean hasItem() {
            return !getItem().isEmpty();
        }

        @Override
        public boolean isActive() {
            return exists();
        }

        @Override
        public int getMaxStackSize() {
            return 64;
        }
    }
}
