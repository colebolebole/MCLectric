package dev.mclectric.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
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
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The {@code /mclectric} (alias {@code /mcl}) command tree.
 *
 * <pre>
 *   /mcl                         clickable help
 *   /mcl kits                    list starter kits
 *   /mcl guide &lt;kit&gt;             step-by-step build instructions
 *   /mcl kit &lt;kit&gt; [players]     hand out a kit (admin)
 *   /mcl get &lt;item&gt; [amount]     give yourself an item (admin)
 *   /mcl give &lt;players&gt; &lt;item&gt; [amount]   (admin)
 *   /mcl inspect | items | debug | reload
 * </pre>
 */
public final class McCommands {

    private static final String ADMIN = "mclectric.admin";
    private static final int MAX_EVENTS_SHOWN = 50;

    private static final Predicate<CommandSourceStack> IS_ADMIN =
            src -> src.getSender().hasPermission(ADMIN);

    private static final SuggestionProvider<CommandSourceStack> ITEM_IDS = (ctx, b) -> {
        String rem = b.getRemainingLowerCase();
        for (McItem item : McItem.values()) if (item.id().startsWith(rem)) b.suggest(item.id());
        return b.buildFuture();
    };

    private static final SuggestionProvider<CommandSourceStack> KIT_IDS = (ctx, b) -> {
        String rem = b.getRemainingLowerCase();
        for (Kits k : Kits.values()) if (k.id().startsWith(rem)) b.suggest(k.id(), new com.mojang.brigadier.LiteralMessage(k.description()));
        return b.buildFuture();
    };

    private McCommands() { }

    public static void register(Services services) {
        // Build a fresh node on every COMMANDS event: Brigadier nodes must not be reused across registrations.
        services.plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> event.registrar().register(root(services).build(), "MCLectric electricity commands", List.of("mcl")));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> root(Services s) {
        return Commands.literal("mclectric")
                .executes(ctx -> help(ctx.getSource().getSender()))
                .then(Commands.literal("help").executes(ctx -> help(ctx.getSource().getSender())))
                .then(Commands.literal("menu").executes(ctx -> {
                    if (ctx.getSource().getSender() instanceof Player p) {
                        s.gui.openCatalog(p);
                        return Command.SINGLE_SUCCESS;
                    }
                    send(ctx.getSource().getSender(), "Only players can open the catalog.", NamedTextColor.RED);
                    return 0;
                }))
                .then(Commands.literal("kits").executes(ctx -> listKits(ctx.getSource().getSender())))
                .then(Commands.literal("guide")
                        .executes(ctx -> listKits(ctx.getSource().getSender()))
                        .then(Commands.argument("kit", StringArgumentType.word()).suggests(KIT_IDS)
                                .executes(ctx -> guide(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "kit")))))
                .then(Commands.literal("kit").requires(IS_ADMIN)
                        .executes(ctx -> listKits(ctx.getSource().getSender()))
                        .then(Commands.argument("kit", StringArgumentType.word()).suggests(KIT_IDS)
                                .executes(ctx -> kitSelf(s, ctx))
                                .then(Commands.argument("targets", ArgumentTypes.players())
                                        .executes(ctx -> kitOthers(s, ctx)))))
                .then(Commands.literal("get").requires(IS_ADMIN)
                        .then(itemArg()
                                .executes(ctx -> getSelf(s, ctx, 1))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 2304))
                                        .executes(ctx -> getSelf(s, ctx, IntegerArgumentType.getInteger(ctx, "amount"))))))
                .then(Commands.literal("give").requires(IS_ADMIN)
                        .then(Commands.argument("targets", ArgumentTypes.players())
                                .then(itemArg()
                                        .executes(ctx -> give(s, ctx, 1))
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 2304))
                                                .executes(ctx -> give(s, ctx, IntegerArgumentType.getInteger(ctx, "amount")))))))
                .then(Commands.literal("inspect").executes(ctx -> inspect(s, ctx.getSource().getSender())))
                .then(Commands.literal("name")
                        .executes(ctx -> nameUsage(ctx.getSource().getSender()))
                        .then(Commands.argument("circuit", IntegerArgumentType.integer(1, 45))
                                .executes(ctx -> nameCircuit(s, ctx.getSource().getSender(),
                                        IntegerArgumentType.getInteger(ctx, "circuit"), null))
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> nameCircuit(s, ctx.getSource().getSender(),
                                                IntegerArgumentType.getInteger(ctx, "circuit"),
                                                StringArgumentType.getString(ctx, "name"))))))
                .then(Commands.literal("reload").requires(IS_ADMIN)
                        .executes(ctx -> reload(s, ctx.getSource().getSender())))
                .then(Commands.literal("debug").requires(IS_ADMIN)
                        .executes(ctx -> debug(s, ctx.getSource().getSender())))
                .then(Commands.literal("items").executes(ctx -> listItems(ctx.getSource().getSender())));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> itemArg() {
        return Commands.argument("item", StringArgumentType.word()).suggests(ITEM_IDS);
    }

    // =====================================================================================
    // help, kits & guides
    // =====================================================================================

    private static int help(CommandSender sender) {
        sender.sendMessage(Component.text("⚡ MCLectric", NamedTextColor.GOLD).decorate(TextDecoration.BOLD)
                .append(Component.text("  - click a command to use it", NamedTextColor.GRAY)));
        cmd(sender, "/mcl menu", "equipment catalog: every item and kit in one window");
        cmd(sender, "/mcl kits", "list ready-made grids (starter, home, solar, backup...)");
        cmd(sender, "/mcl guide starter", "step-by-step build instructions");
        cmd(sender, "/mcl inspect", "read the component you are looking at");
        cmd(sender, "/mcl name ", "nickname a circuit of the panel you look at, e.g. 3 Basement");
        cmd(sender, "/mcl items", "list every item id");
        if (sender.hasPermission(ADMIN)) {
            cmd(sender, "/mcl kit starter", "get everything for a working grid");
            cmd(sender, "/mcl get ", "give yourself an item");
            cmd(sender, "/mcl give ", "give items to players");
            cmd(sender, "/mcl debug", "grid statistics for this world");
            cmd(sender, "/mcl reload", "re-read config.yml");
        }
        send(sender, "Linking tool: right-click the upstream part, then the downstream part. "
                + "Sneak + left-click changes mode.", NamedTextColor.DARK_GRAY);
        return Command.SINGLE_SUCCESS;
    }

    private static int listKits(CommandSender sender) {
        send(sender, "Starter grids - click [guide] for instructions" + (sender.hasPermission(ADMIN) ? " or [kit] for the items:" : ":"),
                NamedTextColor.GOLD);
        for (Kits k : Kits.values()) {
            Component line = Component.text(" • ", NamedTextColor.DARK_GRAY)
                    .append(Component.text(k.id(), NamedTextColor.YELLOW))
                    .append(Component.text(" - " + k.description() + " ", NamedTextColor.GRAY))
                    .append(button("[guide]", "/mcl guide " + k.id(), true, NamedTextColor.AQUA));
            if (sender.hasPermission(ADMIN)) {
                line = line.append(Component.text(" ")).append(button("[kit]", "/mcl kit " + k.id(), true, NamedTextColor.GREEN));
            }
            sender.sendMessage(line);
        }
        return Command.SINGLE_SUCCESS;
    }

    public static int guide(CommandSender sender, String id) {
        Optional<Kits> kit = Kits.byId(id);
        if (kit.isEmpty()) {
            send(sender, "Unknown kit '" + id + "'.", NamedTextColor.RED);
            return listKits(sender);
        }
        Kits k = kit.get();
        sender.sendMessage(Component.text("⚡ " + k.description(), NamedTextColor.GOLD));
        int i = 1;
        for (String step : k.steps()) {
            sender.sendMessage(Component.text(" " + i++ + ". ", NamedTextColor.YELLOW)
                    .append(Component.text(step, NamedTextColor.WHITE)));
        }
        StringBuilder parts = new StringBuilder();
        for (Kits.Entry e : k.items()) {
            if (parts.length() > 0) parts.append(", ");
            parts.append(e.amount()).append("x ").append(e.item() != null ? e.item().displayName()
                    : e.vanilla().name().toLowerCase(Locale.ROOT).replace('_', ' '));
        }
        send(sender, "Parts: " + parts, NamedTextColor.GRAY);
        if (sender.hasPermission(ADMIN)) {
            sender.sendMessage(button("[Get this kit]", "/mcl kit " + k.id(), false, NamedTextColor.GREEN));
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int kitSelf(Services s, CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!(sender instanceof Player p)) {
            send(sender, "Console must name players: /mcl kit <kit> <players>", NamedTextColor.RED);
            return 0;
        }
        return giveKit(s, sender, List.of(p), StringArgumentType.getString(ctx, "kit"));
    }

    private static int kitOthers(Services s, CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        List<Player> targets = ctx.getArgument("targets", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
        return giveKit(s, ctx.getSource().getSender(), targets, StringArgumentType.getString(ctx, "kit"));
    }

    public static int giveKit(Services s, CommandSender sender, List<Player> targets, String id) {
        Optional<Kits> kit = Kits.byId(id);
        if (kit.isEmpty()) {
            send(sender, "Unknown kit '" + id + "'.", NamedTextColor.RED);
            return listKits(sender);
        }
        for (Player target : targets) {
            for (Kits.Entry e : kit.get().items()) {
                if (e.item() != null) handOut(s, target, e.item(), e.amount());
                else handOut(target, new ItemStack(e.vanilla()), e.amount());
            }
            send(target, "Received the " + kit.get().id() + " kit.", NamedTextColor.GREEN);
            guide(target, kit.get().id());
        }
        if (!(targets.size() == 1 && targets.getFirst() == sender)) {
            send(sender, "Gave the " + kit.get().id() + " kit to " + targets.size() + " player(s).", NamedTextColor.GREEN);
        }
        return Command.SINGLE_SUCCESS;
    }

    // =====================================================================================
    // items
    // =====================================================================================

    private static int getSelf(Services s, CommandContext<CommandSourceStack> ctx, int amount) {
        CommandSender sender = ctx.getSource().getSender();
        if (!(sender instanceof Player p)) {
            send(sender, "Console must use /mcl give <players> <item> [amount]", NamedTextColor.RED);
            return 0;
        }
        String id = ctx.getArgument("item", String.class);
        Optional<McItem> item = McItem.byId(id);
        if (item.isEmpty()) {
            send(sender, "Unknown item '" + id + "'. Use /mcl items.", NamedTextColor.RED);
            return 0;
        }
        handOut(s, p, item.get(), amount);
        send(p, "Received " + amount + "x " + item.get().displayName() + ".", NamedTextColor.GREEN);
        return Command.SINGLE_SUCCESS;
    }

    private static int give(Services s, CommandContext<CommandSourceStack> ctx, int amount) throws CommandSyntaxException {
        CommandSender sender = ctx.getSource().getSender();
        List<Player> targets = ctx.getArgument("targets", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
        String id = ctx.getArgument("item", String.class);
        Optional<McItem> item = McItem.byId(id);
        if (item.isEmpty()) {
            send(sender, "Unknown item '" + id + "'. Use /mcl items.", NamedTextColor.RED);
            return 0;
        }
        for (Player target : targets) {
            handOut(s, target, item.get(), amount);
            send(target, "Received " + amount + "x " + item.get().displayName() + ".", NamedTextColor.GREEN);
        }
        send(sender, "Gave " + amount + "x " + item.get().displayName() + " to " + targets.size()
                + " player(s).", NamedTextColor.GREEN);
        return Command.SINGLE_SUCCESS;
    }

    public static void handOut(Services s, Player target, McItem item, int amount) {
        handOut(target, s.items.create(item, 1), amount);
    }

    /** Gives {@code amount} copies of {@code proto} in full stacks, dropping what doesn't fit. */
    public static void handOut(Player target, ItemStack proto, int amount) {
        int perStack = Math.max(1, proto.getMaxStackSize());
        int left = amount;
        while (left > 0) {
            ItemStack stack = proto.clone();
            stack.setAmount(Math.min(left, perStack));
            left -= stack.getAmount();
            Map<Integer, ItemStack> leftovers = target.getInventory().addItem(stack);
            for (ItemStack rest : leftovers.values()) target.getWorld().dropItemNaturally(target.getLocation(), rest);
        }
    }

    private static int listItems(CommandSender sender) {
        send(sender, "Items (click to fill in /mcl get):", NamedTextColor.GOLD);
        for (McItem item : McItem.values()) {
            if (item == McItem.BURNT_COMPONENT) continue;
            sender.sendMessage(Component.text("  ")
                    .append(button(item.id(), "/mcl get " + item.id() + " ", true, NamedTextColor.YELLOW))
                    .append(Component.text(" - " + item.displayName(), NamedTextColor.GRAY)));
        }
        return Command.SINGLE_SUCCESS;
    }

    // =====================================================================================
    // inspect, reload, debug
    // =====================================================================================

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
        for (Component line : s.gui.describe(node.get())) sender.sendMessage(line);
        return Command.SINGLE_SUCCESS;
    }

    private static int nameUsage(CommandSender sender) {
        send(sender, "Look at a panel and use /mcl name <circuit #> <name>, e.g. /mcl name 3 Basement", NamedTextColor.GRAY);
        send(sender, "Leave the name off to clear it. In the panel window you can also press Q on a circuit.",
                NamedTextColor.DARK_GRAY);
        return Command.SINGLE_SUCCESS;
    }

    /** Names (or with a null name, un-names) a circuit of the panel the player is looking at. */
    private static int nameCircuit(Services s, CommandSender sender, int circuit, String name) {
        if (!(sender instanceof Player player)) {
            send(sender, "Only players can name circuits.", NamedTextColor.RED);
            return 0;
        }
        if (!player.hasPermission("mclectric.use")) {
            send(sender, "You don't have permission to do that.", NamedTextColor.RED);
            return 0;
        }
        Block block = player.getTargetBlockExact(6);
        Optional<Node> node = block == null ? Optional.empty() : s.network.nodeAt(block);
        if (node.isEmpty() || node.get().type() != NodeType.PANEL) {
            send(sender, "Look at an electrical panel first.", NamedTextColor.RED);
            return 0;
        }
        var ps = node.get().panel();
        if (circuit > ps.slotCount()) {
            send(sender, "That panel only has " + ps.slotCount() + " circuits.", NamedTextColor.RED);
            return 0;
        }
        String stored = ps.setLabel(circuit - 1, name);
        s.network.markDirty(node.get().key().world());
        send(sender, stored == null ? "Circuit " + circuit + " has no name now." : "Named " + ps.circuitName(circuit - 1) + ".",
                NamedTextColor.GREEN);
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
                types.append(e.getKey().name().toLowerCase(Locale.ROOT)).append('=').append(e.getValue());
            }

            send(sender, "== " + world.getName() + " ==", NamedTextColor.GOLD);
            send(sender, "Nodes: " + graph.nodes().size() + (types.length() > 0 ? " (" + types + ")" : ""),
                    NamedTextColor.GRAY);
            send(sender, "Links: " + graph.links().size(), NamedTextColor.GRAY);
            send(sender, String.format(Locale.ROOT, "Supply: %.1f W, demand: %.1f W",
                    result.totalSupplyWatts(), result.totalDemandWatts()), NamedTextColor.GRAY);

            List<SimEvent> events = result.events();
            send(sender, "Last solve events: " + events.size(), NamedTextColor.GRAY);
            int shown = 0;
            for (SimEvent ev : events) {
                if (shown++ >= MAX_EVENTS_SHOWN) {
                    send(sender, "  ... " + (events.size() - MAX_EVENTS_SHOWN) + " more", NamedTextColor.DARK_GRAY);
                    break;
                }
                send(sender, String.format(Locale.ROOT, "  %s value=%.1f %s", ev.type(), ev.value(), ev.reason()),
                        NamedTextColor.DARK_GRAY);
            }
        }
        if (worlds.isEmpty()) send(sender, "No worlds loaded.", NamedTextColor.RED);
        return Command.SINGLE_SUCCESS;
    }

    // =====================================================================================
    // text helpers
    // =====================================================================================

    private static void cmd(CommandSender sender, String command, String description) {
        sender.sendMessage(Component.text("  ")
                // Commands that need more typing (ending in a space) are put in the chat box; others run.
                .append(button(command.strip(), command, command.endsWith(" "), NamedTextColor.YELLOW))
                .append(Component.text(" - " + description, NamedTextColor.GRAY)));
    }

    /** Clickable text: runs the command, or (suggest) puts it in the chat box to edit. */
    private static Component button(String label, String command, boolean suggest, NamedTextColor color) {
        return Component.text(label, color)
                .clickEvent(suggest ? ClickEvent.suggestCommand(command) : ClickEvent.runCommand(command.strip()))
                .hoverEvent(HoverEvent.showText(Component.text(command.strip(), NamedTextColor.GRAY)));
    }

    private static void send(CommandSender sender, String text, NamedTextColor color) {
        sender.sendMessage(Component.text(text, color));
    }
}
