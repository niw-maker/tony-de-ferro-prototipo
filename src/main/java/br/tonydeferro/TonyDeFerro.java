package br.tonydeferro;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

@Mod(TonyDeFerro.ID)
public final class TonyDeFerro {
    public static final String ID = "tonydeferro";
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    private static final RegistryObject<CreativeModeTab> TAB = TABS.register("workshop", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.tonydeferro.workshop"))
            .icon(() -> WorkshopItems.icon().getDefaultInstance())
            .displayItems((parameters, output) -> WorkshopItems.ALL.forEach(entry -> output.accept(entry.item().get())))
            .build());

    public TonyDeFerro() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        WorkshopBlocks.BLOCKS.register(bus);
        WorkshopBlocks.BLOCK_ENTITIES.register(bus);
        WorkshopItems.ITEMS.register(bus);
        WorkshopEntities.ENTITIES.register(bus);
        WorkshopMenus.MENUS.register(bus);
        TABS.register(bus);
        Network.register();
        MinecraftForge.EVENT_BUS.addListener(DevCommands::register);
    }

    static ResourceLocation id(String path) {
        return new ResourceLocation(ID, path);
    }
}
