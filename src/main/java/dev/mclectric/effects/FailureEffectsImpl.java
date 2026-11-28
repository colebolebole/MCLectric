package dev.mclectric.effects;

import dev.mclectric.Services;
import dev.mclectric.core.LinkRules;
import dev.mclectric.core.Node;
import dev.mclectric.core.SimEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

/** World feedback for simulation events: particles, sounds and nearby chat. Main thread only. */
public final class FailureEffectsImpl implements FailureEffects {

    private static final double BURN_MESSAGE_RANGE = 16;
    private static final double TRIP_MESSAGE_RANGE = 8;
    private static final double OVERHEAT_MESSAGE_RANGE = 16;

    private final Services s;

    public FailureEffectsImpl(Services services) { this.s = services; }

    @Override
    public void play(SimEvent event, Node node, Location loc) {
        if (event == null || loc == null) return;
        World w = loc.getWorld();
        if (w == null) return;
        String name = componentName(event, node);
        String reason = String.valueOf(event.reason());

        switch (event.type()) {
            case BURN -> {
                w.spawnParticle(Particle.ELECTRIC_SPARK, loc, 40, 0.3, 0.3, 0.3, 0.2);
                w.spawnParticle(Particle.LARGE_SMOKE, loc, 20, 0.3, 0.3, 0.3, 0.02);
                w.playSound(loc, Sound.ENTITY_GENERIC_EXTINGUISH_FIRE, 1.0f, 0.8f);
                w.playSound(loc, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.6f, 0.6f);
                startCosySmoke(loc);
                nearby(w, loc, BURN_MESSAGE_RANGE, msg("⚡ " + name + " burnt out: " + reason, NamedTextColor.RED));
            }
            case TRIP -> {
                w.spawnParticle(Particle.ELECTRIC_SPARK, loc, 8, 0.2, 0.2, 0.2, 0.1);
                w.playSound(loc, Sound.BLOCK_LEVER_CLICK, 1.0f, 0.5f);
                w.playSound(loc, Sound.BLOCK_STONE_BUTTON_CLICK_OFF, 1.0f, 1.0f);
                nearby(w, loc, TRIP_MESSAGE_RANGE, msg("Breaker tripped: " + reason, NamedTextColor.GOLD));
            }
            case OVERHEAT -> {
                w.spawnParticle(Particle.SMOKE, loc, 30, 0.3, 0.3, 0.3, 0.02);
                w.playSound(loc, Sound.BLOCK_LAVA_POP, 1.0f, 1.0f);
                nearby(w, loc, OVERHEAT_MESSAGE_RANGE, msg(name + " overheated: " + reason, NamedTextColor.GOLD));
            }
            case TRANSFER -> {
                boolean toBackup = event.value() > 0;
                w.playSound(loc, Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 1.0f, 0.6f);
                w.playSound(loc, Sound.BLOCK_LEVER_CLICK, 1.0f, toBackup ? 0.5f : 0.8f);
                w.spawnParticle(Particle.ELECTRIC_SPARK, loc, 10, 0.2, 0.2, 0.2, 0.05);
                nearby(w, loc, 24, msg((toBackup ? "⚠ " : "✔ ") + reason,
                        toBackup ? NamedTextColor.GOLD : NamedTextColor.GREEN));
            }
            case LINE_FAULT -> {
                w.spawnParticle(Particle.ELECTRIC_SPARK, loc.clone().add(0, 0.5, 0), 60, 0.4, 0.4, 0.4, 0.3);
                w.spawnParticle(Particle.LARGE_SMOKE, loc, 15, 0.3, 0.3, 0.3, 0.02);
                w.playSound(loc, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 1.0f, 1.4f);
                w.playSound(loc, Sound.ENTITY_GENERIC_EXTINGUISH_FIRE, 1.0f, 0.6f);
                nearby(w, loc, 32, msg("⚡ Power line destroyed: " + reason
                        + ". Use High-Voltage Cable for transmission voltages.", NamedTextColor.RED));
            }
        }
    }

    @Override
    public void spark(Location loc) {
        if (loc == null) return;
        World w = loc.getWorld();
        if (w == null) return;
        w.spawnParticle(Particle.ELECTRIC_SPARK, loc, 10, 0.15, 0.15, 0.15, 0.05);
        w.playSound(loc, Sound.BLOCK_COPPER_BULB_TURN_ON, 0.6f, 1.0f);
    }

    /** Lingering cosy smoke for three seconds after a burnout (a puff every half second). */
    private void startCosySmoke(Location loc) {
        if (s.plugin == null) return;
        new BukkitRunnable() {
            private int runs;

            @Override
            public void run() {
                World w = loc.getWorld();
                if (w == null || runs++ >= 6) {
                    cancel();
                    return;
                }
                w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, loc, 3, 0.2, 0.2, 0.2, 0.01);
            }
        }.runTaskTimer(s.plugin, 0L, 10L);
    }

    private static void nearby(World w, Location loc, double range, Component message) {
        double maxSq = range * range;
        for (Player p : w.getPlayers()) {
            if (p.getLocation().distanceSquared(loc) <= maxSq) p.sendMessage(message);
        }
    }

    /** "Circuit N breaker", "Main breaker", or the capitalised node type, e.g. "Panel". */
    private static String componentName(SimEvent event, Node node) {
        int c = event.circuit();
        if (c == SimEvent.MAIN) return "Main breaker";
        if (c >= 0) {
            return (node != null && node.panel() != null ? node.panel().circuitName(c) : "Circuit " + (c + 1)) + " breaker";
        }
        String pretty = node == null ? "component" : LinkRules.pretty(node.type());
        return Character.toUpperCase(pretty.charAt(0)) + pretty.substring(1);
    }

    private static Component msg(String text, NamedTextColor color) {
        return Component.text(text, color);
    }
}
