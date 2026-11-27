package dev.mclectric.listener;

import dev.mclectric.Services;
import dev.mclectric.core.CableType;
import dev.mclectric.core.GridGraph;
import dev.mclectric.core.Link;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeType;
import dev.mclectric.network.NetworkManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.weather.LightningStrikeEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Lightning near poles and transformers can burn them out or cut an overhead line. */
public final class WeatherListener implements Listener {

    private static final double STRIKE_RANGE = 3.0;
    private static final double MESSAGE_RANGE = 32.0;

    private final Services s;

    public WeatherListener(Services services) { this.s = services; }

    @EventHandler
    public void onLightning(LightningStrikeEvent e) {
        Location strike = e.getLightning().getLocation();
        World world = strike.getWorld();
        if (world == null) return;
        GridGraph graph = s.network.graph(world.getName());
        if (graph == null) return;

        double burnChance = s.plugin.getConfig().getDouble("weather.lightning-pole-burn-chance", 0.35);
        double cutChance = s.plugin.getConfig().getDouble("weather.lightning-cut-chance", 0.5);

        // Snapshot the targets first: cutting links mutates the graph.
        List<UUID> targets = new ArrayList<>();
        for (Node n : graph.nodes()) {
            if (n.type() != NodeType.POLE && n.type() != NodeType.TRANSFORMER) continue;
            double dx = n.key().x() + 0.5 - strike.getX();
            double dy = n.key().y() + 0.5 - strike.getY();
            double dz = n.key().z() + 0.5 - strike.getZ();
            if (dx * dx + dy * dy + dz * dz <= STRIKE_RANGE * STRIKE_RANGE) targets.add(n.id());
        }

        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (UUID id : targets) {
            Node node = graph.node(id);
            if (node == null) continue;

            if (rnd.nextDouble() < burnChance) {
                s.network.burnNode(node, "Lightning strike");
            }

            if (rnd.nextDouble() < cutChance) {
                List<Link> overhead = new ArrayList<>();
                for (Link l : graph.linksOf(id)) if (l.cable() == CableType.OVERHEAD) overhead.add(l);
                if (overhead.isEmpty()) continue;
                Link cut = overhead.get(rnd.nextInt(overhead.size()));
                if (s.network.removeLink(world.getName(), cut.id()) == null) continue;

                Location at = NetworkManager.center(node.key());
                if (at != null && s.effects != null) s.effects.spark(at);
                Component msg = Component.text("Lightning severed a power line at "
                        + node.key().x() + ", " + node.key().y() + ", " + node.key().z(), NamedTextColor.GOLD);
                for (Player p : world.getPlayers()) {
                    if (p.getLocation().distance(strike) <= MESSAGE_RANGE) p.sendMessage(msg);
                }
            }
        }
    }
}
