package com.aibankorganizer;

import com.google.gson.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.io.*;
import java.util.stream.Collectors;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import net.runelite.client.util.Filepath;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.PluginPanel;

final class OrganizerPanel extends PluginPanel
{
    private static final long serialVersionUID = 1L;
    private final AiBankOrganizerPlugin plugin;
    private final ItemManager itemManager;
    private final OkHttpClient httpClient;
    private final Gson gson;
    private volatile Call activeCall;
    private final JButton scan = new JButton("Scan bank");
    private final JButton preview = new JButton("Preview layout");
    private final JButton apply = new JButton("Apply layout");
    private final JButton restore = new JButton("Restore original view");
    private final JButton AI = new JButton("Classify with OpenAI");
    private final JButton copy = new JButton("Copy prompt for ChatGPT");
    private final JButton paste = new JButton("Paste ChatGPT result");
    private final JButton save = new JButton("Save preset file");
    private final JButton load = new JButton("Load preset file");
    private final JComboBox<LayoutEngine.Style> styles = new JComboBox<>(LayoutEngine.Style.values());
    private final JTextArea status = textArea("Open your OSRS bank, then scan it.");
    private final JTextArea summary = textArea("No bank scanned yet.");
    private List<BankItem> bank = Collections.emptyList();
    private List<LayoutEngine.Plan> plans = Collections.emptyList();
    private Map<Integer, LayoutEngine.Category> assignments = new HashMap<>();
    private SwingWorker<Map<Integer, LayoutEngine.Category>, Void> worker;
    private long generation;
    private boolean aiClassified;

    OrganizerPanel(AiBankOrganizerPlugin plugin, ItemManager itemManager, OkHttpClient httpClient, Gson gson)
    {
        this.plugin = plugin; this.itemManager = itemManager; this.httpClient = httpClient; this.gson = gson;
        setLayout(new BorderLayout());
        JPanel content = new JPanel(); content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(new EmptyBorder(7, 8, 8, 8));
        JLabel heading = new JLabel("AI BANK ORGANIZER"); heading.setForeground(new Color(0xE3BC69)); heading.setFont(heading.getFont().deriveFont(Font.BOLD, 14));
        addRow(content, heading); addRow(content, scan); addRow(content, status);
        addRow(content, new JSeparator());
        addRow(content, new JLabel("Choose a layout")); addRow(content, styles); addRow(content, summary);
        addRow(content, preview); addRow(content, apply); addRow(content, restore);
        addRow(content, new JSeparator());
        addRow(content, new JLabel("Optional AI classification"));
        addRow(content, textArea("Local sorting is free. Use ChatGPT via copy/paste or your own API key for enhanced categorization."));
        addRow(content, AI); addRow(content, copy); addRow(content, paste);
        addRow(content, new JSeparator());
        addRow(content, new JLabel("Presets")); addRow(content, save); addRow(content, load);
        addRow(content, textArea("Virtual layouts only. No physical bank items are moved."));
        add(content, BorderLayout.NORTH);
        scan.addActionListener(e -> { reset("Scanning bank…"); plugin.scan(); });
        styles.addActionListener(e -> updateSummary());
        preview.addActionListener(e -> showPreview());
        apply.addActionListener(e -> { LayoutEngine.Plan p = selected(); if (p != null) plugin.apply(p); });
        restore.addActionListener(e -> plugin.restore());
        copy.addActionListener(e -> copyPrompt());
        paste.addActionListener(e -> pasteResult());
        AI.addActionListener(e -> requestAi());
        save.addActionListener(e -> savePreset());
        load.addActionListener(e -> loadPreset());
        refresh();
    }

    private static JTextArea textArea(String message)
    {
        JTextArea a = new JTextArea(message); a.setEditable(false); a.setLineWrap(true); a.setWrapStyleWord(true);
        a.setOpaque(false); a.setFocusable(false); a.setBorder(new EmptyBorder(2, 2, 2, 2)); a.setColumns(18); return a;
    }

    private static void addRow(JPanel parent, JComponent component)
    {
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        if (!(component instanceof JTextArea)) component.setMaximumSize(new Dimension(Integer.MAX_VALUE, component.getPreferredSize().height));
        parent.add(component); parent.add(Box.createVerticalStrut(5));
    }

    void status(String text) { status.setText(text); revalidate(); repaint(); }

    void reset(String message)
    {
        generation++;
        if (worker != null) worker.cancel(true);
        if (activeCall != null) activeCall.cancel();
        activeCall = null;
        worker = null;
        bank = Collections.emptyList(); plans = Collections.emptyList(); assignments.clear(); aiClassified = false;
        status(message); updateSummary(); refresh();
    }

    void dispose() { reset("Plugin disabled."); }

    void loadBank(List<BankItem> items)
    {
        bank = Collections.unmodifiableList(new ArrayList<>(items));
        assignments = new HashMap<>(); aiClassified = false;
        regenerate();
        status("Scanned " + bank.size() + " item types, including placeholders. Three layouts are ready.");
    }

    private void regenerate()
    {
        plans = LayoutEngine.generate(bank, assignments, aiClassified);
        updateSummary(); refresh();
    }

    private LayoutEngine.Plan selected()
    {
        Object style = styles.getSelectedItem();
        for (LayoutEngine.Plan p : plans) if (p.style == style) return p;
        return null;
    }

    private void updateSummary()
    {
        LayoutEngine.Plan p = selected();
        if (p == null) { summary.setText("No bank scanned yet."); return; }
        StringBuilder s = new StringBuilder(p.style.description).append("\n\n");
        s.append(p.count()).append(" item types • ").append(p.ai ? "AI-assisted" : "Local classification").append('\n');
        for (LayoutEngine.Group g : p.groups) s.append("\n").append(g.title).append(": ").append(g.items.size());
        summary.setText(s.toString()); revalidate(); repaint();
    }

    private void refresh()
    {
        boolean ready = !bank.isEmpty();
        boolean idle = worker == null;
        styles.setEnabled(ready); preview.setEnabled(ready); apply.setEnabled(ready); AI.setEnabled(ready && idle);
        copy.setEnabled(ready); paste.setEnabled(ready && idle); save.setEnabled(ready); load.setEnabled(ready && idle);
    }

    private void showPreview()
    {
        LayoutEngine.Plan p = selected(); if (p == null) return;
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), p.style.title + " — Bank preview", Dialog.ModalityType.MODELESS);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JPanel root = new JPanel(new BorderLayout(8, 8)); root.setBorder(new EmptyBorder(12, 12, 12, 12));
        JTextArea header = textArea(p.style.description + "\n" + p.count() + " item types. Hover over an icon to see its item name and quantity."); root.add(header, BorderLayout.NORTH);
        Map<Integer, BankItem> items = new HashMap<>(); for (BankItem i : bank) items.put(i.id, i);
        JPanel grid = new JPanel(new GridLayout(0, 8, 3, 3));
        grid.setBackground(new Color(0x202426));
        for (int id : p.positions())
        {
            JLabel slot = new JLabel(); slot.setHorizontalAlignment(SwingConstants.CENTER); slot.setPreferredSize(new Dimension(42, 38));
            slot.setOpaque(true); slot.setBackground(new Color(0x30373B));
            BankItem item = items.get(id);
            if (item != null)
            {
                slot.setToolTipText(item.name.replace("<", "&lt;") + " — " + item.quantity + (item.quantity == 0 ? " (placeholder)" : ""));
                itemManager.getImage(item.id, item.quantity, item.quantity > 1).addTo(slot);
            }
            grid.add(slot);
        }
        JPanel top = new JPanel(new BorderLayout()); top.add(grid, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(top); scroll.setPreferredSize(new Dimension(390, 390)); scroll.getVerticalScrollBar().setUnitIncrement(38);
        root.add(scroll, BorderLayout.CENTER);
        JButton choose = new JButton("Apply this layout");
        final long created = generation;
        choose.addActionListener(e -> { if (generation == created) plugin.apply(p); else status("Preview is out of date. Reopen preview."); dialog.dispose(); });
        JButton close = new JButton("Close"); close.addActionListener(e -> dialog.dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT)); buttons.add(close); buttons.add(choose);
        root.add(buttons, BorderLayout.SOUTH); dialog.setContentPane(root); dialog.pack(); dialog.setLocationRelativeTo(this); dialog.setVisible(true);
    }

    private void copyPrompt()
    {
        if (JOptionPane.showConfirmDialog(this, "Copy item names and IDs (not usernames, passwords or quantities) to your clipboard? You may choose to send this data to ChatGPT yourself.", "Copy bank data", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(AiClassifier.instructions(bank)), null); status("Prompt copied. Paste it into ChatGPT, then paste the JSON result here."); }
        catch (RuntimeException ex) { status("Could not access clipboard."); }
    }

    private void pasteResult()
    {
        JTextArea box = new JTextArea(12, 35); box.setLineWrap(true); box.setWrapStyleWord(true);
        if (JOptionPane.showConfirmDialog(this, new JScrollPane(box), "Paste ChatGPT's classification JSON", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try { applyAssignments(AiClassifier.parse(box.getText(), bank)); }
        catch (RuntimeException ex) { status("Invalid classification. Use exactly the requested JSON with unique IDs from the scanned bank."); }
    }

    private void requestAi()
    {
        JPanel form = new JPanel(new GridLayout(0, 1, 4, 4));
        form.add(textArea("This sends your bank item IDs and names directly to api.openai.com. Your IP address will be submitted to a third-party server not controlled or verified by RuneLite developers. It does not send quantities, character names, bank PINs or game credentials. OpenAI API billing applies. The key is used only for this request and is not saved."));
        form.add(new JLabel("Your OpenAI API key")); JPasswordField password = new JPasswordField(26); form.add(password);
        form.add(new JLabel("Model")); JTextField model = new JTextField(AiClassifier.DEFAULT_MODEL); form.add(model);
        if (JOptionPane.showConfirmDialog(this, form, "Send bank data to OpenAI?", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) { password.setText(""); return; }
        final char[] key = password.getPassword(); password.setText("");
        if (key.length == 0) { status("Enter your own OpenAI API key, or use ChatGPT copy/paste instead."); return; }
        final List<BankItem> snapshot = new ArrayList<>(bank); final long started = generation; final String modelName = model.getText().trim();
        worker = new SwingWorker<Map<Integer, LayoutEngine.Category>, Void>()
        {
            @Override protected Map<Integer, LayoutEngine.Category> doInBackground() throws Exception
            {
                try { return AiClassifier.request(httpClient, snapshot, key, modelName, call -> { activeCall = call; if (isCancelled()) call.cancel(); }); }
                finally { Arrays.fill(key, '\0'); }
            }
            @Override protected void done()
            {
                Arrays.fill(key, '\0');
                if (generation != started || worker != this) return;
                activeCall = null; worker = null; refresh();
                try { if (!isCancelled()) applyAssignments(get()); }
                catch (Exception ex) { Throwable cause = ex.getCause(); status(cause instanceof IOException ? cause.getMessage() : "AI classification failed. Local previews remain available."); }
            }
        };
        status("Generating AI categories… local layouts are still available."); refresh(); worker.execute();
    }

    private void applyAssignments(Map<Integer, LayoutEngine.Category> result)
    {
        assignments = new HashMap<>(result); aiClassified = true; generation++; regenerate();
        status("AI classified " + result.size() + " of " + bank.size() + " item types. Any missing items were classified locally. Preview a layout before applying.");
    }

    private void savePreset()
    {
        LayoutEngine.Plan p = selected(); if (p == null) return;
        List<Filepath> chosen = new Filepath.Chooser().setIsSave().setAcceptsFiles().setFileName("ai-bank-preset.json").setDefaultExtension("json").addExtensionFilter("Layout preset", "json").showDialog(this);
        if (chosen == null || chosen.isEmpty()) return;
        Filepath file = chosen.get(0);
        if (file.exists() && JOptionPane.showConfirmDialog(this, "Overwrite this preset file?", "Confirm overwrite", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try
        {
            JsonObject root = new JsonObject(); root.addProperty("version", 1); root.addProperty("style", p.style.name()); root.addProperty("ai", aiClassified);
            JsonArray groups = new JsonArray();
            Map<LayoutEngine.Category, JsonArray> byCategory = new EnumMap<>(LayoutEngine.Category.class);
            for (BankItem item : bank) byCategory.computeIfAbsent(assignments.getOrDefault(item.id, LayoutEngine.classify(item)), c -> new JsonArray()).add(item.id);
            for (Map.Entry<LayoutEngine.Category, JsonArray> entry : byCategory.entrySet()) { JsonObject g = new JsonObject(); g.addProperty("category", entry.getKey().name()); g.add("ids", entry.getValue()); groups.add(g); }
            root.add("groups", groups);
            file.write(gson.newBuilder().setPrettyPrinting().create().toJson(root)); status("Preset saved locally.");
        }
        catch (IOException | RuntimeException e) { status("Unable to save preset file."); }
    }

    private void loadPreset()
    {
        List<Filepath> chosen = new Filepath.Chooser().setIsOpen().setAcceptsFiles().addExtensionFilter("Layout preset", "json").showDialog(this);
        if (chosen == null || chosen.isEmpty()) return;
        try
        {
            Filepath file = chosen.get(0); if (file.size() > 2_000_000) throw new IOException("File too large");
            String data;
            try (BufferedReader reader = file.openBufferedReader()) { data = reader.lines().collect(Collectors.joining("\n")); }
            JsonObject root = new JsonParser().parse(data).getAsJsonObject();
            if (root.get("version").getAsInt() != 1) throw new IllegalArgumentException("Unsupported preset version");
            LayoutEngine.Style style = LayoutEngine.Style.valueOf(root.get("style").getAsString());
            Map<Integer, LayoutEngine.Category> loaded = AiClassifier.parse(data, bank);
            assignments = new HashMap<>(loaded); aiClassified = root.has("ai") && root.get("ai").getAsBoolean(); generation++; regenerate(); styles.setSelectedItem(style);
            status("Preset loaded. New items are classified locally. Preview before applying.");
        }
        catch (RuntimeException | IOException e) { status("Could not load preset. Scan the matching bank and choose a compatible preset file."); }
    }
}
