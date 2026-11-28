package dev.mclectric.gui;

import dev.mclectric.core.Node;
import dev.mclectric.network.SolveListener;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * Inventory GUIs and readouts. Receives solves to refresh open views.
 */
public interface GuiService extends SolveListener {

    /** Panel: install/remove breakers, toggle/reset them, live amps. */
    void openPanel(Player player, Node panel);

    /** Transformer: set primary/secondary taps (only while de-energized), live kVA. */
    void openTransformer(Player player, Node transformer);

    /** Generator: choose output voltage, live watts. */
    void openGenerator(Player player, Node generator);

    /**
     * Circuit picker for the linking tool: shows the panel's slots; clicking a slot with a breaker
     * closes the GUI and calls {@code onSelect} with the slot index.
     */
    void openCircuitSelect(Player player, Node panel, IntConsumer onSelect);

    /** The equipment catalog: every item by category, plus the starter kits. */
    void openCatalog(Player player);

    /** Multi-line human readout of a node's state and live measurements. */
    List<Component> describe(Node node);

    /** Closes all MCLectric GUIs (disable/reload). */
    void closeAll();
}
