package br.tonydeferro;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;

/** Comandos de desenvolvimento do protótipo (só operadores). */
final class DevCommands {
    private DevCommands() {}

    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("tonydeferro")
                .then(Commands.literal("dev").requires(source -> source.hasPermission(2))
                        .then(Commands.literal("kit")
                                .executes(context -> kit(context, List.of(context.getSource().getPlayerOrException())))
                                .then(Commands.argument("jogador", EntityArgument.players())
                                        .executes(context -> kit(context, EntityArgument.getPlayers(context, "jogador")))))
                        .then(Commands.literal("perto")
                                .then(Commands.argument("mesa", BlockPosArgument.blockPos())
                                        .then(Commands.argument("membro", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                        Assembly.AREAS.stream().map(Assembly.Area::id), builder))
                                                .executes(context -> closeUp(context, List.of(context.getSource().getPlayerOrException())))
                                                .then(Commands.argument("jogador", EntityArgument.players())
                                                        .executes(context -> closeUp(context, EntityArgument.getPlayers(context, "jogador")))))))
                        .then(Commands.literal("repulsor")
                                .then(Commands.argument("mesa", BlockPosArgument.blockPos())
                                        .then(Commands.argument("membro", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                        Assembly.AREAS.stream().map(Assembly.Area::id), builder))
                                                .executes(DevCommands::repulsor))))));
    }

    /** Entrega todas as peças, consumíveis e ferramentas; o que não couber cai no chão aos pés do jogador. */
    private static int kit(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> players) throws CommandSyntaxException {
        for (var player : players) {
            for (var entry : WorkshopItems.ALL) {
                var stack = new ItemStack(entry.item().get(), entry.kit());
                if (!player.getInventory().add(stack)) player.drop(stack, false);
            }
        }
        int count = players.size();
        context.getSource().sendSuccess(() -> Component.translatable("commands.tonydeferro.kit", count), true);
        return count;
    }

    /**
     * Tira um membro da mesa como repulsor pronto e veste no traje de quem rodou o comando (usado nos testes visuais;
     * sem as presilhas no caminho).
     */
    private static int repulsor(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        var pos = BlockPosArgument.getLoadedBlockPos(context, "mesa");
        var state = context.getSource().getLevel().getBlockState(pos);
        var area = Assembly.area(StringArgumentType.getString(context, "membro"));
        if (!(state.getBlock() instanceof WorkbenchBlock) || area == null
                || !(context.getSource().getLevel().getBlockEntity(WorkbenchBlock.master(pos, state)) instanceof WorkbenchBlockEntity bench)
                || bench.installed().getOrDefault(area.id(), java.util.Set.of()).isEmpty()) {
            context.getSource().sendFailure(Component.translatable("commands.tonydeferro.closeup.invalid"));
            return 0;
        }
        // Veste direto no traje, no lugar do lado de onde ele saiu (o que estava lá vai para o inventário).
        var old = Suit.wear(player, RepulsorItem.of(area, bench.pack(area)));
        if (!old.isEmpty() && !player.getInventory().add(old)) player.drop(old, false);
        return 1;
    }

    /** Abre a visão de perto de um membro, como se o jogador tivesse clicado nele (usado nos testes visuais). */
    private static int closeUp(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> players) throws CommandSyntaxException {
        var pos = BlockPosArgument.getLoadedBlockPos(context, "mesa");
        var state = context.getSource().getLevel().getBlockState(pos);
        var area = Assembly.area(StringArgumentType.getString(context, "membro"));
        if (!(state.getBlock() instanceof WorkbenchBlock) || area == null) {
            context.getSource().sendFailure(Component.translatable("commands.tonydeferro.closeup.invalid"));
            return 0;
        }
        var master = WorkbenchBlock.master(pos, state);
        players.forEach(player -> Network.openCloseUp(player, master, area));
        return players.size();
    }
}
