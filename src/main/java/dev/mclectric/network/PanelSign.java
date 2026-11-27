package dev.mclectric.network;

import dev.mclectric.core.BreakerSlot;
import dev.mclectric.core.CircuitReport;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeReport;
import dev.mclectric.core.NodeStatus;
import dev.mclectric.core.PanelState;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Renders a panel's live status onto its sign block: a glowing, waxed (player-uneditable) faceplate.
 * Writes only when the text actually changes.
 */
final class PanelSign {
    private final Map<UUID, String> lastKey = new HashMap<>();

    void forget(UUID node) {
        lastKey.remove(node);
    }

    void apply(Block block, Node panel, NodeReport r) {
        if (!(block.getState() instanceof Sign sign)) return;
        List<Component> lines = lines(panel, r);
        String key = lines.toString();
        if (key.equals(lastKey.get(panel.id())) && sign.isWaxed()) return;
        lastKey.put(panel.id(), key);
        for (Side side : Side.values()) {
            SignSide ss = sign.getSide(side);
            for (int i = 0; i < 4; i++) ss.line(i, lines.get(i));
            ss.setGlowingText(true);
        }
        sign.setWaxed(true);
        sign.update(true, false);
    }

    private static List<Component> lines(Node panel, NodeReport r) {
        PanelState ps = panel.panel();
        BreakerSlot main = ps.main();
        Component title = Component.text("⚡ PANEL ⚡", NamedTextColor.GOLD).decorate(TextDecoration.BOLD);
        Component rating = Component.text(Math.round(panel.ratedVoltage()) + "V · "
                + (main == null ? "NO MAIN" : main.amps() + "A"), NamedTextColor.AQUA);

        NodeStatus st = panel.burnt() ? NodeStatus.BURNT : r.status;
        Component status = switch (st) {
            case POWERED -> Component.text(String.format(Locale.ROOT, "ON  %.1fA", r.current), NamedTextColor.GREEN);
            case TRIPPED -> Component.text("MAIN TRIPPED", NamedTextColor.GOLD);
            case OFF -> Component.text("MAIN OFF", NamedTextColor.GRAY);
            case NO_MAIN_BREAKER -> Component.text("NO MAIN BKR", NamedTextColor.RED);
            case NO_SERVICE_TRANSFORMER -> Component.text("NEEDS XFMR", NamedTextColor.RED);
            case LOOP_FAULT -> Component.text("LOOP FAULT", NamedTextColor.RED);
            case BURNT -> Component.text("BURNT OUT", NamedTextColor.DARK_RED).decorate(TextDecoration.BOLD);
            default -> Component.text("NO POWER", NamedTextColor.DARK_GRAY);
        };

        int tripped = 0;
        for (CircuitReport c : r.circuits) if (c.status == NodeStatus.TRIPPED) tripped++;
        Component footer;
        if (st == NodeStatus.POWERED && tripped > 0) {
            footer = Component.text("⚠ " + tripped + " TRIPPED", NamedTextColor.GOLD);
        } else if (st == NodeStatus.POWERED && main != null && main.amps() > 0) {
            footer = loadBar(r.current / main.amps());
        } else {
            footer = Component.empty();
        }
        return List.of(title, rating, status, footer);
    }

    private static Component loadBar(double fraction) {
        int cells = 6;
        int filled = (int) Math.min(cells, Math.round(Math.max(0, fraction) * cells));
        if (fraction > 0 && filled == 0) filled = 1;
        NamedTextColor color = fraction < 0.8 ? NamedTextColor.GREEN : fraction <= 1.0 ? NamedTextColor.YELLOW : NamedTextColor.RED;
        return Component.text("▮".repeat(filled), color)
                .append(Component.text("▯".repeat(cells - filled), NamedTextColor.DARK_GRAY))
                .append(Component.text(" " + Math.round(fraction * 100) + "%", NamedTextColor.GRAY));
    }
}
