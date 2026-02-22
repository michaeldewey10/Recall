package com.recall.ui;

import com.recall.model.ReplayEvent;
import com.recall.model.ReplayCombatEvent;
import com.recall.model.ReplayActorRefSnapshot;
import com.recall.model.ReplayItemSnapshot;
import com.recall.model.ReplayResourceSnapshot;
import com.recall.model.ReplaySession;
import com.recall.model.ReplayTickSnapshot;
import com.recall.storage.StoredReplayDescriptor;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.List;
import java.util.StringJoiner;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.Timer;
import net.runelite.client.ui.PluginPanel;

public class RecallPanel extends PluginPanel
{
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 11);
    private static final String[] EQUIPMENT_SLOT_NAMES =
    {
        "HEAD", "CAPE", "NECK", "WEAPON", "BODY", "SHIELD", "LEGS", "HANDS", "BOOTS", "RING", "AMMO"
    };

    private final Runnable startRecordingAction;
    private final Runnable stopRecordingAction;
    private final Runnable refreshSessionsAction;
    private final Consumer<StoredReplayDescriptor> loadStoredSessionAction;
    private final Consumer<ReplaySession> exportCsvAction;
    private final Consumer<ReplaySession> exportWebAction;
    private final IntConsumer replayIndexChangedAction;
    private final Consumer<ReplayTickSnapshot> requestSceneSnapshotAction;

    private final JLabel statusLabel = new JLabel("Idle");
    private final JLabel speedValueLabel = new JLabel("1.0x");
    private final JLabel timelineValueLabel = new JLabel("0 / 0");

    private final JButton recordButton = new JButton("Record");
    private final JButton playPauseButton = new JButton("Play");
    private final JButton stepBackButton = new JButton("-1");
    private final JButton stepForwardButton = new JButton("+1");
    private final JButton refreshSessionsButton = new JButton("Refresh");
    private final JButton loadSessionButton = new JButton("Load");
    private final JButton exportCsvButton = new JButton("Export CSV");
    private final JButton exportWebButton = new JButton("Export WEB");

    private final JSlider speedSlider = new JSlider(1, 8, 1);
    private final JSlider tickSlider = new JSlider(0, 0, 0);
    private final JComboBox<StoredReplayDescriptor> storedSessions = new JComboBox<>();

    private final JTextArea eventText = new JTextArea(8, 20);
    private final JTextArea analysisText = new JTextArea(8, 20);
    private final ReplayCanvas replayCanvas;

    private ReplaySession session;
    private boolean recording;
    private boolean playing;

    private final Timer playbackTimer;

    public RecallPanel(
        Runnable startRecordingAction,
        Runnable stopRecordingAction,
        Runnable refreshSessionsAction,
        Consumer<StoredReplayDescriptor> loadStoredSessionAction,
        Consumer<ReplaySession> exportCsvAction,
        Consumer<ReplaySession> exportWebAction,
        IntConsumer replayIndexChangedAction,
        Consumer<ReplayTickSnapshot> requestSceneSnapshotAction
    )
    {
        this.startRecordingAction = startRecordingAction;
        this.stopRecordingAction = stopRecordingAction;
        this.refreshSessionsAction = refreshSessionsAction;
        this.loadStoredSessionAction = loadStoredSessionAction;
        this.exportCsvAction = exportCsvAction;
        this.exportWebAction = exportWebAction;
        this.replayIndexChangedAction = replayIndexChangedAction;
        this.requestSceneSnapshotAction = requestSceneSnapshotAction;
        this.replayCanvas = new ReplayCanvas();

        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.PLAIN, 11f));

        add(createControlsPanel(), BorderLayout.NORTH);
        add(createDetailsPanel(), BorderLayout.CENTER);

        wireActions();

        playbackTimer = new Timer(600, evt -> {
            if (session == null || session.size() == 0)
            {
                stopPlayback();
                return;
            }

            int next = tickSlider.getValue() + 1;
            if (next >= session.size())
            {
                stopPlayback();
                return;
            }

            tickSlider.setValue(next);
            renderCurrentTick();
        });

        setStoredSessionsEnabled(false);
        exportCsvButton.setEnabled(false);
        exportWebButton.setEnabled(false);
        updateSpeedLabel();
        updateTimelineLabel();
        analysisText.setText("No replay loaded.");
        eventText.setText("No replay loaded.");
    }

    private JPanel createControlsPanel()
    {
        JPanel controls = new JPanel();
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));

        JPanel transportRow = new JPanel(new GridLayout(1, 4, 4, 0));
        recordButton.setToolTipText("Start/stop recording");
        stepBackButton.setToolTipText("Step back 1 tick");
        playPauseButton.setToolTipText("Play/pause timeline");
        stepForwardButton.setToolTipText("Step forward 1 tick");
        transportRow.add(recordButton);
        transportRow.add(stepBackButton);
        transportRow.add(playPauseButton);
        transportRow.add(stepForwardButton);
        controls.add(transportRow);

        JPanel statusRow = new JPanel(new BorderLayout());
        statusRow.add(statusLabel, BorderLayout.CENTER);
        controls.add(statusRow);

        controls.add(Box.createVerticalStrut(4));

        JPanel speedRow = new JPanel(new BorderLayout(8, 0));
        speedRow.add(new JLabel("Speed"), BorderLayout.WEST);
        speedSlider.setPaintTicks(false);
        speedSlider.setPaintLabels(false);
        speedRow.add(speedSlider, BorderLayout.CENTER);
        speedRow.add(speedValueLabel, BorderLayout.EAST);
        controls.add(speedRow);

        controls.add(Box.createVerticalStrut(4));

        JPanel timelineRow = new JPanel(new BorderLayout(8, 0));
        timelineRow.add(new JLabel("Timeline"), BorderLayout.WEST);
        tickSlider.setMinimum(0);
        tickSlider.setMaximum(0);
        tickSlider.setValue(0);
        timelineRow.add(tickSlider, BorderLayout.CENTER);
        timelineRow.add(timelineValueLabel, BorderLayout.EAST);
        controls.add(timelineRow);

        controls.add(Box.createVerticalStrut(6));

        JPanel savedLabelRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
        savedLabelRow.add(new JLabel("Saved sessions"));
        controls.add(savedLabelRow);

        JPanel savedComboRow = new JPanel(new BorderLayout());
        savedComboRow.add(storedSessions, BorderLayout.CENTER);
        controls.add(savedComboRow);

        controls.add(Box.createVerticalStrut(4));

        JPanel savedButtonsRow = new JPanel(new GridLayout(1, 4, 4, 0));
        loadSessionButton.setText("Load");
        refreshSessionsButton.setText("Sync");
        exportCsvButton.setText("CSV");
        exportWebButton.setText("WEB");
        loadSessionButton.setToolTipText("Load selected replay session");
        refreshSessionsButton.setToolTipText("Refresh stored session list");
        exportCsvButton.setToolTipText("Export loaded session to CSV");
        exportWebButton.setToolTipText("Export loaded session to web report JSON");
        savedButtonsRow.add(loadSessionButton);
        savedButtonsRow.add(refreshSessionsButton);
        savedButtonsRow.add(exportCsvButton);
        savedButtonsRow.add(exportWebButton);
        controls.add(savedButtonsRow);

        return controls;
    }

    private JTabbedPane createDetailsPanel()
    {
        eventText.setEditable(false);
        eventText.setLineWrap(true);
        eventText.setWrapStyleWord(true);
        eventText.setFont(MONO);

        analysisText.setEditable(false);
        analysisText.setLineWrap(true);
        analysisText.setWrapStyleWord(true);
        analysisText.setFont(MONO);

        JScrollPane tickScroll = new JScrollPane(eventText);
        tickScroll.setBorder(BorderFactory.createEmptyBorder());

        JScrollPane analysisScroll = new JScrollPane(analysisText);
        analysisScroll.setBorder(BorderFactory.createEmptyBorder());

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Scene", wrapCanvasContent());
        tabs.addTab("Tick", wrapTabContent(tickScroll));
        tabs.addTab("Analysis", wrapTabContent(analysisScroll));
        return tabs;
    }

    private JPanel wrapCanvasContent()
    {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(6, 4, 4, 4));
        panel.add(replayCanvas, BorderLayout.CENTER);
        return panel;
    }

    private static JPanel wrapTabContent(JScrollPane scrollPane)
    {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(6, 4, 4, 4));
        panel.add(scrollPane, BorderLayout.CENTER);
        return panel;
    }

    private void wireActions()
    {
        recordButton.addActionListener(evt -> toggleRecording());
        playPauseButton.addActionListener(evt -> togglePlayback());
        stepBackButton.addActionListener(evt -> step(-1));
        stepForwardButton.addActionListener(evt -> step(1));
        refreshSessionsButton.addActionListener(evt -> refreshSessionsAction.run());
        loadSessionButton.addActionListener(evt -> loadSelectedStoredSession());
        exportCsvButton.addActionListener(evt -> exportCurrentSession());
        exportWebButton.addActionListener(evt -> exportCurrentWebReport());

        speedSlider.addChangeListener(evt -> {
            updateSpeedLabel();
            updatePlaybackDelay();
        });

        tickSlider.addChangeListener(evt -> {
            updateTimelineLabel();
            if (!tickSlider.getValueIsAdjusting())
            {
                renderCurrentTick();
            }
        });
    }

    public void shutdown()
    {
        stopPlayback();
        replayCanvas.setSceneMapSnapshot(null);
    }

    public void setRecordingState(boolean recording, int capturedTicks)
    {
        this.recording = recording;
        recordButton.setText(recording ? "Stop" : "Record");
        setStatusLabel(recording ? "Recording " + capturedTicks + " ticks" : "Idle");
    }

    public void loadSession(ReplaySession session)
    {
        this.session = session;
        stopPlayback();

        if (session == null || session.size() == 0)
        {
            tickSlider.setMaximum(0);
            tickSlider.setValue(0);
            eventText.setText("No replay loaded.");
            replayCanvas.setTickSnapshot(null, -1, 0);
            replayCanvas.setSceneMapSnapshot(null);
            exportCsvButton.setEnabled(false);
            exportWebButton.setEnabled(false);
            replayIndexChangedAction.accept(-1);
            updateTimelineLabel();
            return;
        }

        tickSlider.setMaximum(session.size() - 1);
        tickSlider.setValue(session.size() - 1);
        exportCsvButton.setEnabled(true);
        exportWebButton.setEnabled(true);
        updateTimelineLabel();
        renderCurrentTick();
    }

    public void setStoredSessions(List<StoredReplayDescriptor> descriptors)
    {
        StoredReplayDescriptor selected = (StoredReplayDescriptor) storedSessions.getSelectedItem();
        String selectedFile = selected == null ? null : selected.getFileName();

        storedSessions.removeAllItems();
        for (StoredReplayDescriptor descriptor : descriptors)
        {
            storedSessions.addItem(descriptor);
        }

        if (selectedFile != null)
        {
            for (int i = 0; i < storedSessions.getItemCount(); i++)
            {
                StoredReplayDescriptor item = storedSessions.getItemAt(i);
                if (item.getFileName().equals(selectedFile))
                {
                    storedSessions.setSelectedIndex(i);
                    break;
                }
            }
        }

        setStoredSessionsEnabled(storedSessions.getItemCount() > 0);
    }

    public void setAnalysisText(String analysis)
    {
        analysisText.setText(analysis == null || analysis.trim().isEmpty() ? "No analysis available." : analysis);
        analysisText.setCaretPosition(0);
    }

    public void setStatusMessage(String message)
    {
        if (!recording)
        {
            setStatusLabel(message == null || message.isEmpty() ? "Idle" : message);
        }
    }

    public void previewLiveTick(ReplayTickSnapshot snapshot)
    {
        if (recording && session == null)
        {
            eventText.setText("Recording tick " + (snapshot == null ? "-" : snapshot.getTick()));
            replayCanvas.setTickSnapshot(snapshot, -1, 0);
            requestSceneSnapshotAction.accept(snapshot);
            replayIndexChangedAction.accept(-1);
        }
    }

    private void toggleRecording()
    {
        if (recording)
        {
            stopRecordingAction.run();
            return;
        }

        this.session = null;
        tickSlider.setMaximum(0);
        tickSlider.setValue(0);
        eventText.setText("Recording started. Stop to review.");
        replayCanvas.setTickSnapshot(null, -1, 0);
        replayCanvas.setSceneMapSnapshot(null);
        setAnalysisText("Recording in progress...");
        exportCsvButton.setEnabled(false);
        exportWebButton.setEnabled(false);
        stopPlayback();
        replayIndexChangedAction.accept(-1);
        updateTimelineLabel();
        startRecordingAction.run();
    }

    private void togglePlayback()
    {
        if (playing)
        {
            stopPlayback();
            return;
        }

        if (session == null || session.size() == 0)
        {
            return;
        }

        playing = true;
        playPauseButton.setText("Pause");
        updatePlaybackDelay();
        playbackTimer.start();
    }

    private void stopPlayback()
    {
        playing = false;
        playPauseButton.setText("Play");
        playbackTimer.stop();
    }

    private void step(int delta)
    {
        if (session == null || session.size() == 0)
        {
            return;
        }

        stopPlayback();
        int target = Math.max(0, Math.min(session.size() - 1, tickSlider.getValue() + delta));
        tickSlider.setValue(target);
        renderCurrentTick();
    }

    private void renderCurrentTick()
    {
        if (session == null || session.size() == 0)
        {
            eventText.setText("No replay loaded.");
            replayCanvas.setTickSnapshot(null, -1, 0);
            replayCanvas.setSceneMapSnapshot(null);
            replayIndexChangedAction.accept(-1);
            return;
        }

        int index = tickSlider.getValue();
        ReplayTickSnapshot snapshot = session.getTickAt(index);
        eventText.setText(formatTick(snapshot, index, session.size()));
        replayCanvas.setTickSnapshot(snapshot, index, session.size());
        requestSceneSnapshotAction.accept(snapshot);
        eventText.setCaretPosition(0);
        replayIndexChangedAction.accept(index);
        updateTimelineLabel();
    }

    public void setSceneMapSnapshot(SceneMapSnapshot sceneMapSnapshot)
    {
        replayCanvas.setSceneMapSnapshot(sceneMapSnapshot);
    }

    private void updatePlaybackDelay()
    {
        int delay = Math.max(50, 600 / speedSlider.getValue());
        playbackTimer.setDelay(delay);
    }

    private void updateSpeedLabel()
    {
        speedValueLabel.setText(String.format("%.1fx", speedSlider.getValue() * 1.0));
    }

    private void updateTimelineLabel()
    {
        int max = tickSlider.getMaximum();
        int current = tickSlider.getValue();
        int shownCurrent = max == 0 ? 0 : current + 1;
        int shownTotal = max == 0 ? 0 : max + 1;
        timelineValueLabel.setText(shownCurrent + " / " + shownTotal);
    }

    private void loadSelectedStoredSession()
    {
        StoredReplayDescriptor selected = (StoredReplayDescriptor) storedSessions.getSelectedItem();
        if (selected == null)
        {
            return;
        }

        loadStoredSessionAction.accept(selected);
    }

    private void exportCurrentSession()
    {
        if (session == null || session.size() == 0)
        {
            return;
        }

        exportCsvAction.accept(session);
    }

    private void exportCurrentWebReport()
    {
        if (session == null || session.size() == 0)
        {
            return;
        }

        exportWebAction.accept(session);
    }

    private void setStoredSessionsEnabled(boolean enabled)
    {
        storedSessions.setEnabled(enabled);
        loadSessionButton.setEnabled(enabled);
    }

    private static String formatTick(ReplayTickSnapshot snapshot, int index, int size)
    {
        if (snapshot == null)
        {
            return "No tick data.";
        }

        StringJoiner joiner = new StringJoiner(System.lineSeparator());
        joiner.add("Tick " + snapshot.getTick() + " (" + (index + 1) + "/" + size + ")");
        joiner.add("Plane: " + snapshot.getPlane());
        joiner.add(
            "Cycle/Base: " + snapshot.getGameCycle()
                + " | base=" + snapshot.getBaseX() + "," + snapshot.getBaseY()
                + " | instanced=" + snapshot.isInstancedRegion()
                + " | mapRegions=" + snapshot.getMapRegions().size()
        );
        ReplayActorRefSnapshot localTarget = snapshot.getLocalTarget();
        if (localTarget != null)
        {
            joiner.add(
                "Local target: " + localTarget.getLabel()
                    + " [" + (localTarget.getActorKind() == null ? "UNKNOWN" : localTarget.getActorKind().name()) + "]"
                    + " id=" + localTarget.getActorId()
                    + " @ " + localTarget.getWorldX() + "," + localTarget.getWorldY() + "," + localTarget.getPlane()
            );
        }
        else
        {
            joiner.add("Local target: none");
        }
        joiner.add("Actors: " + snapshot.getActors().size());
        joiner.add("Projectiles: " + snapshot.getProjectiles().size());
        joiner.add("Graphics objects: " + snapshot.getGraphics().size());
        joiner.add("Combat events: " + snapshot.getCombatEvents().size());
        joiner.add("Damage taken this tick: " + sumDamageTaken(snapshot.getCombatEvents()));
        joiner.add("Damage dealt this tick: " + sumDamageDealt(snapshot.getCombatEvents()));
        ReplayResourceSnapshot resources = snapshot.getResources();
        if (resources != null)
        {
            joiner.add(
                "Resources: HP " + resources.getHpCurrent() + "/" + resources.getHpBase()
                    + " | Prayer " + resources.getPrayerCurrent() + "/" + resources.getPrayerBase()
                    + " | Run " + resources.getRunEnergy()
            );
            joiner.add(
                "Combat stats: Atk " + resources.getAttackCurrent() + "/" + resources.getAttackBase()
                    + " | Str " + resources.getStrengthCurrent() + "/" + resources.getStrengthBase()
                    + " | Def " + resources.getDefenceCurrent() + "/" + resources.getDefenceBase()
                    + " | Rng " + resources.getRangedCurrent() + "/" + resources.getRangedBase()
                    + " | Mag " + resources.getMagicCurrent() + "/" + resources.getMagicBase()
            );
            joiner.add(
                "Combat state: Spec " + resources.getSpecialAttackEnergy()
                    + " | Poison " + resources.getPoisonValue()
                    + " | Weight " + resources.getWeight()
                    + " | Active prayers: " + formatPrayers(resources.getActivePrayers())
            );
        }
        else
        {
            joiner.add("Resources: n/a");
        }
        joiner.add("Equipment: " + formatEquipment(snapshot.getEquipment()));
        joiner.add("Inventory: " + formatInventory(snapshot.getInventory()));
        joiner.add("");

        if (!snapshot.getCombatEvents().isEmpty())
        {
            joiner.add("Combat:");
            int shownCombat = 0;
            for (ReplayCombatEvent combat : snapshot.getCombatEvents())
            {
                if (shownCombat >= 12)
                {
                    joiner.add("... " + (snapshot.getCombatEvents().size() - shownCombat) + " more combat events");
                    break;
                }

                joiner.add(
                    combat.getSourceLabel() + " -> " + combat.getTargetLabel()
                        + " | " + combat.getHitsplatCategory()
                        + " | amount=" + combat.getAmount()
                        + " | type=" + combat.getHitsplatType()
                        + " | toMe=" + combat.isDamageToLocal()
                        + " | byMe=" + combat.isDamageByLocal()
                );
                shownCombat++;
            }
            joiner.add("");
        }

        List<ReplayEvent> events = snapshot.getEvents();
        if (events.isEmpty())
        {
            joiner.add("No non-combat events captured for this tick.");
            return joiner.toString();
        }

        int shown = 0;
        for (ReplayEvent event : events)
        {
            if (shown >= 15)
            {
                joiner.add("... " + (events.size() - shown) + " more");
                break;
            }

            joiner.add(event.getType() + " | " + event.getSubject() + " | " + event.getDetails());
            shown++;
        }

        return joiner.toString();
    }

    private static String formatEquipment(List<ReplayItemSnapshot> equipment)
    {
        if (equipment == null || equipment.isEmpty())
        {
            return "none";
        }

        StringJoiner joiner = new StringJoiner(", ");
        int shown = 0;
        for (ReplayItemSnapshot item : equipment)
        {
            if (shown >= 8)
            {
                joiner.add("... +" + (equipment.size() - shown));
                break;
            }

            int slot = item.getSlot();
            String slotLabel = slot >= 0 && slot < EQUIPMENT_SLOT_NAMES.length
                ? EQUIPMENT_SLOT_NAMES[slot]
                : "SLOT_" + slot;
            joiner.add(slotLabel + "=" + item.getItemId() + "x" + item.getQuantity());
            shown++;
        }
        return joiner.toString();
    }

    private static String formatInventory(List<ReplayItemSnapshot> inventory)
    {
        if (inventory == null || inventory.isEmpty())
        {
            return "none";
        }

        StringJoiner joiner = new StringJoiner(", ");
        int shown = 0;
        for (ReplayItemSnapshot item : inventory)
        {
            if (shown >= 10)
            {
                joiner.add("... +" + (inventory.size() - shown));
                break;
            }

            joiner.add("SLOT_" + item.getSlot() + "=" + item.getItemId() + "x" + item.getQuantity());
            shown++;
        }
        return joiner.toString();
    }

    private static String formatPrayers(List<String> activePrayers)
    {
        if (activePrayers == null || activePrayers.isEmpty())
        {
            return "none";
        }
        return String.join(", ", activePrayers);
    }

    private static int sumDamageTaken(List<ReplayCombatEvent> combatEvents)
    {
        int out = 0;
        for (ReplayCombatEvent event : combatEvents)
        {
            if (event.isDamageToLocal() && event.getAmount() > 0)
            {
                out += event.getAmount();
            }
        }
        return out;
    }

    private static int sumDamageDealt(List<ReplayCombatEvent> combatEvents)
    {
        int out = 0;
        for (ReplayCombatEvent event : combatEvents)
        {
            if (event.isDamageByLocal() && event.getAmount() > 0)
            {
                out += event.getAmount();
            }
        }
        return out;
    }

    private void setStatusLabel(String message)
    {
        String text = message == null ? "Idle" : message.trim();
        if (text.isEmpty())
        {
            text = "Idle";
        }

        statusLabel.setToolTipText(text);
        statusLabel.setText(ellipsize(text, 34));
    }

    private static String ellipsize(String text, int maxLen)
    {
        if (text == null || text.length() <= maxLen)
        {
            return text;
        }
        if (maxLen <= 3)
        {
            return text.substring(0, maxLen);
        }
        return text.substring(0, maxLen - 3) + "...";
    }
}
