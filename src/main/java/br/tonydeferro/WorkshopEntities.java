package br.tonydeferro;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Entidades do protótipo: por enquanto, o membro que solta da mesa no teste. */
final class WorkshopEntities {
    static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, TonyDeFerro.ID);

    static final RegistryObject<EntityType<LooseLimb>> LOOSE_LIMB = ENTITIES.register("loose_limb",
            () -> EntityType.Builder.<LooseLimb>of(LooseLimb::new, MobCategory.MISC).sized(.6f, .4f).clientTrackingRange(10)
                    .updateInterval(1).build("loose_limb"));

    private WorkshopEntities() {}
}
