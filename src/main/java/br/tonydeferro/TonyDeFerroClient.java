package br.tonydeferro;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Registros que só existem no cliente (desenho). */
@Mod.EventBusSubscriber(modid = TonyDeFerro.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TonyDeFerroClient {
    private TonyDeFerroClient() {}

    /** Tecla do traje (abre a aba) e tecla de disparo das mãos vestidas (segurar). */
    static final net.minecraft.client.KeyMapping SUIT_KEY = new net.minecraft.client.KeyMapping("key.tonydeferro.suit",
            org.lwjgl.glfw.GLFW.GLFW_KEY_J, "key.categories.tonydeferro");
    static final net.minecraft.client.KeyMapping FIRE_KEY = new net.minecraft.client.KeyMapping("key.tonydeferro.fire",
            org.lwjgl.glfw.GLFW.GLFW_KEY_R, "key.categories.tonydeferro");
    /** Potência das botas: mais e menos. */
    static final net.minecraft.client.KeyMapping POWER_UP_KEY = new net.minecraft.client.KeyMapping("key.tonydeferro.power_up",
            org.lwjgl.glfw.GLFW.GLFW_KEY_EQUAL, "key.categories.tonydeferro");
    static final net.minecraft.client.KeyMapping POWER_DOWN_KEY = new net.minecraft.client.KeyMapping("key.tonydeferro.power_down",
            org.lwjgl.glfw.GLFW.GLFW_KEY_MINUS, "key.categories.tonydeferro");

    @SubscribeEvent
    public static void keys(net.minecraftforge.client.event.RegisterKeyMappingsEvent event) {
        event.register(SUIT_KEY);
        event.register(FIRE_KEY);
        event.register(POWER_UP_KEY);
        event.register(POWER_DOWN_KEY);
    }

    @SubscribeEvent
    public static void setup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) {
        event.enqueueWork(() -> net.minecraft.client.gui.screens.MenuScreens.register(WorkshopMenus.SUIT.get(), SuitScreen::new));
        // A pose do traje (voo e mira das mãos) entra como camada da playerAnimator em cada jogador.
        dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(TonyDeFerro.id("suit_pose"), 1000,
                FlightAnimation::new);
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.AddLayers event) {
        // O traje (manoplas e botas) aparece no corpo dos jogadores (nos dois tipos de corpo).
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer player) {
                player.addLayer(new RepulsorClient.SuitLayer(player, skin.equals("slim")));
            }
        }
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(WorkshopBlocks.WORKBENCH_ENTITY.get(), context -> new WorkbenchRenderer());
        event.registerEntityRenderer(WorkshopEntities.LOOSE_LIMB.get(), LooseLimbRenderer::new);
    }
}
