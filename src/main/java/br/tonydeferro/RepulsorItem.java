package br.tonydeferro;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * O repulsor pronto, tirado da mesa: o membro inteiro guardado no item (peças, componentes, soldas, fios, queimados e
 * carga da bateria). O de mão se segura na mão e dispara com o botão direito segurado; o de pé vai no lugar das botas.
 * Sem a placa (bateria direto na bobina), ele dispara sozinho enquanto estiver na mão ou no pé.
 */
final class RepulsorItem extends Item {
    final boolean boot;

    RepulsorItem(boolean boot) {
        super(new Item.Properties().stacksTo(1));
        this.boot = boot;
    }

    /** O repulsor de um membro que acabou de sair da mesa. */
    static ItemStack of(Assembly.Area area, CompoundTag limb) {
        var stack = new ItemStack(area.project() == Assembly.BOOT ? WorkshopItems.BOOT_REPULSOR.get() : WorkshopItems.GAUNTLET_REPULSOR.get());
        stack.getOrCreateTag().put("limb", limb);
        return stack;
    }

    static CompoundTag limbTag(ItemStack stack) {
        return stack.getOrCreateTag().getCompound("limb");
    }

    static Assembly.Project project(ItemStack stack) {
        return stack.getItem() instanceof RepulsorItem item && item.boot ? Assembly.BOOT : Assembly.GAUNTLET;
    }

    /** A área da mesa de onde ele saiu (esquerda ou direita). */
    static Assembly.Area area(ItemStack stack) {
        var area = Assembly.area(limbTag(stack).getString("area"));
        if (area != null && area.project() == project(stack)) return area;
        return Assembly.area(project(stack) == Assembly.BOOT ? "foot_left" : "hand_left");
    }

    /** O circuito guardado no item, com a fração que a placa manda para a bobina. */
    static Circuit.Limb limb(ItemStack stack, double command) {
        return WorkbenchBlockEntity.limbOf(limbTag(stack), command);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (boot || player.isShiftKeyDown()) {
            // Vestir no traje, no lugar do lado dele (o que estava lá vem para a mão).
            if (!level.isClientSide) player.setItemInHand(hand, Suit.wear((ServerPlayer) player, stack));
            player.playSound(net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_IRON, 1, 1);
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        // Repulsor de mão segurado: segurar o botão direito dispara.
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!level.isClientSide && entity instanceof ServerPlayer player) {
            WornRepulsor.tick(player, stack, WornRepulsor.Mount.held(player.getUsedItemHand()), true);
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof ServerPlayer player)) return;
        // Segurado (sem estar disparando): a bateria descarrega em espera e, sem placa, ele dispara sozinho. Vestido
        // no traje, quem cuida é o tick do traje.
        if (player.isUsingItem() && player.getUseItem() == stack) return;
        if (player.getMainHandItem() == stack) WornRepulsor.tick(player, stack, WornRepulsor.Mount.MAIN_HAND, false);
        else if (player.getOffhandItem() == stack) WornRepulsor.tick(player, stack, WornRepulsor.Mount.OFF_HAND, false);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        // A carga muda o tempo todo: sem isto, a mão ficaria abaixando e subindo a cada atualização.
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        var limb = limb(stack, Circuit.STANDBY);
        lines.add(Component.translatable("area.tonydeferro." + area(stack).id()).withStyle(ChatFormatting.GRAY));
        if (!limb.installed().contains(Assembly.BATTERY_SLOT)) {
            lines.add(Component.translatable("screen.tonydeferro.console.no_battery").withStyle(ChatFormatting.GRAY));
        } else if (limb.broken(Assembly.BATTERY_SLOT)) {
            lines.add(Component.translatable("screen.tonydeferro.console.battery_dead").withStyle(ChatFormatting.RED));
        } else {
            int percent = (int) Math.ceil(limb.charge() * 100);
            lines.add(Component.translatable("screen.tonydeferro.console.battery", percent)
                    .withStyle(percent > 50 ? ChatFormatting.GREEN : percent > 15 ? ChatFormatting.YELLOW : ChatFormatting.RED));
        }
        if (!limb.broken().isEmpty()) lines.add(Component.translatable("item.tonydeferro.repulsor.burnt").withStyle(ChatFormatting.RED));
        lines.add(Component.translatable(boot ? "item.tonydeferro.repulsor.hint_boot" : "item.tonydeferro.repulsor.hint_hand")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    var mc = Minecraft.getInstance();
                    renderer = new RepulsorItemRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
                }
                return renderer;
            }
        });
    }
}
