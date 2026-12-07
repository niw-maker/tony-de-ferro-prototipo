package br.tonydeferro;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Bancada de engenharia e os equipamentos que se ligam a ela. */
final class WorkshopBlocks {
    static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, TonyDeFerro.ID);
    static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, TonyDeFerro.ID);

    static final RegistryObject<Block> WORKBENCH = BLOCKS.register("workbench", () -> new WorkbenchBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5f, 6).sound(SoundType.METAL)
                    .noOcclusion().pushReaction(PushReaction.BLOCK)));
    static final RegistryObject<BlockEntityType<WorkbenchBlockEntity>> WORKBENCH_ENTITY = BLOCK_ENTITIES.register("workbench",
            () -> BlockEntityType.Builder.of(WorkbenchBlockEntity::new, WORKBENCH.get()).build(null));
    static final RegistryObject<Block> SOLDERING_STATION = equipment("soldering_station", EquipmentBlock.Kind.SOLDERING_STATION);
    static final RegistryObject<Block> HEAT_GUN = equipment("heat_gun_station", EquipmentBlock.Kind.HEAT_GUN);
    static final RegistryObject<Block> POWER_SUPPLY = equipment("bench_power_supply", EquipmentBlock.Kind.POWER_SUPPLY);
    static final RegistryObject<Block> TEST_CONSOLE = equipment("test_console", EquipmentBlock.Kind.TEST_CONSOLE);

    private WorkshopBlocks() {}

    private static RegistryObject<Block> equipment(String name, EquipmentBlock.Kind kind) {
        return BLOCKS.register(name, () -> new EquipmentBlock(kind,
                BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1.5f).sound(SoundType.METAL).noOcclusion()));
    }
}
