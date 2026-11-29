package com.xing_yu_dragon.sweeprob.client;

import com.xing_yu_dragon.sweeprob.dustbin.DustbinMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** 垃圾桶界面：所有维度合并，每个维度一个标题行 + 若干槽位行。 */
public class DustbinScreen extends AbstractContainerScreen<DustbinMenu> {

    /** 左侧快捷按钮自己的滚动偏移。 */
    private int buttonScroll = 0;

    public DustbinScreen(DustbinMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 178;
        this.imageHeight = 222;
        this.inventoryLabelY = 127;
        this.titleLabelX = 8;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xFF1E1E1E);
        graphics.fill(x, y, x + imageWidth, y + 1, 0xFF5A5A5A);
        graphics.fill(x, y + imageHeight - 1, x + imageWidth, y + imageHeight, 0xFF5A5A5A);

        // 每个可见行：标题行画整条色带 + 维度名；槽位行画 9 个格子
        for (int row = 0; row < DustbinMenu.VISIBLE_ROWS; row++) {
            int globalRow = menu.getScrollRow() + row;
            DustbinMenu.Row info = menu.rowAt(globalRow);
            int rowY = y + DustbinMenu.TOP + row * DustbinMenu.ROW_HEIGHT;
            if (info == null) {
                continue;
            }
            if (info.isHeader()) {
                graphics.fill(x + 4, rowY, x + imageWidth - 4, rowY + 16, 0xFF2E2E2E);
                Component name = dimensionName(menu.getDimensions().get(info.dimension()).location());
                graphics.drawString(font, name, x + 8, rowY + 4, 0xFFE0E0E0, false);
            } else {
                for (int col = 0; col < 9; col++) {
                    int sx = x + DustbinMenu.LEFT + col * 18;
                    graphics.fill(sx, rowY, sx + 16, rowY + 16, 0xFF3A3A3A);
                }
            }
        }

        // 玩家背包底格
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int sx = x + DustbinMenu.LEFT + col * 18;
                int sy = y + 140 + row * DustbinMenu.ROW_HEIGHT;
                graphics.fill(sx, sy, sx + 16, sy + 16, 0xFF3A3A3A);
            }
        }
        for (int col = 0; col < 9; col++) {
            int sx = x + DustbinMenu.LEFT + col * 18;
            int sy = y + 198;
            graphics.fill(sx, sy, sx + 16, sy + 16, 0xFF3A3A3A);
        }

        // 滚动条
        int maxScroll = menu.getMaxScroll();
        if (maxScroll > 0) {
            int barX = x + imageWidth - 10;
            int barY = y + DustbinMenu.TOP;
            int barHeight = DustbinMenu.VISIBLE_ROWS * DustbinMenu.ROW_HEIGHT;
            graphics.fill(barX, barY, barX + 6, barY + barHeight, 0xFF2A2A2A);
            int thumbHeight = Math.max(12, barHeight * DustbinMenu.VISIBLE_ROWS
                    / Math.max(1, menu.getTotalRows()));
            int thumbY = barY + (barHeight - thumbHeight) * menu.getScrollRow() / maxScroll;
            graphics.fill(barX, thumbY, barX + 6, thumbY + thumbHeight, 0xFFB0B0B0);
        }

        drawJumpButtons(graphics, mouseX, mouseY);
    }

    /** 维度名：优先语言文件 dimension.namespace.path，没有则显示路径。 */
    private static Component dimensionName(String dimension) {
        ResourceLocation id = ResourceLocation.tryParse(dimension);
        if (id == null) {
            return Component.literal(dimension);
        }
        String key = "dimension." + id.getNamespace() + "." + id.getPath();
        return Component.translatableWithFallback(key, id.getPath());
    }

    /** 左侧快捷跳转按钮（原版维度排在最上面）。 */
    private java.util.List<Integer> jumpOrder() {
        java.util.List<Integer> order = new java.util.ArrayList<>();
        java.util.List<DustbinMenu.DimInfo> dims = menu.getDimensions();
        for (int i = 0; i < dims.size(); i++) {
            if ("minecraft:overworld".equals(dims.get(i).location())) {
                order.add(i);
            }
        }
        for (int i = 0; i < dims.size(); i++) {
            if (!"minecraft:overworld".equals(dims.get(i).location())) {
                order.add(i);
            }
        }
        return order;
    }

    /** 按钮宽度按文字宽度自适应。 */
    private int buttonWidth(Component name) {
        return (int) Math.ceil(font.width(name) * 0.7F) + 8;
    }

    private int buttonX(int width) {
        // 右对齐：按钮右边缘紧贴 UI 左边缘
        return leftPos - width - 2;
    }

    private int buttonY(int row) {
        // 与物品区顶部对齐
        return topPos + DustbinMenu.TOP + row * (BUTTON_H + 2);
    }

    /** 按钮列高度与 UI 上半部分（物品区）一致。 */
    private int buttonAreaHeight() {
        return DustbinMenu.VISIBLE_ROWS * DustbinMenu.ROW_HEIGHT;
    }

    /** 一屏能放下几个按钮。 */
    private int visibleButtons() {
        return Math.max(1, buttonAreaHeight() / (BUTTON_H + 2));
    }

    private int buttonMaxScroll() {
        return Math.max(0, jumpOrder().size() - visibleButtons());
    }

    /** 按钮列自己的滚动条。 */
    private void drawButtonScrollbar(GuiGraphics graphics) {
        int max = buttonMaxScroll();
        if (max <= 0) {
            return;
        }
        int x = leftPos - 5;
        int y = buttonY(0);
        int trackHeight = buttonAreaHeight();
        graphics.fill(x, y, x + 3, y + trackHeight, 0xFF2A2A2A);
        int thumbHeight = Math.max(12, trackHeight * visibleButtons()
                / Math.max(1, jumpOrder().size()));
        int thumbY = y + (trackHeight - thumbHeight) * buttonScroll / max;
        graphics.fill(x, thumbY, x + 3, thumbY + thumbHeight, 0xFFB0B0B0);
    }

    private void drawJumpButtons(GuiGraphics graphics, int mouseX, int mouseY) {
        java.util.List<Integer> order = jumpOrder();
        int visible = visibleButtons();
        int from = Math.min(buttonScroll, Math.max(0, order.size() - visible));
        for (int i = 0; i < visible && from + i < order.size(); i++) {
            int row = i;
            int dimIndex = order.get(from + i);
            Component name = dimensionName(menu.getDimensions().get(dimIndex).location());
            int width = buttonWidth(name);
            int bx = buttonX(width);
            int by = buttonY(row);
            boolean hover = mouseX >= bx && mouseX < bx + width && mouseY >= by && mouseY < by + BUTTON_H;
            graphics.fill(bx, by, bx + width, by + BUTTON_H, hover ? 0xFF4A6A5A : 0xFF2E3A34);
            graphics.fill(bx, by, bx + 1, by + BUTTON_H, 0xFF5A7A6A);
            graphics.pose().pushPose();
            graphics.pose().translate(bx + 2, by + 5, 0);
            graphics.pose().scale(0.7F, 0.7F, 1.0F);
            graphics.drawString(font, name, 0, 0, hover ? 0xFFFFFFFF : 0xFFD0D0D0, false);
            graphics.pose().popPose();
        }
        drawButtonScrollbar(graphics);
    }

    private static final int BUTTON_H = 18;

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            java.util.List<Integer> order = jumpOrder();
            int visible = visibleButtons();
            int from = Math.min(buttonScroll, Math.max(0, order.size() - visible));
            for (int i = 0; i < visible && from + i < order.size(); i++) {
                int dimIndex = order.get(from + i);
                int width = buttonWidth(dimensionName(menu.getDimensions().get(dimIndex).location()));
                int bx = buttonX(width);
                int by = buttonY(i);
                if (mouseX >= bx && mouseX < bx + width && mouseY >= by && mouseY < by + BUTTON_H) {
                    if (minecraft != null && minecraft.gameMode != null) {
                        minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                                DustbinMenu.JUMP_BASE + dimIndex);
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // 鼠标在左侧按钮列上：滚动按钮列表
        if (mouseX < leftPos) {
            int max = buttonMaxScroll();
            if (max <= 0) {
                return false;
            }
            if (scrollY > 0) {
                buttonScroll--;
            } else if (scrollY < 0) {
                buttonScroll++;
            } else {
                return false;
            }
            buttonScroll = Math.max(0, Math.min(max, buttonScroll));
            return true;
        }
        if (menu.getMaxScroll() <= 0) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (scrollY > 0) {
            if (minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
            }
            return true;
        }
        if (scrollY < 0) {
            if (minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1);
            }
            return true;
        }
        return false;
    }
}
