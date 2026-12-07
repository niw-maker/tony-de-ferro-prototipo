package br.tonydeferro;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Bancada, equipamentos, peças, consumíveis e ferramentas de mão do protótipo dos repulsores.
 * Por enquanto são itens simples: o comportamento de cada um chega nas etapas seguintes.
 * Nomes e ícones vêm de ferramentas/gerar_itens.py, que precisa listar os mesmos ids.
 */
final class WorkshopItems {
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, TonyDeFerro.ID);

    /** Um item da oficina e quantos dele o kit de testes entrega. */
    record Entry(RegistryObject<Item> item, int kit) {}

    static final List<Entry> ALL = new ArrayList<>();

    // Bancada e equipamentos (blocos).
    static final Entry WORKBENCH = block("workbench", WorkshopBlocks.WORKBENCH);
    static final Entry SOLDERING_STATION = block("soldering_station", WorkshopBlocks.SOLDERING_STATION);
    static final Entry HEAT_GUN = block("heat_gun_station", WorkshopBlocks.HEAT_GUN);
    static final Entry POWER_SUPPLY = block("bench_power_supply", WorkshopBlocks.POWER_SUPPLY);
    static final Entry TEST_CONSOLE = block("test_console", WorkshopBlocks.TEST_CONSOLE);

    // Peças do repulsor (o da mão e o do pé usam carcaças diferentes; o resto é compartilhado).
    static final Entry HAND_HOUSING = part("hand_repulsor_housing", 2);
    static final Entry FOOT_HOUSING = part("foot_repulsor_housing", 2);
    static final Entry COIL = part("repulsor_coil", 4);
    static final Entry STABILIZER = part("stabilizer", 4);
    static final Entry EMITTER = part("emitter_lens", 4);
    static final Entry HEAT_SINK = part("heat_sink", 4);
    static final Entry FAN = part("cooling_fan", 4);
    static final Entry BOARD = part("control_board", 4);
    static final Entry CHIP = part("controller_chip", 4);
    static final Entry CAPACITOR = part("capacitor", 16);
    static final Entry CONNECTOR = part("connector", 16);
    static final Entry PLUG = part("wire_plug", 16);
    static final Entry BATTERY = part("battery_cell", 4);
    static final Entry CLAMP = part("mounting_clamp", 8);
    static final Entry FINGERS = part("finger_assembly", 2);
    static final Entry FOREARM_PLATE = part("forearm_plate", 2);
    static final Entry BOOT_SHELL = part("boot_shell", 2);
    static final Entry SHIN_PLATE = part("shin_plate", 2);

    // Consumíveis da bancada.
    static final Entry SOLDER = supply("solder_wire", 64);
    static final Entry FLUX = supply("solder_flux", 16);
    static final Entry WIRE = supply("copper_wire", 64);
    static final Entry HEAT_SHRINK = supply("heat_shrink_tube", 32);
    static final Entry SCREWS = supply("screws", 64);

    // Ferramentas de mão.
    static final Entry SCREWDRIVER = tool("screwdriver");
    static final Entry WRENCH = tool("wrench");
    static final Entry CUTTER = tool("wire_cutter");
    static final Entry STRIPPER = tool("wire_stripper");
    static final Entry TWEEZERS = tool("tweezers");
    static final Entry MAGNIFIER = tool("magnifier");
    static final Entry MULTIMETER = tool("multimeter");
    static final Entry DESOLDER_PUMP = tool("desolder_pump");

    // Repulsores prontos (saem da mesa com o membro inteiro dentro; não vêm no kit nem na aba do criativo).
    static final RegistryObject<Item> GAUNTLET_REPULSOR = ITEMS.register("gauntlet_repulsor", () -> new RepulsorItem(false));
    static final RegistryObject<Item> BOOT_REPULSOR = ITEMS.register("boot_repulsor", () -> new RepulsorItem(true));

    private WorkshopItems() {}

    static Item icon() {
        return HAND_HOUSING.item().get();
    }

    private static Entry part(String name, int kit) {
        return add(name, 16, kit);
    }

    private static Entry supply(String name, int kit) {
        return add(name, 64, kit);
    }

    private static Entry tool(String name) {
        return add(name, 1, 1);
    }

    private static Entry block(String name, Supplier<Block> block) {
        return add(name, 1, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    private static Entry add(String name, int stack, int kit) {
        return add(name, kit, () -> new Item(new Item.Properties().stacksTo(stack)));
    }

    private static Entry add(String name, int kit, Supplier<Item> item) {
        var entry = new Entry(ITEMS.register(name, item), kit);
        ALL.add(entry);
        return entry;
    }
}
