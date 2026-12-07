package br.tonydeferro;

import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Telas com inventário do protótipo: por enquanto, a do traje. */
final class WorkshopMenus {
    static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, TonyDeFerro.ID);

    static final RegistryObject<MenuType<SuitMenu>> SUIT = MENUS.register("suit", () -> new MenuType<>(SuitMenu::new, FeatureFlags.DEFAULT_FLAGS));

    private WorkshopMenus() {}
}
