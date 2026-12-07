package br.tonydeferro;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * A aba do traje: um painel escuro com detalhes vermelho e dourado, o jogador no meio (seguindo o mouse) e um lugar
 * para cada membro em volta dele (as mãos dos lados, os pés embaixo), com o nome e a bateria de cada um.
 */
final class SuitScreen extends AbstractContainerScreen<SuitMenu> {
    private static final int RED = 0xFFA82424, GOLD = 0xFFD6AA3C, PANEL = 0xF01A1D22, FRAME = 0xFF3A3F47;

    SuitScreen(SuitMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 224;
        inventoryLabelY = SuitMenu.INVENTORY_Y - 11;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        graphics.fill(x - 2, y - 2, x + imageWidth + 2, y + imageHeight + 2, GOLD);
        graphics.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        graphics.fill(x, y + 14, x + imageWidth, y + 16, RED);
        // O jogador no meio, olhando para o mouse.
        graphics.fill(x + 60, y + 20, x + 116, y + 100, 0xFF101216);
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x + 88, y + 96, 34, x + 88 - mouseX, y + 50 - mouseY,
                minecraft.player);
        String[] names = {"screen.tonydeferro.suit.hand_right", "screen.tonydeferro.suit.hand_left",
                "screen.tonydeferro.suit.foot_right", "screen.tonydeferro.suit.foot_left"};
        for (var part : Suit.Part.values()) {
            int sx = x + SuitMenu.SLOTS[part.ordinal()][0], sy = y + SuitMenu.SLOTS[part.ordinal()][1];
            graphics.fill(sx - 2, sy - 2, sx + 18, sy + 18, menu.getSlot(part.ordinal()).hasItem() ? GOLD : RED);
            graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xFF24282E);
            var label = Component.translatable(names[part.ordinal()]);
            boolean foot = part == Suit.Part.FOOT_LEFT || part == Suit.Part.FOOT_RIGHT;
            int lx = sx + 8;
            int ly = foot ? sy + 19 : sy - 11;
            graphics.drawCenteredString(font, label, lx, ly, 0xD8DDE2);
            var stack = menu.getSlot(part.ordinal()).getItem();
            if (stack.getItem() instanceof RepulsorItem && !foot) {
                var limb = RepulsorItem.limb(stack, Circuit.STANDBY);
                graphics.drawCenteredString(font, (int) Math.ceil(limb.charge() * 100) + "%", lx, sy + 20, 0x90F0A0);
            }
        }
        for (int i = 0; i < 36; i++) {
            var slot = menu.getSlot(Suit.Part.values().length + i);
            graphics.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, FRAME);
            graphics.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xFF24282E);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, GOLD & 0xFFFFFF, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xB8C4CC, false);
    }
}
