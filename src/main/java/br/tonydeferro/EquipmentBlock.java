package br.tonydeferro;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Equipamento de oficina: só funciona quando está perto de uma bancada de engenharia. */
final class EquipmentBlock extends HorizontalDirectionalBlock {
    enum Kind {
        SOLDERING_STATION(Block.box(3, 0, 3, 13, 11, 13)),
        HEAT_GUN(Block.box(3, 0, 2, 13, 8, 14)),
        POWER_SUPPLY(Block.box(2, 0, 3, 14, 8, 13)),
        TEST_CONSOLE(Block.box(2, 0, 2, 14, 10, 14));

        final VoxelShape shape;

        Kind(VoxelShape shape) {
            this.shape = shape;
        }
    }

    final Kind kind;

    EquipmentBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // A frente do equipamento fica virada para quem coloca.
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // As caixas são quase simétricas: servem para qualquer direção.
        return kind.shape;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide || !(placer instanceof Player player)) return;
        boolean linked = WorkbenchBlock.findNear(level, pos) != null;
        Component name = getName();
        player.displayClientMessage(linked
                ? Component.translatable("message.tonydeferro.equipment.linked", name).withStyle(ChatFormatting.AQUA)
                : Component.translatable("message.tonydeferro.equipment.no_bench", name, WorkbenchBlock.RANGE)
                        .withStyle(ChatFormatting.GOLD), true);
        if (linked) level.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.get(), SoundSource.BLOCKS, .6f, 1.6f);
    }
}
