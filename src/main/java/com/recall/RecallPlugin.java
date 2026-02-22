package com.recall;

import com.google.inject.Provides;
import com.recall.analysis.ReplayAnalysisSummary;
import com.recall.analysis.ReplayAnalyzer;
import com.recall.model.ActorKind;
import com.recall.model.ReplayCombatEvent;
import com.recall.model.ReplayEventType;
import com.recall.model.ReplaySession;
import com.recall.model.ReplayTickSnapshot;
import com.recall.recording.ActorInstanceTracker;
import com.recall.recording.RecallRecorder;
import com.recall.storage.ReplayStorageService;
import com.recall.storage.StoredReplayDescriptor;
import com.recall.ui.RecallPanel;
import com.recall.ui.SceneMapSnapshot;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.SpritePixels;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GraphicsObjectCreated;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.InteractingChanged;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.ProjectileMoved;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

@Slf4j
@PluginDescriptor(
    name = "Recall",
    description = "Tick replay recorder and analyzer",
    tags = {"replay", "recording", "analysis"},
    enabledByDefault = true
)
public class RecallPlugin extends Plugin
{
    private static final int MAX_VARBIT_EVENTS_PER_TICK = 4;
    private static final int MAX_ITEM_CONTAINER_EVENTS_PER_TICK = 6;
    private static final int MAX_PROJECTILE_EVENTS_PER_TICK = 20;
    private static final int MAX_STAT_EVENTS_PER_TICK = 12;

    @Inject
    private Client client;

    @Inject
    private ClientToolbar clientToolbar;

    @Inject
    private RecallConfig config;

    @Inject
    private RecallRecorder recorder;

    @Inject
    private ActorInstanceTracker actorInstanceTracker;

    @Inject
    private ReplayStorageService storageService;

    @Inject
    private ReplayAnalyzer replayAnalyzer;

    @Inject
    private ClientThread clientThread;

    private RecallPanel panel;
    private NavigationButton navButton;

    private ReplaySession activeReplaySession;
    private ReplayTickSnapshot activeReplayTick;
    private int activeReplayIndex = -1;

    private int varbitTick = Integer.MIN_VALUE;
    private int varbitEventsInTick;
    private int itemContainerTick = Integer.MIN_VALUE;
    private int itemContainerEventsInTick;
    private int projectileTick = Integer.MIN_VALUE;
    private int projectileEventsInTick;
    private int statTick = Integer.MIN_VALUE;
    private int statEventsInTick;
    private final Map<Actor, Actor> lastAttackerByTarget = new IdentityHashMap<>();

    private final AtomicReference<SceneMapSnapshot> sceneMapSnapshotRef = new AtomicReference<>();

    @Provides
    RecallConfig provideConfig(ConfigManager configManager)
    {
        return configManager.getConfig(RecallConfig.class);
    }

    @Override
    protected void startUp()
    {
        panel = new RecallPanel(
            this::startRecording,
            this::stopRecording,
            this::refreshStoredSessions,
            this::loadStoredSession,
            this::exportSessionCsv,
            this::exportSessionWeb,
            this::onReplayIndexChanged,
            this::requestSceneSnapshot
        );

        navButton = NavigationButton.builder()
            .tooltip("Recall Replay")
            .priority(8)
            .icon(createIcon())
            .panel(panel)
            .build();

        clientToolbar.addNavigation(navButton);
        panel.setRecordingState(false, 0);
        panel.setAnalysisText("No replay loaded.");
        refreshStoredSessions();
        syncOverlayState();

        log.info("Recall started");
    }

    @Override
    protected void shutDown()
    {
        stopRecording();

        if (panel != null)
        {
            panel.shutdown();
            panel = null;
        }

        if (navButton != null)
        {
            clientToolbar.removeNavigation(navButton);
            navButton = null;
        }

        activeReplaySession = null;
        activeReplayTick = null;
        activeReplayIndex = -1;
        sceneMapSnapshotRef.set(null);

        log.info("Recall stopped");
    }

    @Subscribe
    public void onGameTick(GameTick tick)
    {
        if (!recorder.isRecording())
        {
            return;
        }

        try
        {
            recorder.captureTick();

            ReplayTickSnapshot latest = recorder.getLatestSnapshot();
            int capturedTicks = recorder.getCapturedTickCount();

            activeReplaySession = null;
            activeReplayIndex = -1;
            activeReplayTick = latest;
            syncOverlayState();

            onUiThread(() -> {
                if (panel != null)
                {
                    panel.setRecordingState(true, capturedTicks);
                    panel.previewLiveTick(latest);
                }
            });
        }
        catch (Exception ex)
        {
            log.error("Recall failed during tick capture", ex);
            stopRecording();
        }
    }

    @Subscribe
    public void onAnimationChanged(AnimationChanged event)
    {
        if (!recorder.isRecording() || event.getActor() == null)
        {
            return;
        }

        recorder.addEvent(
            ReplayEventType.ANIMATION_CHANGED,
            actorLabel(event.getActor()),
            "animation=" + event.getActor().getAnimation()
        );
    }

    @Subscribe
    public void onHitsplatApplied(HitsplatApplied event)
    {
        if (!recorder.isRecording() || event.getActor() == null)
        {
            return;
        }

        int tick = client.getTickCount();
        actorInstanceTracker.sync(client, tick);

        Hitsplat hitsplat = event.getHitsplat();
        int amount = hitsplat == null ? -1 : hitsplat.getAmount();
        int hitsplatType = hitsplat == null ? -1 : hitsplat.getHitsplatType();

        Actor target = event.getActor();
        Actor inferredSource = inferSourceActor(target, hitsplat);
        String sourceInference = inferredSource == null ? "unknown" : "interaction";

        Actor local = client.getLocalPlayer();
        boolean toLocal = local != null && target == local;
        boolean byLocal = (hitsplat != null && hitsplat.isMine()) || (local != null && inferredSource == local);

        recorder.addCombatEvent(new ReplayCombatEvent(
            tick,
            inferredSource == null ? "Unknown" : actorLabel(inferredSource),
            actorKind(inferredSource, client.getLocalPlayer()),
            actorId(inferredSource),
            actorInstanceTracker.resolveActorInstanceId(inferredSource, tick, local),
            actorLabel(target),
            actorKind(target, client.getLocalPlayer()),
            actorId(target),
            actorInstanceTracker.resolveActorInstanceId(target, tick, local),
            amount,
            hitsplatType,
            classifyHitsplat(hitsplatType),
            hitsplat != null && hitsplat.isMine(),
            hitsplat != null && hitsplat.isOthers(),
            toLocal,
            byLocal,
            hitsplat == null ? -1 : hitsplat.getDisappearsOnGameCycle(),
            sourceInference
        ));

        recorder.addEvent(
            ReplayEventType.HITSPLAT_APPLIED,
            actorLabel(event.getActor()),
            "damage=" + amount + ", type=" + classifyHitsplat(hitsplatType)
        );
    }

    @Subscribe
    public void onInteractingChanged(InteractingChanged event)
    {
        if (!recorder.isRecording() || event.getSource() == null)
        {
            return;
        }

        Actor source = event.getSource();
        Actor target = event.getTarget();
        if (target == null)
        {
            return;
        }

        lastAttackerByTarget.put(target, source);
        recorder.addEvent(
            ReplayEventType.COMBAT_INTERACTION,
            actorLabel(source),
            "target=" + actorLabel(target)
        );
    }

    @Subscribe
    public void onActorDeath(ActorDeath event)
    {
        if (!recorder.isRecording() || event.getActor() == null)
        {
            return;
        }

        recorder.addEvent(
            ReplayEventType.ACTOR_DEATH,
            actorLabel(event.getActor()),
            "died"
        );
    }

    @Subscribe
    public void onVarbitChanged(VarbitChanged event)
    {
        if (!recorder.isRecording() || !config.captureVarbitChanges())
        {
            return;
        }

        int tick = client.getTickCount();
        if (tick != varbitTick)
        {
            varbitTick = tick;
            varbitEventsInTick = 0;
        }

        if (varbitEventsInTick >= MAX_VARBIT_EVENTS_PER_TICK)
        {
            return;
        }

        varbitEventsInTick++;
        recorder.addEvent(
            ReplayEventType.VARBIT_CHANGED,
            "Varbits",
            "client state updated"
        );
    }

    @Subscribe
    public void onItemContainerChanged(ItemContainerChanged event)
    {
        if (!recorder.isRecording())
        {
            return;
        }

        int tick = client.getTickCount();
        if (tick != itemContainerTick)
        {
            itemContainerTick = tick;
            itemContainerEventsInTick = 0;
        }

        if (itemContainerEventsInTick >= MAX_ITEM_CONTAINER_EVENTS_PER_TICK)
        {
            return;
        }

        itemContainerEventsInTick++;
        recorder.addEvent(
            ReplayEventType.INVENTORY_CHANGED,
            "Container",
            "containerId=" + event.getContainerId()
        );
    }

    @Subscribe
    public void onStatChanged(StatChanged event)
    {
        if (!recorder.isRecording() || event == null || !isCombatRelevantSkill(event.getSkill()))
        {
            return;
        }

        int tick = client.getTickCount();
        if (tick != statTick)
        {
            statTick = tick;
            statEventsInTick = 0;
        }

        if (statEventsInTick >= MAX_STAT_EVENTS_PER_TICK)
        {
            return;
        }

        statEventsInTick++;
        recorder.addEvent(
            ReplayEventType.STAT_CHANGED,
            event.getSkill().name(),
            "xp=" + event.getXp() + ", level=" + event.getLevel() + ", boosted=" + event.getBoostedLevel()
        );
    }

    @Subscribe
    public void onGraphicsObjectCreated(GraphicsObjectCreated event)
    {
        if (!recorder.isRecording() || event.getGraphicsObject() == null)
        {
            return;
        }

        try
        {
            LocalPoint localPoint = event.getGraphicsObject().getLocation();
            WorldPoint worldPoint = localPoint == null ? null : WorldPoint.fromLocal(client, localPoint);
            recorder.addGraphicsSample(
                event.getGraphicsObject().getId(),
                worldPoint,
                0,
                client.getGameCycle()
            );
        }
        catch (Exception ex)
        {
            log.debug("Unable to capture graphics world sample", ex);
        }

        recorder.addEvent(
            ReplayEventType.GRAPHICS_CREATED,
            "Graphics",
            "id=" + event.getGraphicsObject().getId()
        );
    }

    @Subscribe
    public void onProjectileMoved(ProjectileMoved event)
    {
        if (!recorder.isRecording() || !config.captureProjectileMoved() || event.getProjectile() == null)
        {
            return;
        }

        int tick = client.getTickCount();
        if (tick != projectileTick)
        {
            projectileTick = tick;
            projectileEventsInTick = 0;
        }

        if (projectileEventsInTick >= MAX_PROJECTILE_EVENTS_PER_TICK)
        {
            return;
        }

        try
        {
            LocalPoint localPoint = event.getPosition();
            WorldPoint worldPoint = localPoint == null ? null : WorldPoint.fromLocal(client, localPoint);
            recorder.addProjectileSample(
                event.getProjectile().getId(),
                worldPoint,
                0,
                client.getGameCycle(),
                client.getGameCycle() + 1
            );
        }
        catch (Exception ex)
        {
            log.debug("Unable to capture projectile world sample", ex);
        }

        projectileEventsInTick++;
        recorder.addEvent(
            ReplayEventType.PROJECTILE_MOVED,
            "Projectile",
            "id=" + event.getProjectile().getId()
        );
    }

    private void startRecording()
    {
        resetPerTickGuards();
        recorder.startRecording();

        activeReplaySession = null;
        activeReplayTick = null;
        activeReplayIndex = -1;
        syncOverlayState();

        onUiThread(() -> {
            if (panel != null)
            {
                panel.setRecordingState(true, recorder.getCapturedTickCount());
                panel.setStatusMessage("Recording...");
            }
        });

        log.info("Recall recording started");
    }

    private void stopRecording()
    {
        ReplaySession session = recorder.stopRecording();

        onUiThread(() -> {
            if (panel != null)
            {
                panel.setRecordingState(false, recorder.getCapturedTickCount());
            }
        });

        if (session == null)
        {
            requestSceneSnapshot(null);
            syncOverlayState();
            return;
        }

        ReplayAnalysisSummary summary = replayAnalyzer.analyze(session);
        StoredReplayDescriptor saved = storageService.saveSession(session);

        setActiveReplaySession(session);

        onUiThread(() -> {
            if (panel == null)
            {
                return;
            }

            panel.loadSession(session);
            panel.setAnalysisText(summary.toMultilineText());

            if (saved != null)
            {
                panel.setStatusMessage("Saved: " + saved.getFileName());
            }
            else
            {
                panel.setStatusMessage("Save failed");
            }
        });

        refreshStoredSessions();
        log.info("Recall recording stopped with {} ticks", session.size());
    }

    private void refreshStoredSessions()
    {
        List<StoredReplayDescriptor> sessions = storageService.listSessions();
        onUiThread(() -> {
            if (panel != null)
            {
                panel.setStoredSessions(sessions);
            }
        });
    }

    private void loadStoredSession(StoredReplayDescriptor descriptor)
    {
        ReplaySession loaded = storageService.loadSession(descriptor);
        if (loaded == null)
        {
            onUiThread(() -> {
                if (panel != null)
                {
                    panel.setStatusMessage("Load failed");
                }
            });
            return;
        }

        setActiveReplaySession(loaded);
        ReplayAnalysisSummary summary = replayAnalyzer.analyze(loaded);
        onUiThread(() -> {
            if (panel != null)
            {
                panel.loadSession(loaded);
                panel.setAnalysisText(summary.toMultilineText());
                panel.setStatusMessage("Loaded: " + descriptor.getFileName());
            }
        });
    }

    private void exportSessionCsv(ReplaySession session)
    {
        Path exported = storageService.exportCsv(session);
        onUiThread(() -> {
            if (panel == null)
            {
                return;
            }

            if (exported == null)
            {
                panel.setStatusMessage("CSV export failed");
            }
            else
            {
                panel.setStatusMessage("CSV: " + exported.getFileName());
            }
        });
    }

    private void exportSessionWeb(ReplaySession session)
    {
        Path exported = storageService.exportWebReport(session);
        onUiThread(() -> {
            if (panel == null)
            {
                return;
            }

            if (exported == null)
            {
                panel.setStatusMessage("WEB export failed");
            }
            else
            {
                panel.setStatusMessage("WEB: " + exported.getFileName());
            }
        });
    }

    private void onReplayIndexChanged(int index)
    {
        if (activeReplaySession == null || activeReplaySession.size() == 0 || index < 0)
        {
            if (!recorder.isRecording())
            {
                activeReplayIndex = -1;
                activeReplayTick = null;
            }
            syncOverlayState();
            return;
        }

        ReplayTickSnapshot tick = activeReplaySession.getTickAt(index);
        activeReplayIndex = index;
        activeReplayTick = tick;
        syncOverlayState();
    }

    private void setActiveReplaySession(ReplaySession session)
    {
        activeReplaySession = session;
        if (session == null || session.size() == 0)
        {
            activeReplayIndex = -1;
            activeReplayTick = null;
        }
        else
        {
            activeReplayIndex = session.size() - 1;
            activeReplayTick = session.getTickAt(activeReplayIndex);
        }

        syncOverlayState();
    }

    private void syncOverlayState()
    {
        // External-only mode: no in-game world rendering.
    }

    private void requestSceneSnapshot(ReplayTickSnapshot tickSnapshot)
    {
        if (tickSnapshot == null)
        {
            sceneMapSnapshotRef.set(null);
            onUiThread(() -> {
                if (panel != null)
                {
                    panel.setSceneMapSnapshot(null);
                }
            });
            return;
        }

        int tick = tickSnapshot.getTick();
        int plane = tickSnapshot.getPlane();

        clientThread.invokeLater(() -> {
            try
            {
                SpritePixels sceneMap = client.drawInstanceMap(plane);
                SceneMapSnapshot snapshot;
                if (sceneMap == null || sceneMap.getPixels() == null)
                {
                    snapshot = SceneMapSnapshot.invalid(tick, plane);
                }
                else
                {
                    BufferedImage image = sceneMap.toBufferedImage();
                    snapshot = image == null
                        ? SceneMapSnapshot.invalid(tick, plane)
                        : SceneMapSnapshot.valid(image, client.getBaseX(), client.getBaseY(), plane, tick);
                }

                sceneMapSnapshotRef.set(snapshot);
                onUiThread(() -> {
                    if (panel != null)
                    {
                        panel.setSceneMapSnapshot(snapshot);
                    }
                });
            }
            catch (Exception ex)
            {
                log.debug("Scene snapshot capture failed for tick {} plane {}", tick, plane, ex);
                SceneMapSnapshot invalid = SceneMapSnapshot.invalid(tick, plane);
                sceneMapSnapshotRef.set(invalid);
                onUiThread(() -> {
                    if (panel != null)
                    {
                        panel.setSceneMapSnapshot(invalid);
                    }
                });
            }
        });
    }

    private void resetPerTickGuards()
    {
        varbitTick = Integer.MIN_VALUE;
        varbitEventsInTick = 0;
        itemContainerTick = Integer.MIN_VALUE;
        itemContainerEventsInTick = 0;
        projectileTick = Integer.MIN_VALUE;
        projectileEventsInTick = 0;
        statTick = Integer.MIN_VALUE;
        statEventsInTick = 0;
        lastAttackerByTarget.clear();
    }

    private void onUiThread(Runnable runnable)
    {
        if (SwingUtilities.isEventDispatchThread())
        {
            runnable.run();
        }
        else
        {
            SwingUtilities.invokeLater(runnable);
        }
    }

    private String actorLabel(Actor actor)
    {
        if (actor == null)
        {
            return "Unknown";
        }

        if (actor instanceof Player)
        {
            if (actor == client.getLocalPlayer())
            {
                return "You";
            }

            String name = actor.getName();
            return name == null ? "Player" : name;
        }

        if (actor instanceof NPC)
        {
            NPC npc = (NPC) actor;
            String name = npc.getName();
            return name == null ? "NPC " + npc.getId() : name;
        }

        return actor.getName() == null ? actor.getClass().getSimpleName() : actor.getName();
    }

    private static ActorKind actorKind(Actor actor, Player local)
    {
        if (actor == null)
        {
            return null;
        }
        if (actor instanceof Player)
        {
            return actor == local ? ActorKind.LOCAL_PLAYER : ActorKind.PLAYER;
        }
        if (actor instanceof NPC)
        {
            return ActorKind.NPC;
        }
        return null;
    }

    private static int actorId(Actor actor)
    {
        if (actor instanceof NPC)
        {
            return ((NPC) actor).getId();
        }
        if (actor instanceof Player)
        {
            return ((Player) actor).getId();
        }
        return -1;
    }

    private Actor inferSourceActor(Actor target, Hitsplat hitsplat)
    {
        Actor local = client.getLocalPlayer();
        if (hitsplat != null && hitsplat.isMine())
        {
            return local;
        }

        Actor direct = lastAttackerByTarget.get(target);
        if (direct != null)
        {
            return direct;
        }

        if (target != null)
        {
            for (Player player : client.getPlayers())
            {
                if (player != null && player.getInteracting() == target)
                {
                    return player;
                }
            }
            for (NPC npc : client.getNpcs())
            {
                if (npc != null && npc.getInteracting() == target)
                {
                    return npc;
                }
            }
        }

        return null;
    }

    private static String classifyHitsplat(int hitsplatType)
    {
        switch (hitsplatType)
        {
            case HitsplatID.DAMAGE_ME:
            case HitsplatID.DAMAGE_OTHER:
            case HitsplatID.DAMAGE_ME_CYAN:
            case HitsplatID.DAMAGE_OTHER_CYAN:
            case HitsplatID.DAMAGE_ME_ORANGE:
            case HitsplatID.DAMAGE_OTHER_ORANGE:
            case HitsplatID.DAMAGE_ME_YELLOW:
            case HitsplatID.DAMAGE_OTHER_YELLOW:
            case HitsplatID.DAMAGE_ME_WHITE:
            case HitsplatID.DAMAGE_OTHER_WHITE:
            case HitsplatID.DAMAGE_MAX_ME:
            case HitsplatID.DAMAGE_MAX_ME_CYAN:
            case HitsplatID.DAMAGE_MAX_ME_ORANGE:
            case HitsplatID.DAMAGE_MAX_ME_YELLOW:
            case HitsplatID.DAMAGE_MAX_ME_WHITE:
            case HitsplatID.DAMAGE_ME_POISE:
            case HitsplatID.DAMAGE_OTHER_POISE:
            case HitsplatID.DAMAGE_MAX_ME_POISE:
                return "DAMAGE";
            case HitsplatID.POISON:
                return "POISON";
            case HitsplatID.VENOM:
                return "VENOM";
            case HitsplatID.BLEED:
                return "BLEED";
            case HitsplatID.BURN:
                return "BURN";
            case HitsplatID.HEAL:
                return "HEAL";
            case HitsplatID.PRAYER_DRAIN:
                return "PRAYER_DRAIN";
            case HitsplatID.BLOCK_ME:
            case HitsplatID.BLOCK_OTHER:
            case HitsplatID.DISEASE_BLOCKED:
                return "BLOCK";
            case HitsplatID.DISEASE:
                return "DISEASE";
            case HitsplatID.CORRUPTION:
                return "CORRUPTION";
            case HitsplatID.DOOM:
                return "DOOM";
            case HitsplatID.SANITY_DRAIN:
                return "SANITY_DRAIN";
            case HitsplatID.SANITY_RESTORE:
                return "SANITY_RESTORE";
            default:
                return "TYPE_" + hitsplatType;
        }
    }

    private static boolean isCombatRelevantSkill(Skill skill)
    {
        if (skill == null)
        {
            return false;
        }

        switch (skill)
        {
            case ATTACK:
            case STRENGTH:
            case DEFENCE:
            case RANGED:
            case MAGIC:
            case HITPOINTS:
            case PRAYER:
                return true;
            default:
                return false;
        }
    }

    private static BufferedImage createIcon()
    {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g.setColor(new Color(20, 20, 20, 220));
        g.fillRoundRect(0, 0, 16, 16, 4, 4);

        g.setColor(new Color(90, 210, 255));
        g.fillOval(2, 2, 12, 12);

        g.setColor(new Color(20, 20, 20));
        g.setFont(new Font("SansSerif", Font.BOLD, 9));
        g.drawString("R", 5, 11);
        g.dispose();

        return image;
    }
}
