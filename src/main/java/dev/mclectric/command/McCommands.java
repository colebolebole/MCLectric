package dev.mclectric.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.mclectric.Services;
import dev.mclectric.core.GridGraph;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeType;
import dev.mclectric.core.SimEvent;
import dev.mclectric.core.SimulationResult;
import dev.mclectric.items.McItem;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/** The {@code /mclectric} (alias {@code /mcl}) command tree. */
public final class McCommands {

    private static final String ADMIN = "mclectric.admin";
    private static final int MAX_EVENTS_SHOWN = 50;

    private static final Predicate<CommandSourceStack> IS_ADMIN =
            src -> src.getSender().hasPermission(ADMIN);

    private McCommands() { }

    public static void register(Services services) {
        // Build a fresh node on every COMMANDS event: Brigadier nodes must not be reused across registrations.
        services.plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> event.registrar().register(root(services).build(), "MCLectric electricity commands", List.of("mcl")));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> root(Services s) {
        return Commands.literal("mclectric")
                .executes(ctx -> usage(ctx.getSource().getSender()))
                .then(give(s))
                .then(Commands.literal("inspect").executes(ctx -> inspect(s, ctx.getSource().getSender())))
                .then(Commands.literal("reload").requires(IS_ADMIN)
                        .executes(ctx -> reload(s, ctx.getSource().getSender())))
                .then(Commands.literal("debug").requires(IS_ADMIN)
                        .executes(ctx -> debug(s, ctx.getSource().getSender())))
                .then(Commands.literal("items").executes(ctx -> listItems(ctx.getSource().getSender())));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> give(Services s) {
        return Commands.literal("give").requires(IS_ADMIN)
                .then(Commands.argument("targets", ArgumentTypes.players())
                        .then(Commands.argument("item", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    String remaining = builder.getRemainingLowerCase();
                                    for (McItem item : McItem.values()) {
                                        if (item.id().startsWith(remaining)) builder.suggest(item.id());
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> give(s, ctx, 1))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                        .executes(ctx -> give(s, ctx, IntegerArgumentType.getInteger(ctx, "amount"))))));
    }

    // =====================================================================================
    // subcommands
    // =====================================================================================

    private static int usage(CommandSender sender) {
        send(sender, "MCLectric commands:", NamedTextColor.GOLD);
        send(sender, "  /mclectric items - list item ids", NamedTextColor.GRAY);
        send(sender, "  /mclectric inspect - read the component you are looking at", NamedTextColor.GRAY);
        if (sender.hasPermission(ADMIN)) {
            send(sender, "  /mclectric give <players> <item> [amount]", NamedTextColor.GRAY);
            send(sender, "  /mclectric reload - re-read config values", NamedTextColor.GRAY);
            send(sender, "  /mclectric debug - grid statistics for this world", NamedTextColor.GRAY);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int give(Services s, CommandContext<CommandSourceStack> ctx, int amount) throws CommandSyntaxException {
        CommandSender sender = ctx.getSource().getSender();
        List<Player> targets = ctx.getArgument("targets", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
        String id = ctx.getArgument("item", String.class);
        Optional<McItem> item = McItem.byId(id);
        if (item.isEmpty()) {
            send(sender, "Unknown item '" + id + "'. Use /mclectric items.", NamedTextColor.RED);
            return 0;
        }
        int perStack = s.items.create(item.get(), 1).getMaxStackSize();
        for (Player target : targets) {
            int left = amount;
            while (left > 0) {
                ItemStack stack = s.items.create(item.get(), Math.min(left, perStack));
                left -= stack.getAmount();
                Map<Integer, ItemStack> leftovers = target.getInventory().addItem(stack);
                for (ItemStack rest : leftovers.values()) {
                    target.getWorld().dropItemNaturally(target.getLocation(), rest);
                }
            }
            send(target, "Received " + amount + "x " + item.get().displayName() + ".", NamedTextColor.GREEN);
        }
        send(sender, "Gave " + amount + "x " + item.get().displayName() + " to " + targets.size()
                + " player(s).", NamedTextColor.GREEN);
        return Command.SINGLE_SUCCESS;
    }

    private static int inspect(Services s, CommandSender sender) {
        if (!(sender instanceof Player player)) {
            send(sender, "Only players can inspect components.", NamedTextColor.RED);
            return 0;
        }
        Block block = player.getTargetBlockExact(6);
        Optional<Node> node = block == null ? Optional.empty() : s.network.nodeAt(block);
        if (node.isEmpty()) {
            send(sender, "That is not an electrical component.", NamedTextColor.RED);
            return 0;
        }
        for (Component line : s.gui.describe(node.get())) {
            sender.sendMessage(line);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int reload(Services s, CommandSender sender) {
        s.plugin.reloadSettings();
        send(sender, "MCLectric configuration reloaded.", NamedTextColor.GREEN);
        return Command.SINGLE_SUCCESS;
    }

    private static int debug(Services s, CommandSender sender) {
        List<World> worlds = sender instanceof Player p ? List.of(p.getWorld()) : Bukkit.getWorlds();
        for (World world : worlds) {
            GridGraph graph = s.network.graph(world.getName());
            if (graph == null) continue;
            SimulationResult result = s.network.result(world.getName());

            Map<NodeType, Integer> counts = new EnumMap<>(NodeType.class);
            for (Node n : graph.nodes()) counts.merge(n.type(), 1, Integer::sum);
            StringBuilder types = new StringBuilder();
            for (Map.Entry<NodeType, Integer> e : counts.entrySet()) {
                if (types.length() > 0) types.append(", ");
                types.append(e.getKey().name().toLowerCase()).append('=').append(e.getValue());
            }

            send(sender, "== " + world.getName() + " ==", NamedTextColor.GOLD);
            send(sender, "Nodes: " + graph.nodes().size() + (types.length() > 0 ? " (" + types + ")" : ""),
                    NamedTextColor.GRAY);
            send(sender, "Links: " + graph.links().size(), NamedTextColor.GRAY);
            send(sender, String.format("Supply: %.1f W, demand: %.1f W",
                    result.totalSupplyWatts(), result.totalDemandWatts()), NamedTextColor.GRAY);

            List<SimEvent> events = result.events();
            send(sender, "Last solve events: " + events.size(), NamedTextColor.GRAY);
            int shown = 0;
            for (SimEvent ev : events) {
                if (shown++ >= MAX_EVENTS_SHOWN) {
                    send(sender, "  ... " + (events.size() - MAX_EVENTS_SHOWN) + " more", NamedTextColor.DARK_GRAY);
                    break;
                }
                send(sender, String.format("  %s node=%s value=%.1f %s", ev.type(), ev.node(), ev.value(), ev.reason()),
                        NamedTextColor.DARK_GRAY);
            }
        }
        if (worlds.isEmpty()) send(sender, "No worlds loaded.", NamedTextColor.RED);
        return Command.SINGLE_SUCCESS;
    }

    private static int listItems(CommandSender sender) {
        send(sender, "Items:", NamedTextColor.GOLD);
        for (McItem item : McItem.values()) {
            send(sender, "  " + item.id() + " - " + item.displayName(), NamedTextColor.GRAY);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static void send(CommandSender sender, String text, NamedTextColor color) {
        sender.sendMessage(Component.text(text, color));
    }
}
