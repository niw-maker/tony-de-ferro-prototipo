package br.tonydeferro;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A tela do traje: os quatro lugares (mãos e pés) em volta do boneco do jogador e o inventário embaixo. */
final class SuitMenu extends AbstractContainerMenu {
    /** Onde fica cada lugar do traje na tela (na ordem de {@link Suit.Part}). */
    static final int[][] SLOTS = {{34, 48}, {126, 48}, {44, 104}, {116, 104}};
    static final int INVENTORY_Y = 142;

    /** Do lado do jogador: os lugares ficam vazios até o servidor mandar o conteúdo. */
    SuitMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(Suit.Part.values().length));
    }

    SuitMenu(int id, Inventory inventory, Container suit) {
        super(WorkshopMenus.SUIT.get(), id);
        for (var part : Suit.Part.values()) {
            addSlot(new Slot(suit, part.ordinal(), SLOTS[part.ordinal()][0], SLOTS[part.ordinal()][1]) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return !stack.isEmpty() && part.fits(stack);
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_Y + row * 18));
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 8 + col * 18, INVENTORY_Y + 58));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var copy = stack.copy();
        int parts = Suit.Part.values().length;
        if (index < parts) {
            // Do traje para o inventário.
            if (!moveItemStackTo(stack, parts, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            // Do inventário para o lugar do lado dele, se estiver livre.
            var part = Suit.Part.of(stack);
            if (part == null || !moveItemStackTo(stack, part.ordinal(), part.ordinal() + 1, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}
