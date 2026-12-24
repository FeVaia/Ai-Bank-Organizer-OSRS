package com.aibankorganizer;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.inject.Inject;
import com.google.gson.Gson;
import okhttp3.OkHttpClient;
import javax.swing.SwingUtilities;
import net.runelite.api.*;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.widgets.Widget;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.*;
import net.runelite.client.plugins.banktags.*;
import net.runelite.client.plugins.banktags.tabs.Layout;
import net.runelite.client.plugins.banktags.tabs.LayoutManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

@PluginDescriptor(name = "AI Bank Organizer", internalName = "ai-bank-organizer", description = "Preview and apply client-side bank layouts. Optional OpenAI data sharing on explicit request.", tags = {"bank", "tags", "layout", "ai", "organizer"}, enabledByDefault = false)
@PluginDependency(BankTagsPlugin.class)
public class AiBankOrganizerPlugin extends Plugin
{
    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private ItemManager itemManager;
    @Inject private ClientToolbar toolbar;
    @Inject private BankTagsService bankTags;
    @Inject private TagManager tags;
    @Inject private LayoutManager layouts;
    @Inject private OkHttpClient httpClient;
    @Inject private Gson gson;

    private OrganizerPanel panel;
    private NavigationButton navigation;
    private String tag;
    private volatile boolean running;
    private final AtomicInteger epoch = new AtomicInteger();

    @Override protected void startUp()
    {
        running = true;
        tag = "aibo-" + UUID.randomUUID().toString();
        String currentTag = tag;
        clientThread.invoke(() -> { if (running && currentTag.equals(tag)) tags.registerTag(currentTag, itemId -> true); });
        panel = new OrganizerPanel(this, itemManager, httpClient, gson);
        navigation = NavigationButton.builder().tooltip("AI Bank Organizer").icon(icon()).priority(7).panel(panel).build();
        toolbar.addNavigation(navigation);
    }

    @Override protected void shutDown()
    {
        running = false;
        epoch.incrementAndGet();
        if (panel != null) panel.dispose();
        if (navigation != null) toolbar.removeNavigation(navigation);
        final String old = tag;
        clientThread.invoke(() -> {
            if (old != null && old.equals(bankTags.getActiveTag())) bankTags.closeBankTag();
            if (old != null) { tags.unregisterTag(old); layouts.removeLayout(old); }
        });
        panel = null;
    }

    @Subscribe public void onGameStateChanged(GameStateChanged e)
    {
        if (e.getGameState() == GameState.LOGIN_SCREEN || e.getGameState() == GameState.LOGGING_IN || e.getGameState() == GameState.HOPPING)
        {
            epoch.incrementAndGet();
            if (panel != null) SwingUtilities.invokeLater(() -> { if (panel != null) panel.reset("Open your bank and scan again."); });
        }
    }

    private boolean bankOpen()
    {
        Widget w = client.getWidget(InterfaceID.Bankmain.FRAME);
        return client.getGameState() == GameState.LOGGED_IN && w != null && !w.isHidden();
    }

    private List<BankItem> readBank()
    {
        if (!bankOpen()) throw new IllegalStateException("Open your bank in-game first.");
        ItemContainer bank = client.getItemContainer(InventoryID.BANK);
        if (bank == null) throw new IllegalStateException("Bank contents are not loaded yet. Try again.");
        Map<Integer, BankItem> items = new LinkedHashMap<>();
        for (Item item : bank.getItems())
        {
            if (item == null || item.getId() <= 0 || item.getId() == ItemID.BANK_FILLER) continue;
            int id = itemManager.canonicalize(item.getId());
            if (id <= 0) continue;
            ItemComposition definition = itemManager.getItemComposition(id);
            String name = definition.getName();
            if (name == null || name.isBlank()) name = "Item " + id;
            int quantity = Math.max(item.getQuantity(), 0);
            BankItem current = items.get(id);
            if (current != null) quantity = (int) Math.min(Integer.MAX_VALUE, (long) current.quantity + quantity);
            items.put(id, new BankItem(id, name, quantity));
        }
        return new ArrayList<>(items.values());
    }

    void scan()
    {
        final int request = epoch.incrementAndGet();
        clientThread.invoke(() -> {
            if (!running || epoch.get() != request) return;
            try
            {
                List<BankItem> current = readBank();
                if (current.isEmpty()) throw new IllegalStateException("Your bank has no items to organize.");
                SwingUtilities.invokeLater(() -> { if (running && epoch.get() == request && panel != null) panel.loadBank(current); });
            }
            catch (RuntimeException e) { message(e instanceof IllegalStateException ? e.getMessage() : "Bank scan failed. Open the bank and try again."); }
        });
    }

    void apply(LayoutEngine.Plan plan)
    {
        final int request = epoch.get();
        clientThread.invoke(() -> {
            if (!running || epoch.get() != request) return;
            try
            {
                Set<Integer> current = new HashSet<>();
                for (BankItem item : readBank()) current.add(item.id);
                if (!current.equals(plan.ids())) throw new IllegalStateException("Bank items have changed. Scan again before applying.");
                if (tag.equals(bankTags.getActiveTag())) bankTags.closeBankTag();
                // Only RuneLite's public tag/layout APIs; no item action, client script calls, or simulated input.
                Layout layout = new Layout(tag, plan.positions());
                layouts.saveLayout(layout);
                bankTags.openBankTag(tag, BankTagsService.OPTION_ITEMS_NOT_IN_LAYOUT_AT_BOTTOM | BankTagsService.OPTION_HIDE_TAG_NAME);
                message("Applied " + plan.style.title + ". Original bank order is untouched.");
            }
            catch (RuntimeException e) { message(e instanceof IllegalStateException ? e.getMessage() : "The layout could not be applied. Verify Bank Tags is enabled."); }
        });
    }

    void restore()
    {
        clientThread.invoke(() -> {
            if (tag != null && tag.equals(bankTags.getActiveTag())) bankTags.closeBankTag();
            if (tag != null) layouts.removeLayout(tag);
            message("Original view restored. No server-side items were moved.");
        });
    }

    private void message(String text)
    {
        if (running) SwingUtilities.invokeLater(() -> { if (running && panel != null) panel.status(text); });
    }

    private static BufferedImage icon()
    {
        BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x1E293B)); g.fillRoundRect(2, 2, 28, 28, 9, 9);
        Color[] colors = { new Color(0xE3BC69), new Color(0x72D7CE), new Color(0xE3BC69), new Color(0x72D7CE) };
        for (int i = 0; i < 4; i++) { g.setColor(colors[i]); g.fillRoundRect(7 + (i % 2) * 10, 7 + (i / 2) * 10, 8, 8, 3, 3); }
        g.dispose(); return image;
    }
}
