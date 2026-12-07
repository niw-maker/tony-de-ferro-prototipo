package br.tonydeferro;

import java.util.EnumSet;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Mesa de engenharia: 4 blocos de comprimento por 3 de largura, onde a armadura fica deitada (veja docs/layout-mesa.png).
 * Cada bloco sabe a sua coluna (0 a 3, da cabeça para os pés) e a sua fileira (0 é a do fundo, 2 a mais perto de
 * quem colocou). O bloco principal, coluna 0 e fileira 0, guarda as peças montadas (regras em {@link Assembly}).
 */
final class WorkbenchBlock extends HorizontalDirectionalBlock implements EntityBlock {
    static final int COLUMNS = 4, ROWS = 3;
    static final IntegerProperty COL = IntegerProperty.create("col", 0, COLUMNS - 1);
    static final IntegerProperty ROW = IntegerProperty.create("row", 0, ROWS - 1);
    /** O bloco onde o jogador clica: a segunda coluna da fileira de perto. */
    private static final int PLACED_COL = 1, PLACED_ROW = ROWS - 1;
    /** Distância horizontal máxima (em blocos) entre um equipamento e a mesa; na altura, um bloco para cima ou para baixo. */
    static final int RANGE = 2;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 15, 16);

    WorkbenchBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(COL, PLACED_COL).setValue(ROW, PLACED_ROW));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, COL, ROW);
    }

    /** Quartos de volta (horário, visto de cima) da mesa virada para o norte até esta direção. */
    static int turns(Direction facing) {
        return switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    /** Deslocamento (x, z) em blocos de uma célula da mesa a partir do bloco principal. */
    static int[] offset(int col, int row, int turns) {
        int x = col, z = row;
        for (int i = 0; i < Math.floorMod(turns, 4); i++) {
            int old = x;
            x = -z;
            z = old;
        }
        return new int[] {x, z};
    }

    static BlockPos cell(BlockPos master, int col, int row, int turns) {
        var o = offset(col, row, turns);
        return master.offset(o[0], 0, o[1]);
    }

    static BlockPos master(BlockPos pos, BlockState state) {
        var o = offset(state.getValue(COL), state.getValue(ROW), turns(state.getValue(FACING)));
        return pos.offset(-o[0], 0, -o[1]);
    }

    static boolean isMaster(BlockState state) {
        return state.getValue(COL) == 0 && state.getValue(ROW) == 0;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // As peças montadas entram no formato de cada bloco, para dar para mirar e clicar em cada uma.
        var master = master(pos, state);
        if (!(level.getBlockEntity(master) instanceof WorkbenchBlockEntity bench) || bench.installed().isEmpty()) return SHAPE;
        int turns = turns(state.getValue(FACING));
        var o = offset(state.getValue(COL), state.getValue(ROW), turns);
        var shape = SHAPE;
        for (var area : Assembly.AREAS) {
            for (var slot : area.project().slots()) {
                if (!bench.has(area, slot)) continue;
                var b = area.place(slot.box()).rotate(turns).move(-o[0] * 16, -o[1] * 16);
                double x1 = Math.max(b.minX(), 0), z1 = Math.max(b.minZ(), 0), x2 = Math.min(b.maxX(), 16), z2 = Math.min(b.maxZ(), 16);
                if (x1 < x2 && z1 < z2) shape = Shapes.or(shape, Block.box(x1, b.minY(), z1, x2, b.maxY(), z2));
            }
        }
        return shape;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isMaster(state) ? new WorkbenchBlockEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        // Só o servidor esquenta e queima peças; o jogo do jogador calcula o calor por conta própria, só para mostrar.
        if (level.isClientSide || type != WorkshopBlocks.WORKBENCH_ENTITY.get()) return null;
        return (world, pos, blockState, entity) -> ((WorkbenchBlockEntity) entity).serverTick();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var facing = context.getHorizontalDirection();
        var level = context.getLevel();
        int turns = turns(facing);
        var master = context.getClickedPos().subtract(cell(BlockPos.ZERO, PLACED_COL, PLACED_ROW, turns));
        for (int col = 0; col < COLUMNS; col++) {
            for (int row = 0; row < ROWS; row++) {
                var pos = cell(master, col, row, turns);
                if (!level.getBlockState(pos).canBeReplaced(context) || !level.getWorldBorder().isWithinBounds(pos)) return null;
                // As peças montadas sobem acima do tampo: o espaço em cima da mesa precisa estar livre.
                if (!level.getBlockState(pos.above()).canBeReplaced(context)) return null;
            }
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;
        var master = master(pos, state);
        int turns = turns(state.getValue(FACING));
        for (int col = 0; col < COLUMNS; col++) {
            for (int row = 0; row < ROWS; row++) {
                if (col == state.getValue(COL) && row == state.getValue(ROW)) continue;
                level.setBlock(cell(master, col, row, turns), state.setValue(COL, col).setValue(ROW, row), Block.UPDATE_ALL);
            }
        }
        level.blockUpdated(pos, Blocks.AIR);
        state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                  BlockPos pos, BlockPos neighborPos) {
        // Se falta um vizinho que devia ser da mesa, este bloco também some: quebrar um pedaço quebra a mesa toda.
        if (direction.getAxis().isHorizontal()) {
            int turns = turns(state.getValue(FACING));
            for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                var o = offset(step[0], step[1], turns);
                if (o[0] != direction.getStepX() || o[1] != direction.getStepZ()) continue;
                int col = state.getValue(COL) + step[0], row = state.getValue(ROW) + step[1];
                if (col < 0 || col >= COLUMNS || row < 0 || row >= ROWS) break;
                boolean ok = neighbor.is(this) && neighbor.getValue(FACING) == state.getValue(FACING)
                        && neighbor.getValue(COL) == col && neighbor.getValue(ROW) == row;
                return ok ? state : Blocks.AIR.defaultBlockState();
            }
        }
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // O item sai só do bloco principal quando ele é destruído em cadeia; no criativo, ele some sem soltar nada.
        if (!level.isClientSide && player.isCreative() && !isMaster(state)) {
            var master = master(pos, state);
            var masterState = level.getBlockState(master);
            if (masterState.is(this)) {
                level.setBlock(master, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                level.levelEvent(player, 2001, master, Block.getId(masterState));
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        // As peças montadas não somem com a mesa: caem no chão.
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof WorkbenchBlockEntity bench) {
            bench.contents().forEach(stack -> Containers.dropItemStack(level, pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5, stack));
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        var stack = player.getItemInHand(hand);
        var item = itemId(stack);
        boolean part = Assembly.isPart(item);
        boolean repulsor = stack.getItem() instanceof RepulsorItem;
        if (!part && !repulsor && !stack.isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        var master = master(pos, state);
        if (!(level.getBlockEntity(master) instanceof WorkbenchBlockEntity bench)) return InteractionResult.PASS;
        // Ponto clicado nas coordenadas da mesa (em pixels, como se ela estivesse virada para o norte).
        int turns = turns(state.getValue(FACING));
        var local = hit.getLocation().subtract(master.getX(), master.getY(), master.getZ()).scale(16);
        var flat = Assembly.rotate(local.x, local.z, 4 - turns);
        if (repulsor) {
            putBack(level, bench, player, stack, flat[0], flat[1]);
        } else if (part) {
            install(level, master, bench, player, stack, item, flat[0], local.y, flat[1]);
        } else if (player.isShiftKeyDown()) {
            remove(level, master, bench, player, flat[0], local.y, flat[1]);
        } else {
            // Clicar num membro abre a visão de perto dele; na mesa vazia, mostra os equipamentos.
            var spot = Assembly.installedAt(bench.installed(), flat[0], local.y, flat[1]);
            if (spot != null && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                Network.openCloseUp(serverPlayer, master, spot.area());
            } else {
                showEquipment(level, master, state.getValue(FACING), player);
            }
        }
        return InteractionResult.CONSUME;
    }

    static String itemId(ItemStack stack) {
        var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return stack.isEmpty() || key == null ? "" : key.toString();
    }

    private static void install(Level level, BlockPos master, WorkbenchBlockEntity bench, Player player, ItemStack stack, String item,
                                double x, double y, double z) {
        var check = Assembly.place(bench.installed(), item, x, y, z);
        var name = stack.getHoverName();
        if (!check.ok()) {
            refuse(level, master, player, check, name);
            return;
        }
        bench.install(check.area(), check.slot());
        if (!player.getAbilities().instabuild) stack.shrink(1);
        player.displayClientMessage(Component.translatable("message.tonydeferro.assembly.installed", name)
                .withStyle(ChatFormatting.AQUA), true);
        level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, .8f, 1.3f);
    }

    private static void remove(Level level, BlockPos master, WorkbenchBlockEntity bench, Player player, double x, double y, double z) {
        var spot = Assembly.installedAt(bench.installed(), x, y, z);
        if (spot == null) return;
        var stack = WorkbenchBlockEntity.stack(spot.slot());
        // Puxar a estrutura com outras peças montadas tira o membro inteiro: o repulsor pronto vira item.
        var parts = bench.installed().get(spot.area().id());
        if (spot.slot() == spot.area().project().housing() && parts != null && parts.size() > 1) {
            if (parts.contains("clamp_left") || parts.contains("clamp_right")) {
                player.displayClientMessage(Component.translatable("message.tonydeferro.repulsor.clamped")
                        .withStyle(ChatFormatting.GOLD), true);
                level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, .5f, .7f);
                return;
            }
            var repulsor = RepulsorItem.of(spot.area(), bench.pack(spot.area()));
            player.displayClientMessage(Component.translatable("message.tonydeferro.repulsor.taken", repulsor.getHoverName())
                    .withStyle(ChatFormatting.AQUA), true);
            if (!player.getInventory().add(repulsor)) player.drop(repulsor, false);
            level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.BLOCKS, 1, 1);
            return;
        }
        // A placa e a bateria não saem do membro com componentes encaixados nelas.
        if (Assembly.hasPads(spot.slot(), bench.pads(spot.area()))) {
            player.displayClientMessage(Component.translatable("message.tonydeferro.board.has_parts", stack.getHoverName())
                    .withStyle(ChatFormatting.GOLD), true);
            level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, .5f, .7f);
            return;
        }
        // Peça com fio ou solda nos terminais (a bobina) também não sai: dessolde e tire o fio antes.
        var tied = new java.util.HashSet<>(bench.wiredPins(spot.area()));
        tied.addAll(bench.joints(spot.area()).keySet());
        for (var pin : tied) {
            var ref = Assembly.pinRef(pin);
            if (ref != null && ref.pad().builtIn() && ref.pad().host().equals(spot.slot().id())) {
                player.displayClientMessage(Component.translatable("message.tonydeferro.board.has_wires", stack.getHoverName())
                        .withStyle(ChatFormatting.GOLD), true);
                level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, .5f, .7f);
                return;
            }
        }
        var check = Assembly.canRemove(spot.area(), bench.installed().get(spot.area().id()), spot.slot());
        if (!check.ok()) {
            refuse(level, master, player, check, stack.getHoverName());
            return;
        }
        // Peça queimada sai da mesa, mas não volta para o inventário: vai para o lixo.
        boolean burnt = bench.broken(spot.area()).contains(spot.slot().id());
        bench.remove(spot.area(), spot.slot());
        player.displayClientMessage(Component.translatable(burnt ? "message.tonydeferro.assembly.discarded"
                : "message.tonydeferro.assembly.removed", stack.getHoverName()).withStyle(ChatFormatting.GRAY), true);
        if (!burnt && !player.getAbilities().instabuild && !player.getInventory().add(stack)) player.drop(stack, false);
        level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, .8f, 1.1f);
    }

    /** Põe um repulsor pronto de volta na mesa: na área vazia do mesmo tipo (manopla ou bota) mais perto do clique. */
    private static void putBack(Level level, WorkbenchBlockEntity bench, Player player, ItemStack stack, double x, double z) {
        var project = RepulsorItem.project(stack);
        Assembly.Area best = null;
        double bestDistance = Double.MAX_VALUE;
        for (var area : Assembly.AREAS) {
            if (area.project() != project || !bench.installed().getOrDefault(area.id(), Set.of()).isEmpty()) continue;
            var b = area.place(project.housing().box());
            double dx = (b.minX() + b.maxX()) / 2 - x, dz = (b.minZ() + b.maxZ()) / 2 - z;
            double distance = dx * dx + dz * dz;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = area;
            }
        }
        if (best == null) {
            player.displayClientMessage(Component.translatable("message.tonydeferro.repulsor.no_room", stack.getHoverName())
                    .withStyle(ChatFormatting.GOLD), true);
            return;
        }
        var name = stack.getHoverName();
        bench.unpack(best, RepulsorItem.limbTag(stack));
        if (!player.getAbilities().instabuild) stack.shrink(1);
        player.displayClientMessage(Component.translatable("message.tonydeferro.repulsor.placed", name)
                .withStyle(ChatFormatting.AQUA), true);
        level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, .8f, 1.1f);
    }

    /** Aviso do que impede a montagem: dá a pista sem dizer a ordem toda. */
    private static void refuse(Level level, BlockPos master, Player player, Assembly.Check check, Component name) {
        var other = check.other() == null ? Component.empty() : WorkbenchBlockEntity.stack(check.other()).getHoverName();
        var key = switch (check.problem()) {
            case NEEDS_HOUSING -> "needs_housing";
            case NOT_IN_PROJECT -> "not_in_project";
            case FULL -> "full";
            case COVERED -> "covered";
            case NO_SUPPORT -> "no_support";
            case HOLDS_OTHERS -> "holds_others";
            case NEEDS_HOST -> "needs_board";
            case SOLDERED, WIRED, PLUGGED -> "soldered";
            case NEEDS_PAD -> "needs_board";
            case OK -> throw new IllegalArgumentException();
        };
        player.displayClientMessage(Component.translatable("message.tonydeferro.assembly." + key, name, other)
                .withStyle(ChatFormatting.GOLD), true);
        level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, .5f, .7f);
    }

    private static void showEquipment(Level level, BlockPos master, Direction facing, Player player) {
        var found = equipmentNear(level, master, facing);
        var message = Component.translatable("message.tonydeferro.workbench.title").withStyle(ChatFormatting.WHITE);
        for (var kind : EquipmentBlock.Kind.values()) {
            var name = block(kind).getName();
            message.append("\n").append(found.contains(kind)
                    ? Component.translatable("message.tonydeferro.workbench.connected", name).withStyle(ChatFormatting.GREEN)
                    : Component.translatable("message.tonydeferro.workbench.missing", name).withStyle(ChatFormatting.RED));
        }
        player.displayClientMessage(message, false);
    }

    private static Block block(EquipmentBlock.Kind kind) {
        return switch (kind) {
            case SOLDERING_STATION -> WorkshopBlocks.SOLDERING_STATION.get();
            case HEAT_GUN -> WorkshopBlocks.HEAT_GUN.get();
            case POWER_SUPPLY -> WorkshopBlocks.POWER_SUPPLY.get();
            case TEST_CONSOLE -> WorkshopBlocks.TEST_CONSOLE.get();
        };
    }

    /** Equipamentos que estão perto de qualquer bloco da mesa. */
    static Set<EquipmentBlock.Kind> equipmentNear(Level level, BlockPos master, Direction facing) {
        var found = EnumSet.noneOf(EquipmentBlock.Kind.class);
        var far = cell(master, COLUMNS - 1, ROWS - 1, turns(facing));
        var min = new BlockPos(Math.min(master.getX(), far.getX()) - RANGE, master.getY() - 1, Math.min(master.getZ(), far.getZ()) - RANGE);
        var max = new BlockPos(Math.max(master.getX(), far.getX()) + RANGE, master.getY() + 1, Math.max(master.getZ(), far.getZ()) + RANGE);
        for (var pos : BlockPos.betweenClosed(min, max)) {
            if (level.getBlockState(pos).getBlock() instanceof EquipmentBlock equipment) found.add(equipment.kind);
        }
        return found;
    }

    /** Uma mesa perto o bastante deste ponto para ligar um equipamento, ou null. */
    static BlockPos findNear(Level level, BlockPos pos) {
        for (var candidate : BlockPos.betweenClosed(pos.offset(-RANGE, -1, -RANGE), pos.offset(RANGE, 1, RANGE))) {
            if (level.getBlockState(candidate).getBlock() instanceof WorkbenchBlock) return candidate.immutable();
        }
        return null;
    }

    @Mod.EventBusSubscriber(modid = TonyDeFerro.ID)
    public static final class Events {
        /** Tempo (ticks) para bater de novo e confirmar a quebra. */
        private static final int CONFIRM_TICKS = 100;
        /** A última mesa ou equipamento que cada jogador tentou quebrar, e quando. */
        private static final java.util.Map<java.util.UUID, BlockPos> lastTry = new java.util.HashMap<>();
        private static final java.util.Map<java.util.UUID, Long> lastTime = new java.util.HashMap<>();

        private Events() {}

        /**
         * A mesa e os equipamentos pedem duas pancadas: a primeira só avisa, e a quebra acontece se o jogador bater de
         * novo no mesmo lugar em até 5 segundos. Evita perder a montagem sem querer.
         */
        @SubscribeEvent
        public static void confirmBreak(BlockEvent.BreakEvent event) {
            var state = event.getState();
            if (!(state.getBlock() instanceof WorkbenchBlock) && !(state.getBlock() instanceof EquipmentBlock)) return;
            if (!(event.getLevel() instanceof Level level)) return;
            var player = event.getPlayer();
            var target = state.getBlock() instanceof WorkbenchBlock ? master(event.getPos(), state) : event.getPos();
            var id = player.getUUID();
            long now = level.getGameTime();
            Long when = lastTime.get(id);
            if (target.equals(lastTry.get(id)) && when != null && now - when <= CONFIRM_TICKS) {
                lastTry.remove(id);
                lastTime.remove(id);
                return;
            }
            event.setCanceled(true);
            lastTry.put(id, target.immutable());
            lastTime.put(id, now);
            player.displayClientMessage(Component.translatable("message.tonydeferro.workbench.confirm_break", state.getBlock().getName())
                    .withStyle(ChatFormatting.GOLD), true);
        }

        /** Nada de bloco em cima da mesa: ele atravessaria as peças montadas, que sobem acima do tampo. */

        @SubscribeEvent
        public static void blockAbove(BlockEvent.EntityPlaceEvent event) {
            if (!(event.getLevel().getBlockState(event.getPos().below()).getBlock() instanceof WorkbenchBlock)) return;
            event.setCanceled(true);
            if (event.getEntity() instanceof Player player) {
                player.displayClientMessage(Component.translatable("message.tonydeferro.workbench.blocked_above")
                        .withStyle(ChatFormatting.GOLD), true);
            }
        }
    }
}
