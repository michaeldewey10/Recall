package com.recall.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.recall.model.ActorKind;
import com.recall.model.ReplayActorSnapshot;
import com.recall.model.ReplayActorRefSnapshot;
import com.recall.model.ReplayCombatEvent;
import com.recall.model.ReplayEvent;
import com.recall.model.ReplayEventType;
import com.recall.model.ReplayGraphicsSnapshot;
import com.recall.model.ReplayItemSnapshot;
import com.recall.model.ReplayProjectileSnapshot;
import com.recall.model.ReplayResourceSnapshot;
import com.recall.model.ReplaySession;
import com.recall.model.ReplayTickSnapshot;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

@Singleton
@Slf4j
public class ReplayStorageService
{
    private static final Gson GSON = new GsonBuilder()
        .setPrettyPrinting()
        .create();

    private static final DateTimeFormatter FILE_TIME =
        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.systemDefault());
    private static final String SESSION_SCHEMA_VERSION = "4";

    private final Path sessionsDir;
    private final Path exportsDir;

    @Inject
    public ReplayStorageService()
    {
        Path root = Paths.get(System.getProperty("user.home", "."), ".runelite", "recall");
        this.sessionsDir = root.resolve("sessions");
        this.exportsDir = root.resolve("exports");
    }

    public synchronized StoredReplayDescriptor saveSession(ReplaySession session)
    {
        if (session == null || session.size() == 0)
        {
            return null;
        }

        try
        {
            Files.createDirectories(sessionsDir);
            String timestamp = FILE_TIME.format(session.getEndedAt() == null ? Instant.now() : session.getEndedAt());
            String slug = sanitizeName(session.getLabel());
            Path target = nextAvailablePath(sessionsDir, timestamp + "-" + slug, ".json");

            SessionFile file = SessionFile.fromSession(session);
            Files.write(target, GSON.toJson(file).getBytes(StandardCharsets.UTF_8));

            return new StoredReplayDescriptor(
                target.getFileName().toString(),
                session.getLabel(),
                session.getStartedAt(),
                session.getEndedAt(),
                session.size()
            );
        }
        catch (IOException ex)
        {
            log.error("Recall failed to save replay session", ex);
            return null;
        }
    }

    public synchronized List<StoredReplayDescriptor> listSessions()
    {
        if (!Files.exists(sessionsDir))
        {
            return Collections.emptyList();
        }

        List<StoredReplayDescriptor> descriptors = new ArrayList<>();
        try (java.util.stream.Stream<Path> stream = Files.list(sessionsDir))
        {
            List<Path> files = stream
                .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                .collect(Collectors.toList());

            for (Path path : files)
            {
                SessionFile file = readSessionFile(path);
                if (file == null)
                {
                    continue;
                }

                descriptors.add(new StoredReplayDescriptor(
                    path.getFileName().toString(),
                    nullSafeLabel(file.label),
                    parseInstant(file.startedAt),
                    parseInstant(file.endedAt),
                    file.ticks == null ? 0 : file.ticks.size()
                ));
            }
        }
        catch (IOException ex)
        {
            log.error("Recall failed listing stored sessions", ex);
        }

        descriptors.sort(
            Comparator.comparing(
                (StoredReplayDescriptor it) -> it.getEndedAt() == null ? Instant.EPOCH : it.getEndedAt()
            ).reversed()
        );

        return descriptors;
    }

    public synchronized ReplaySession loadSession(StoredReplayDescriptor descriptor)
    {
        if (descriptor == null)
        {
            return null;
        }

        return loadSession(sessionsDir.resolve(descriptor.getFileName()));
    }

    public synchronized ReplaySession loadSession(String fileName)
    {
        if (fileName == null || fileName.isEmpty())
        {
            return null;
        }
        return loadSession(sessionsDir.resolve(fileName));
    }

    public synchronized Path exportCsv(ReplaySession session)
    {
        if (session == null || session.size() == 0)
        {
            return null;
        }

        try
        {
            Files.createDirectories(exportsDir);
            String timestamp = FILE_TIME.format(session.getEndedAt() == null ? Instant.now() : session.getEndedAt());
            String slug = sanitizeName(session.getLabel());
            Path target = nextAvailablePath(exportsDir, timestamp + "-" + slug, ".csv");

            try (BufferedWriter writer = Files.newBufferedWriter(target, StandardCharsets.UTF_8))
            {
                writer.write(
                    "tick,plane,baseX,baseY,gameCycle,instancedRegion,mapRegions,"
                        + "localTargetKind,localTargetLabel,localTargetId,localTargetX,localTargetY,localTargetPlane,"
                        + "hpCurrent,hpBase,prayerCurrent,prayerBase,runEnergy,"
                        + "attackCurrent,attackBase,strengthCurrent,strengthBase,defenceCurrent,defenceBase,rangedCurrent,rangedBase,magicCurrent,magicBase,"
                        + "specialAttackEnergy,poisonValue,weight,activePrayers,"
                        + "actorKind,label,actorId,worldX,worldY,orientation,animation,combatLevel,poseAnimation,animationFrame,"
                        + "interactingKind,interactingLabel,interactingId,healthRatio,healthScale,"
                        + "eventCount,projectileCount,graphicsCount,combatEventCount,damageTaken,damageDealt,equipmentCount,inventoryCount,eventSummary"
                );
                writer.newLine();

                for (ReplayTickSnapshot tick : session.getTicks())
                {
                    String eventSummary = summarizeEvents(tick.getEvents());
                    String mapRegions = mapRegionsValue(tick.getMapRegions());
                    ReplayActorRefSnapshot localTarget = tick.getLocalTarget();
                    String localTargetKind = localTarget == null || localTarget.getActorKind() == null
                        ? ""
                        : localTarget.getActorKind().name();
                    String localTargetLabel = localTarget == null ? "" : nullSafe(localTarget.getLabel());
                    String localTargetId = localTarget == null ? "" : Integer.toString(localTarget.getActorId());
                    String localTargetX = localTarget == null ? "" : Integer.toString(localTarget.getWorldX());
                    String localTargetY = localTarget == null ? "" : Integer.toString(localTarget.getWorldY());
                    String localTargetPlane = localTarget == null ? "" : Integer.toString(localTarget.getPlane());
                    String activePrayers = activePrayersValue(tick.getResources());

                    if (tick.getActors().isEmpty())
                    {
                        writeCsvRow(
                            writer,
                            Integer.toString(tick.getTick()),
                            Integer.toString(tick.getPlane()),
                            Integer.toString(tick.getBaseX()),
                            Integer.toString(tick.getBaseY()),
                            Integer.toString(tick.getGameCycle()),
                            Boolean.toString(tick.isInstancedRegion()),
                            mapRegions,
                            localTargetKind,
                            localTargetLabel,
                            localTargetId,
                            localTargetX,
                            localTargetY,
                            localTargetPlane,
                            resourceValue(tick.getResources(), ResourceValue.HP_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.HP_BASE),
                            resourceValue(tick.getResources(), ResourceValue.PRAYER_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.PRAYER_BASE),
                            resourceValue(tick.getResources(), ResourceValue.RUN_ENERGY),
                            resourceValue(tick.getResources(), ResourceValue.ATTACK_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.ATTACK_BASE),
                            resourceValue(tick.getResources(), ResourceValue.STRENGTH_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.STRENGTH_BASE),
                            resourceValue(tick.getResources(), ResourceValue.DEFENCE_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.DEFENCE_BASE),
                            resourceValue(tick.getResources(), ResourceValue.RANGED_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.RANGED_BASE),
                            resourceValue(tick.getResources(), ResourceValue.MAGIC_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.MAGIC_BASE),
                            resourceValue(tick.getResources(), ResourceValue.SPECIAL_ATTACK_ENERGY),
                            resourceValue(tick.getResources(), ResourceValue.POISON_VALUE),
                            resourceValue(tick.getResources(), ResourceValue.WEIGHT),
                            activePrayers,
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            Integer.toString(tick.getEvents().size()),
                            Integer.toString(tick.getProjectiles().size()),
                            Integer.toString(tick.getGraphics().size()),
                            Integer.toString(tick.getCombatEvents().size()),
                            Integer.toString(sumDamageTaken(tick.getCombatEvents())),
                            Integer.toString(sumDamageDealt(tick.getCombatEvents())),
                            Integer.toString(tick.getEquipment().size()),
                            Integer.toString(tick.getInventory().size()),
                            eventSummary
                        );
                        continue;
                    }

                    for (ReplayActorSnapshot actor : tick.getActors())
                    {
                        writeCsvRow(
                            writer,
                            Integer.toString(tick.getTick()),
                            Integer.toString(tick.getPlane()),
                            Integer.toString(tick.getBaseX()),
                            Integer.toString(tick.getBaseY()),
                            Integer.toString(tick.getGameCycle()),
                            Boolean.toString(tick.isInstancedRegion()),
                            mapRegions,
                            localTargetKind,
                            localTargetLabel,
                            localTargetId,
                            localTargetX,
                            localTargetY,
                            localTargetPlane,
                            resourceValue(tick.getResources(), ResourceValue.HP_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.HP_BASE),
                            resourceValue(tick.getResources(), ResourceValue.PRAYER_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.PRAYER_BASE),
                            resourceValue(tick.getResources(), ResourceValue.RUN_ENERGY),
                            resourceValue(tick.getResources(), ResourceValue.ATTACK_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.ATTACK_BASE),
                            resourceValue(tick.getResources(), ResourceValue.STRENGTH_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.STRENGTH_BASE),
                            resourceValue(tick.getResources(), ResourceValue.DEFENCE_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.DEFENCE_BASE),
                            resourceValue(tick.getResources(), ResourceValue.RANGED_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.RANGED_BASE),
                            resourceValue(tick.getResources(), ResourceValue.MAGIC_CURRENT),
                            resourceValue(tick.getResources(), ResourceValue.MAGIC_BASE),
                            resourceValue(tick.getResources(), ResourceValue.SPECIAL_ATTACK_ENERGY),
                            resourceValue(tick.getResources(), ResourceValue.POISON_VALUE),
                            resourceValue(tick.getResources(), ResourceValue.WEIGHT),
                            activePrayers,
                            actor.getActorKind().name(),
                            actor.getLabel(),
                            Integer.toString(actor.getActorId()),
                            Integer.toString(actor.getWorldX()),
                            Integer.toString(actor.getWorldY()),
                            Integer.toString(actor.getOrientation()),
                            Integer.toString(actor.getAnimation()),
                            Integer.toString(actor.getCombatLevel()),
                            Integer.toString(actor.getPoseAnimation()),
                            Integer.toString(actor.getAnimationFrame()),
                            actor.getInteractingKind() == null ? "" : actor.getInteractingKind().name(),
                            nullSafe(actor.getInteractingLabel()),
                            Integer.toString(actor.getInteractingId()),
                            Integer.toString(actor.getHealthRatio()),
                            Integer.toString(actor.getHealthScale()),
                            Integer.toString(tick.getEvents().size()),
                            Integer.toString(tick.getProjectiles().size()),
                            Integer.toString(tick.getGraphics().size()),
                            Integer.toString(tick.getCombatEvents().size()),
                            Integer.toString(sumDamageTaken(tick.getCombatEvents())),
                            Integer.toString(sumDamageDealt(tick.getCombatEvents())),
                            Integer.toString(tick.getEquipment().size()),
                            Integer.toString(tick.getInventory().size()),
                            eventSummary
                        );
                    }
                }
            }

            return target;
        }
        catch (IOException ex)
        {
            log.error("Recall failed exporting CSV", ex);
            return null;
        }
    }

    public synchronized Path exportWebReport(ReplaySession session)
    {
        if (session == null || session.size() == 0)
        {
            return null;
        }

        try
        {
            Files.createDirectories(exportsDir);
            String timestamp = FILE_TIME.format(session.getEndedAt() == null ? Instant.now() : session.getEndedAt());
            String slug = sanitizeName(session.getLabel());
            Path target = nextAvailablePath(exportsDir, timestamp + "-" + slug, ".web.json");

            WebReportFile report = WebReportFile.fromSession(session);
            Files.write(target, GSON.toJson(report).getBytes(StandardCharsets.UTF_8));
            return target;
        }
        catch (IOException ex)
        {
            log.error("Recall failed exporting web report", ex);
            return null;
        }
    }

    private ReplaySession loadSession(Path path)
    {
        if (path == null || !Files.exists(path))
        {
            return null;
        }

        SessionFile file = readSessionFile(path);
        if (file == null)
        {
            return null;
        }

        List<ReplayTickSnapshot> ticks = new ArrayList<>();
        if (file.ticks != null)
        {
            for (TickFile tick : file.ticks)
            {
                List<ReplayActorSnapshot> actors = new ArrayList<>();
                if (tick.actors != null)
                {
                    for (ActorFile actor : tick.actors)
                    {
                        ActorKind kind = parseActorKind(actor.actorKind);
                        if (kind == null)
                        {
                            continue;
                        }

                        actors.add(new ReplayActorSnapshot(
                            kind,
                            actor.label,
                            actor.actorId,
                            intOrDefault(actor.actorInstanceId, -1),
                            actor.worldX,
                            actor.worldY,
                            actor.plane,
                            actor.orientation,
                            actor.animation,
                            actor.healthRatio,
                            actor.healthScale,
                            actor.combatLevel,
                            actor.poseAnimation,
                            actor.animationFrame,
                            actor.interactingLabel,
                            parseActorKind(actor.interactingKind),
                            actor.interactingId,
                            intOrDefault(actor.interactingInstanceId, -1)
                        ));
                    }
                }

                List<ReplayEvent> events = new ArrayList<>();
                if (tick.events != null)
                {
                    for (EventFile event : tick.events)
                    {
                        ReplayEventType type = parseEventType(event.type);
                        if (type == null)
                        {
                            continue;
                        }
                        events.add(new ReplayEvent(event.tick, type, event.subject, event.details));
                    }
                }

                List<ReplayProjectileSnapshot> projectiles = new ArrayList<>();
                if (tick.projectiles != null)
                {
                    for (ProjectileFile projectile : tick.projectiles)
                    {
                        projectiles.add(new ReplayProjectileSnapshot(
                            projectile.id,
                            projectile.worldX,
                            projectile.worldY,
                            projectile.plane,
                            projectile.z,
                            projectile.startCycle,
                            projectile.endCycle
                        ));
                    }
                }

                List<ReplayGraphicsSnapshot> graphics = new ArrayList<>();
                if (tick.graphics != null)
                {
                    for (GraphicsFile graphicsFile : tick.graphics)
                    {
                        graphics.add(new ReplayGraphicsSnapshot(
                            graphicsFile.id,
                            graphicsFile.worldX,
                            graphicsFile.worldY,
                            graphicsFile.plane,
                            graphicsFile.z,
                            graphicsFile.startCycle
                        ));
                    }
                }

                List<ReplayCombatEvent> combatEvents = new ArrayList<>();
                if (tick.combatEvents != null)
                {
                    for (CombatEventFile combat : tick.combatEvents)
                    {
                        combatEvents.add(new ReplayCombatEvent(
                            combat.tick,
                            combat.sourceLabel,
                            parseActorKind(combat.sourceKind),
                            combat.sourceId,
                            intOrDefault(combat.sourceInstanceId, -1),
                            combat.targetLabel,
                            parseActorKind(combat.targetKind),
                            combat.targetId,
                            intOrDefault(combat.targetInstanceId, -1),
                            combat.amount,
                            combat.hitsplatType,
                            combat.hitsplatCategory,
                            combat.mine,
                            combat.others,
                            combat.damageToLocal,
                            combat.damageByLocal,
                            combat.disappearsOnCycle,
                            combat.sourceInference
                        ));
                    }
                }

                ReplayResourceSnapshot resources = null;
                if (tick.resources != null)
                {
                    resources = new ReplayResourceSnapshot(
                        tick.resources.hpCurrent,
                        tick.resources.hpBase,
                        tick.resources.prayerCurrent,
                        tick.resources.prayerBase,
                        tick.resources.runEnergy,
                        tick.resources.attackCurrent,
                        tick.resources.attackBase,
                        tick.resources.strengthCurrent,
                        tick.resources.strengthBase,
                        tick.resources.defenceCurrent,
                        tick.resources.defenceBase,
                        tick.resources.rangedCurrent,
                        tick.resources.rangedBase,
                        tick.resources.magicCurrent,
                        tick.resources.magicBase,
                        tick.resources.specialAttackEnergy,
                        tick.resources.poisonValue,
                        tick.resources.weight,
                        tick.resources.activePrayers == null ? Collections.emptyList() : tick.resources.activePrayers
                    );
                }

                List<ReplayItemSnapshot> equipment = new ArrayList<>();
                if (tick.equipment != null)
                {
                    for (EquipmentFile equipmentFile : tick.equipment)
                    {
                        equipment.add(new ReplayItemSnapshot(
                            equipmentFile.slot,
                            equipmentFile.itemId,
                            equipmentFile.quantity
                        ));
                    }
                }

                List<ReplayItemSnapshot> inventory = new ArrayList<>();
                if (tick.inventory != null)
                {
                    for (EquipmentFile inventoryFile : tick.inventory)
                    {
                        inventory.add(new ReplayItemSnapshot(
                            inventoryFile.slot,
                            inventoryFile.itemId,
                            inventoryFile.quantity
                        ));
                    }
                }

                ReplayActorRefSnapshot localTarget = null;
                if (tick.localTarget != null)
                {
                    localTarget = new ReplayActorRefSnapshot(
                        tick.localTarget.label,
                        parseActorKind(tick.localTarget.actorKind),
                        tick.localTarget.actorId,
                        intOrDefault(tick.localTarget.actorInstanceId, -1),
                        tick.localTarget.worldX,
                        tick.localTarget.worldY,
                        tick.localTarget.plane
                    );
                }

                ticks.add(new ReplayTickSnapshot(
                    tick.tick,
                    tick.plane,
                    actors,
                    events,
                    projectiles,
                    graphics,
                    combatEvents,
                    resources,
                    equipment,
                    inventory,
                    localTarget,
                    tick.baseX,
                    tick.baseY,
                    tick.gameCycle,
                    tick.instancedRegion,
                    tick.mapRegions == null ? Collections.emptyList() : tick.mapRegions
                ));
            }
        }

        String label = nullSafeLabel(file.label);
        Instant startedAt = parseInstant(file.startedAt);
        Instant endedAt = parseInstant(file.endedAt);
        if (startedAt == null)
        {
            startedAt = endedAt == null ? Instant.now() : endedAt;
        }
        if (endedAt == null)
        {
            endedAt = startedAt;
        }

        return new ReplaySession(label, startedAt, endedAt, ticks);
    }

    private SessionFile readSessionFile(Path path)
    {
        try
        {
            String json = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
            return GSON.fromJson(json, SessionFile.class);
        }
        catch (Exception ex)
        {
            log.warn("Recall failed parsing replay file {}", path.getFileName(), ex);
            return null;
        }
    }

    private static Path nextAvailablePath(Path directory, String baseName, String extension)
    {
        Path candidate = directory.resolve(baseName + extension);
        int counter = 2;
        while (Files.exists(candidate))
        {
            candidate = directory.resolve(baseName + "-" + counter + extension);
            counter++;
        }
        return candidate;
    }

    private static String summarizeEvents(List<ReplayEvent> events)
    {
        if (events == null || events.isEmpty())
        {
            return "";
        }

        StringBuilder out = new StringBuilder(Math.min(1024, events.size() * 32));
        for (int i = 0; i < events.size(); i++)
        {
            ReplayEvent event = events.get(i);
            if (i > 0)
            {
                out.append(" | ");
            }
            out.append(event.getType())
                .append(":")
                .append(Objects.toString(event.getSubject(), ""))
                .append("(")
                .append(Objects.toString(event.getDetails(), ""))
                .append(")");
        }
        return out.toString();
    }

    private static int sumDamageTaken(List<ReplayCombatEvent> combatEvents)
    {
        int out = 0;
        for (ReplayCombatEvent event : combatEvents)
        {
            if (event != null && event.isDamageToLocal() && event.getAmount() > 0)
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
            if (event != null && event.isDamageByLocal() && event.getAmount() > 0)
            {
                out += event.getAmount();
            }
        }
        return out;
    }

    private static String resourceValue(ReplayResourceSnapshot resources, ResourceValue value)
    {
        if (resources == null)
        {
            return "";
        }
        switch (value)
        {
            case HP_CURRENT:
                return Integer.toString(resources.getHpCurrent());
            case HP_BASE:
                return Integer.toString(resources.getHpBase());
            case PRAYER_CURRENT:
                return Integer.toString(resources.getPrayerCurrent());
            case PRAYER_BASE:
                return Integer.toString(resources.getPrayerBase());
            case RUN_ENERGY:
                return Integer.toString(resources.getRunEnergy());
            case ATTACK_CURRENT:
                return Integer.toString(resources.getAttackCurrent());
            case ATTACK_BASE:
                return Integer.toString(resources.getAttackBase());
            case STRENGTH_CURRENT:
                return Integer.toString(resources.getStrengthCurrent());
            case STRENGTH_BASE:
                return Integer.toString(resources.getStrengthBase());
            case DEFENCE_CURRENT:
                return Integer.toString(resources.getDefenceCurrent());
            case DEFENCE_BASE:
                return Integer.toString(resources.getDefenceBase());
            case RANGED_CURRENT:
                return Integer.toString(resources.getRangedCurrent());
            case RANGED_BASE:
                return Integer.toString(resources.getRangedBase());
            case MAGIC_CURRENT:
                return Integer.toString(resources.getMagicCurrent());
            case MAGIC_BASE:
                return Integer.toString(resources.getMagicBase());
            case SPECIAL_ATTACK_ENERGY:
                return Integer.toString(resources.getSpecialAttackEnergy());
            case POISON_VALUE:
                return Integer.toString(resources.getPoisonValue());
            case WEIGHT:
            default:
                return Integer.toString(resources.getWeight());
        }
    }

    private static String activePrayersValue(ReplayResourceSnapshot resources)
    {
        if (resources == null || resources.getActivePrayers().isEmpty())
        {
            return "";
        }
        return String.join("|", resources.getActivePrayers());
    }

    private static String mapRegionsValue(List<Integer> mapRegions)
    {
        if (mapRegions == null || mapRegions.isEmpty())
        {
            return "";
        }

        StringBuilder out = new StringBuilder(mapRegions.size() * 6);
        for (int i = 0; i < mapRegions.size(); i++)
        {
            if (i > 0)
            {
                out.append('|');
            }
            out.append(mapRegions.get(i));
        }
        return out.toString();
    }

    private static String nullSafe(String raw)
    {
        return raw == null ? "" : raw;
    }

    private static void writeCsvRow(BufferedWriter writer, String... columns) throws IOException
    {
        for (int i = 0; i < columns.length; i++)
        {
            if (i > 0)
            {
                writer.write(',');
            }
            writer.write(escapeCsv(columns[i]));
        }
        writer.newLine();
    }

    private static String escapeCsv(String raw)
    {
        if (raw == null)
        {
            return "";
        }
        if (raw.indexOf(',') < 0 && raw.indexOf('"') < 0 && raw.indexOf('\n') < 0 && raw.indexOf('\r') < 0)
        {
            return raw;
        }
        return "\"" + raw.replace("\"", "\"\"") + "\"";
    }

    private static Instant parseInstant(String raw)
    {
        if (raw == null || raw.isEmpty())
        {
            return null;
        }
        try
        {
            return Instant.parse(raw);
        }
        catch (Exception ignored)
        {
            return null;
        }
    }

    private static String sanitizeName(String raw)
    {
        String normalized = raw == null ? "" : raw.trim();
        if (normalized.isEmpty())
        {
            return "session";
        }

        String sanitized = normalized
            .replaceAll("[^a-zA-Z0-9-_]+", "-")
            .replaceAll("-{2,}", "-")
            .replaceAll("(^-|-$)", "");
        return sanitized.isEmpty() ? "session" : sanitized;
    }

    private static String nullSafeLabel(String label)
    {
        return label == null || label.trim().isEmpty() ? "Session" : label.trim();
    }

    private static int intOrDefault(Integer value, int fallback)
    {
        return value == null ? fallback : value;
    }

    private static ReplayEventType parseEventType(String raw)
    {
        if (raw == null || raw.isEmpty())
        {
            return null;
        }
        try
        {
            return ReplayEventType.valueOf(raw);
        }
        catch (IllegalArgumentException ex)
        {
            return null;
        }
    }

    private static ActorKind parseActorKind(String raw)
    {
        if (raw == null || raw.isEmpty())
        {
            return null;
        }
        try
        {
            return ActorKind.valueOf(raw);
        }
        catch (IllegalArgumentException ex)
        {
            return null;
        }
    }

    private static String safeKey(String raw)
    {
        if (raw == null)
        {
            return "Unknown";
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? "Unknown" : trimmed;
    }

    private static String actorKey(String label, ActorKind kind, int actorId, int actorInstanceId)
    {
        String kindText = kind == null ? "UNKNOWN" : kind.name();
        String idText = "";
        if (actorId >= 0)
        {
            idText = "#" + actorId;
        }
        if (actorInstanceId >= 0)
        {
            idText += "~" + actorInstanceId;
        }
        return safeKey(label) + " [" + kindText + idText + "]";
    }

    private static Map<String, Integer> sortByValueDesc(Map<String, Integer> raw)
    {
        if (raw == null || raw.isEmpty())
        {
            return Collections.emptyMap();
        }

        return raw.entrySet().stream()
            .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
            .collect(Collectors.toMap(
                Map.Entry::getKey,
                Map.Entry::getValue,
                (a, b) -> a,
                LinkedHashMap::new
            ));
    }

    private static final class WebReportFile
    {
        private String format;
        private String generatedAt;
        private String sourceSchemaVersion;
        private WebSessionFile session;
        private WebSummaryFile summary;
        private WebTimelinesFile timelines;
        private List<WebTickFile> ticks;
        private List<WebCombatEventFile> combatEvents;

        private static WebReportFile fromSession(ReplaySession session)
        {
            WebReportFile out = new WebReportFile();
            out.format = "recall_web_report_v1";
            out.generatedAt = Instant.now().toString();
            out.sourceSchemaVersion = SESSION_SCHEMA_VERSION;
            out.session = WebSessionFile.fromSession(session);
            out.summary = new WebSummaryFile();
            out.timelines = new WebTimelinesFile();
            out.ticks = new ArrayList<>(session.size());
            out.combatEvents = new ArrayList<>();

            Map<String, Integer> dealtByType = new HashMap<>();
            Map<String, Integer> takenByType = new HashMap<>();
            Map<String, Integer> damageByTarget = new HashMap<>();
            Map<String, Integer> damageBySource = new HashMap<>();

            int totalDamageDealt = 0;
            int totalDamageTaken = 0;
            int maxHitDealt = 0;
            int maxHitTaken = 0;
            int totalCombatEvents = 0;

            for (int i = 0; i < session.size(); i++)
            {
                ReplayTickSnapshot tick = session.getTickAt(i);
                int damageDealtTick = sumDamageDealt(tick.getCombatEvents());
                int damageTakenTick = sumDamageTaken(tick.getCombatEvents());

                totalDamageDealt += damageDealtTick;
                totalDamageTaken += damageTakenTick;
                totalCombatEvents += tick.getCombatEvents().size();

                out.timelines.tickNumbers.add(tick.getTick());
                out.timelines.damageDealt.add(damageDealtTick);
                out.timelines.damageTaken.add(damageTakenTick);
                out.timelines.eventCount.add(tick.getEvents().size());
                out.timelines.combatEventCount.add(tick.getCombatEvents().size());

                ReplayResourceSnapshot resources = tick.getResources();
                out.timelines.hp.add(resources == null ? -1 : resources.getHpCurrent());
                out.timelines.prayer.add(resources == null ? -1 : resources.getPrayerCurrent());
                out.timelines.runEnergy.add(resources == null ? -1 : resources.getRunEnergy());
                out.timelines.specialAttackEnergy.add(resources == null ? -1 : resources.getSpecialAttackEnergy());
                out.timelines.poisonValue.add(resources == null ? 0 : resources.getPoisonValue());

                out.ticks.add(WebTickFile.fromTick(i, tick, damageDealtTick, damageTakenTick));

                for (ReplayCombatEvent event : tick.getCombatEvents())
                {
                    if (event == null)
                    {
                        continue;
                    }

                    out.combatEvents.add(WebCombatEventFile.fromCombatEvent(event));

                    if (event.getAmount() <= 0)
                    {
                        continue;
                    }

                    if (event.isDamageByLocal())
                    {
                        maxHitDealt = Math.max(maxHitDealt, event.getAmount());
                        dealtByType.merge(safeKey(event.getHitsplatCategory()), event.getAmount(), Integer::sum);
                        damageByTarget.merge(
                            actorKey(
                                event.getTargetLabel(),
                                event.getTargetKind(),
                                event.getTargetId(),
                                event.getTargetInstanceId()
                            ),
                            event.getAmount(),
                            Integer::sum
                        );
                    }

                    if (event.isDamageToLocal())
                    {
                        maxHitTaken = Math.max(maxHitTaken, event.getAmount());
                        takenByType.merge(safeKey(event.getHitsplatCategory()), event.getAmount(), Integer::sum);
                        damageBySource.merge(
                            actorKey(
                                event.getSourceLabel(),
                                event.getSourceKind(),
                                event.getSourceId(),
                                event.getSourceInstanceId()
                            ),
                            event.getAmount(),
                            Integer::sum
                        );
                    }
                }
            }

            double durationSeconds = out.session.durationSeconds;
            double safeDuration = durationSeconds > 0.0 ? durationSeconds : Math.max(0.6, session.size() * 0.6);

            out.summary.totalDamageDealt = totalDamageDealt;
            out.summary.totalDamageTaken = totalDamageTaken;
            out.summary.maxHitDealt = maxHitDealt;
            out.summary.maxHitTaken = maxHitTaken;
            out.summary.totalCombatEvents = totalCombatEvents;
            out.summary.avgDpsDealt = totalDamageDealt / safeDuration;
            out.summary.avgDpsTaken = totalDamageTaken / safeDuration;
            out.summary.damageByTypeDealt = sortByValueDesc(dealtByType);
            out.summary.damageByTypeTaken = sortByValueDesc(takenByType);
            out.summary.damageByTarget = sortByValueDesc(damageByTarget);
            out.summary.damageBySource = sortByValueDesc(damageBySource);

            return out;
        }
    }

    private static final class WebSessionFile
    {
        private String label;
        private String startedAt;
        private String endedAt;
        private int totalTicks;
        private double durationSeconds;
        private double tickLengthSeconds;

        private static WebSessionFile fromSession(ReplaySession session)
        {
            WebSessionFile out = new WebSessionFile();
            out.label = nullSafeLabel(session.getLabel());
            out.startedAt = session.getStartedAt() == null ? null : session.getStartedAt().toString();
            out.endedAt = session.getEndedAt() == null ? null : session.getEndedAt().toString();
            out.totalTicks = session.size();
            out.tickLengthSeconds = 0.6;

            if (session.getStartedAt() != null && session.getEndedAt() != null)
            {
                long millis = Math.max(0L, session.getEndedAt().toEpochMilli() - session.getStartedAt().toEpochMilli());
                out.durationSeconds = millis / 1000.0;
            }
            else
            {
                out.durationSeconds = session.size() * out.tickLengthSeconds;
            }

            return out;
        }
    }

    private static final class WebSummaryFile
    {
        private int totalDamageDealt;
        private int totalDamageTaken;
        private int maxHitDealt;
        private int maxHitTaken;
        private int totalCombatEvents;
        private double avgDpsDealt;
        private double avgDpsTaken;
        private Map<String, Integer> damageByTypeDealt;
        private Map<String, Integer> damageByTypeTaken;
        private Map<String, Integer> damageByTarget;
        private Map<String, Integer> damageBySource;
    }

    private static final class WebTimelinesFile
    {
        private List<Integer> tickNumbers = new ArrayList<>();
        private List<Integer> damageDealt = new ArrayList<>();
        private List<Integer> damageTaken = new ArrayList<>();
        private List<Integer> hp = new ArrayList<>();
        private List<Integer> prayer = new ArrayList<>();
        private List<Integer> runEnergy = new ArrayList<>();
        private List<Integer> specialAttackEnergy = new ArrayList<>();
        private List<Integer> poisonValue = new ArrayList<>();
        private List<Integer> eventCount = new ArrayList<>();
        private List<Integer> combatEventCount = new ArrayList<>();
    }

    private static final class WebTickFile
    {
        private int index;
        private int tick;
        private int plane;
        private int baseX;
        private int baseY;
        private int gameCycle;
        private boolean instancedRegion;
        private List<Integer> mapRegions;
        private int damageDealt;
        private int damageTaken;
        private int eventCount;
        private int combatEventCount;
        private int projectileCount;
        private int graphicsCount;
        private WebResourceFile resources;
        private WebActorRefFile localTarget;
        private List<WebActorPointFile> actors;

        private static WebTickFile fromTick(int index, ReplayTickSnapshot tick, int damageDealtTick, int damageTakenTick)
        {
            WebTickFile out = new WebTickFile();
            out.index = index;
            out.tick = tick.getTick();
            out.plane = tick.getPlane();
            out.baseX = tick.getBaseX();
            out.baseY = tick.getBaseY();
            out.gameCycle = tick.getGameCycle();
            out.instancedRegion = tick.isInstancedRegion();
            out.mapRegions = new ArrayList<>(tick.getMapRegions());
            out.damageDealt = damageDealtTick;
            out.damageTaken = damageTakenTick;
            out.eventCount = tick.getEvents().size();
            out.combatEventCount = tick.getCombatEvents().size();
            out.projectileCount = tick.getProjectiles().size();
            out.graphicsCount = tick.getGraphics().size();
            out.resources = WebResourceFile.fromResources(tick.getResources());
            out.localTarget = WebActorRefFile.fromActorRef(tick.getLocalTarget());
            out.actors = new ArrayList<>(tick.getActors().size());

            for (ReplayActorSnapshot actor : tick.getActors())
            {
                out.actors.add(WebActorPointFile.fromActor(actor));
            }
            return out;
        }
    }

    private static final class WebResourceFile
    {
        private int hpCurrent;
        private int hpBase;
        private int prayerCurrent;
        private int prayerBase;
        private int runEnergy;
        private int attackCurrent;
        private int attackBase;
        private int strengthCurrent;
        private int strengthBase;
        private int defenceCurrent;
        private int defenceBase;
        private int rangedCurrent;
        private int rangedBase;
        private int magicCurrent;
        private int magicBase;
        private int specialAttackEnergy;
        private int poisonValue;
        private int weight;
        private List<String> activePrayers;

        private static WebResourceFile fromResources(ReplayResourceSnapshot resources)
        {
            if (resources == null)
            {
                return null;
            }

            WebResourceFile out = new WebResourceFile();
            out.hpCurrent = resources.getHpCurrent();
            out.hpBase = resources.getHpBase();
            out.prayerCurrent = resources.getPrayerCurrent();
            out.prayerBase = resources.getPrayerBase();
            out.runEnergy = resources.getRunEnergy();
            out.attackCurrent = resources.getAttackCurrent();
            out.attackBase = resources.getAttackBase();
            out.strengthCurrent = resources.getStrengthCurrent();
            out.strengthBase = resources.getStrengthBase();
            out.defenceCurrent = resources.getDefenceCurrent();
            out.defenceBase = resources.getDefenceBase();
            out.rangedCurrent = resources.getRangedCurrent();
            out.rangedBase = resources.getRangedBase();
            out.magicCurrent = resources.getMagicCurrent();
            out.magicBase = resources.getMagicBase();
            out.specialAttackEnergy = resources.getSpecialAttackEnergy();
            out.poisonValue = resources.getPoisonValue();
            out.weight = resources.getWeight();
            out.activePrayers = new ArrayList<>(resources.getActivePrayers());
            return out;
        }
    }

    private static final class WebActorRefFile
    {
        private String label;
        private String actorKind;
        private int actorId;
        private int actorInstanceId;
        private int worldX;
        private int worldY;
        private int plane;

        private static WebActorRefFile fromActorRef(ReplayActorRefSnapshot actor)
        {
            if (actor == null)
            {
                return null;
            }

            WebActorRefFile out = new WebActorRefFile();
            out.label = actor.getLabel();
            out.actorKind = actor.getActorKind() == null ? null : actor.getActorKind().name();
            out.actorId = actor.getActorId();
            out.actorInstanceId = actor.getActorInstanceId();
            out.worldX = actor.getWorldX();
            out.worldY = actor.getWorldY();
            out.plane = actor.getPlane();
            return out;
        }
    }

    private static final class WebActorPointFile
    {
        private String actorKind;
        private String label;
        private int actorId;
        private int actorInstanceId;
        private int worldX;
        private int worldY;
        private int plane;
        private int orientation;
        private int animation;
        private int poseAnimation;
        private int animationFrame;
        private int combatLevel;
        private int healthRatio;
        private int healthScale;
        private String interactingKind;
        private String interactingLabel;
        private int interactingId;
        private int interactingInstanceId;

        private static WebActorPointFile fromActor(ReplayActorSnapshot actor)
        {
            WebActorPointFile out = new WebActorPointFile();
            out.actorKind = actor.getActorKind() == null ? null : actor.getActorKind().name();
            out.label = actor.getLabel();
            out.actorId = actor.getActorId();
            out.actorInstanceId = actor.getActorInstanceId();
            out.worldX = actor.getWorldX();
            out.worldY = actor.getWorldY();
            out.plane = actor.getPlane();
            out.orientation = actor.getOrientation();
            out.animation = actor.getAnimation();
            out.poseAnimation = actor.getPoseAnimation();
            out.animationFrame = actor.getAnimationFrame();
            out.combatLevel = actor.getCombatLevel();
            out.healthRatio = actor.getHealthRatio();
            out.healthScale = actor.getHealthScale();
            out.interactingKind = actor.getInteractingKind() == null ? null : actor.getInteractingKind().name();
            out.interactingLabel = actor.getInteractingLabel();
            out.interactingId = actor.getInteractingId();
            out.interactingInstanceId = actor.getInteractingInstanceId();
            return out;
        }
    }

    private static final class WebCombatEventFile
    {
        private int tick;
        private String sourceLabel;
        private String sourceKind;
        private int sourceId;
        private int sourceInstanceId;
        private String targetLabel;
        private String targetKind;
        private int targetId;
        private int targetInstanceId;
        private int amount;
        private int hitsplatType;
        private String hitsplatCategory;
        private boolean mine;
        private boolean others;
        private boolean damageToLocal;
        private boolean damageByLocal;
        private int disappearsOnCycle;
        private String sourceInference;

        private static WebCombatEventFile fromCombatEvent(ReplayCombatEvent event)
        {
            WebCombatEventFile out = new WebCombatEventFile();
            out.tick = event.getTick();
            out.sourceLabel = event.getSourceLabel();
            out.sourceKind = event.getSourceKind() == null ? null : event.getSourceKind().name();
            out.sourceId = event.getSourceId();
            out.sourceInstanceId = event.getSourceInstanceId();
            out.targetLabel = event.getTargetLabel();
            out.targetKind = event.getTargetKind() == null ? null : event.getTargetKind().name();
            out.targetId = event.getTargetId();
            out.targetInstanceId = event.getTargetInstanceId();
            out.amount = event.getAmount();
            out.hitsplatType = event.getHitsplatType();
            out.hitsplatCategory = event.getHitsplatCategory();
            out.mine = event.isMine();
            out.others = event.isOthers();
            out.damageToLocal = event.isDamageToLocal();
            out.damageByLocal = event.isDamageByLocal();
            out.disappearsOnCycle = event.getDisappearsOnCycle();
            out.sourceInference = event.getSourceInference();
            return out;
        }
    }

    private static final class SessionFile
    {
        private String schemaVersion;
        private String label;
        private String startedAt;
        private String endedAt;
        private List<TickFile> ticks;

        private static SessionFile fromSession(ReplaySession session)
        {
            SessionFile out = new SessionFile();
            out.schemaVersion = SESSION_SCHEMA_VERSION;
            out.label = session.getLabel();
            out.startedAt = session.getStartedAt() == null ? null : session.getStartedAt().toString();
            out.endedAt = session.getEndedAt() == null ? null : session.getEndedAt().toString();
            out.ticks = new ArrayList<>(session.size());

            for (ReplayTickSnapshot tick : session.getTicks())
            {
                TickFile tickOut = new TickFile();
                tickOut.tick = tick.getTick();
                tickOut.plane = tick.getPlane();
                tickOut.baseX = tick.getBaseX();
                tickOut.baseY = tick.getBaseY();
                tickOut.gameCycle = tick.getGameCycle();
                tickOut.instancedRegion = tick.isInstancedRegion();
                tickOut.mapRegions = new ArrayList<>(tick.getMapRegions());
                tickOut.actors = new ArrayList<>(tick.getActors().size());
                tickOut.events = new ArrayList<>(tick.getEvents().size());
                tickOut.projectiles = new ArrayList<>(tick.getProjectiles().size());
                tickOut.graphics = new ArrayList<>(tick.getGraphics().size());
                tickOut.combatEvents = new ArrayList<>(tick.getCombatEvents().size());
                tickOut.equipment = new ArrayList<>(tick.getEquipment().size());
                tickOut.inventory = new ArrayList<>(tick.getInventory().size());

                if (tick.getLocalTarget() != null)
                {
                    ActorRefFile localTargetOut = new ActorRefFile();
                    localTargetOut.label = tick.getLocalTarget().getLabel();
                    localTargetOut.actorKind = tick.getLocalTarget().getActorKind() == null
                        ? null
                        : tick.getLocalTarget().getActorKind().name();
                    localTargetOut.actorId = tick.getLocalTarget().getActorId();
                    localTargetOut.actorInstanceId = tick.getLocalTarget().getActorInstanceId();
                    localTargetOut.worldX = tick.getLocalTarget().getWorldX();
                    localTargetOut.worldY = tick.getLocalTarget().getWorldY();
                    localTargetOut.plane = tick.getLocalTarget().getPlane();
                    tickOut.localTarget = localTargetOut;
                }

                if (tick.getResources() != null)
                {
                    ResourceFile resourceOut = new ResourceFile();
                    resourceOut.hpCurrent = tick.getResources().getHpCurrent();
                    resourceOut.hpBase = tick.getResources().getHpBase();
                    resourceOut.prayerCurrent = tick.getResources().getPrayerCurrent();
                    resourceOut.prayerBase = tick.getResources().getPrayerBase();
                    resourceOut.runEnergy = tick.getResources().getRunEnergy();
                    resourceOut.attackCurrent = tick.getResources().getAttackCurrent();
                    resourceOut.attackBase = tick.getResources().getAttackBase();
                    resourceOut.strengthCurrent = tick.getResources().getStrengthCurrent();
                    resourceOut.strengthBase = tick.getResources().getStrengthBase();
                    resourceOut.defenceCurrent = tick.getResources().getDefenceCurrent();
                    resourceOut.defenceBase = tick.getResources().getDefenceBase();
                    resourceOut.rangedCurrent = tick.getResources().getRangedCurrent();
                    resourceOut.rangedBase = tick.getResources().getRangedBase();
                    resourceOut.magicCurrent = tick.getResources().getMagicCurrent();
                    resourceOut.magicBase = tick.getResources().getMagicBase();
                    resourceOut.specialAttackEnergy = tick.getResources().getSpecialAttackEnergy();
                    resourceOut.poisonValue = tick.getResources().getPoisonValue();
                    resourceOut.weight = tick.getResources().getWeight();
                    resourceOut.activePrayers = new ArrayList<>(tick.getResources().getActivePrayers());
                    tickOut.resources = resourceOut;
                }

                for (ReplayActorSnapshot actor : tick.getActors())
                {
                    ActorFile actorOut = new ActorFile();
                    actorOut.actorKind = actor.getActorKind().name();
                    actorOut.label = actor.getLabel();
                    actorOut.actorId = actor.getActorId();
                    actorOut.actorInstanceId = actor.getActorInstanceId();
                    actorOut.worldX = actor.getWorldX();
                    actorOut.worldY = actor.getWorldY();
                    actorOut.plane = actor.getPlane();
                    actorOut.orientation = actor.getOrientation();
                    actorOut.animation = actor.getAnimation();
                    actorOut.healthRatio = actor.getHealthRatio();
                    actorOut.healthScale = actor.getHealthScale();
                    actorOut.combatLevel = actor.getCombatLevel();
                    actorOut.poseAnimation = actor.getPoseAnimation();
                    actorOut.animationFrame = actor.getAnimationFrame();
                    actorOut.interactingLabel = actor.getInteractingLabel();
                    actorOut.interactingKind = actor.getInteractingKind() == null ? null : actor.getInteractingKind().name();
                    actorOut.interactingId = actor.getInteractingId();
                    actorOut.interactingInstanceId = actor.getInteractingInstanceId();
                    tickOut.actors.add(actorOut);
                }

                for (ReplayEvent event : tick.getEvents())
                {
                    EventFile eventOut = new EventFile();
                    eventOut.tick = event.getTick();
                    eventOut.type = event.getType().name();
                    eventOut.subject = event.getSubject();
                    eventOut.details = event.getDetails();
                    tickOut.events.add(eventOut);
                }

                for (ReplayProjectileSnapshot projectile : tick.getProjectiles())
                {
                    ProjectileFile projectileOut = new ProjectileFile();
                    projectileOut.id = projectile.getId();
                    projectileOut.worldX = projectile.getWorldX();
                    projectileOut.worldY = projectile.getWorldY();
                    projectileOut.plane = projectile.getPlane();
                    projectileOut.z = projectile.getZ();
                    projectileOut.startCycle = projectile.getStartCycle();
                    projectileOut.endCycle = projectile.getEndCycle();
                    tickOut.projectiles.add(projectileOut);
                }

                for (ReplayGraphicsSnapshot graphics : tick.getGraphics())
                {
                    GraphicsFile graphicsOut = new GraphicsFile();
                    graphicsOut.id = graphics.getId();
                    graphicsOut.worldX = graphics.getWorldX();
                    graphicsOut.worldY = graphics.getWorldY();
                    graphicsOut.plane = graphics.getPlane();
                    graphicsOut.z = graphics.getZ();
                    graphicsOut.startCycle = graphics.getStartCycle();
                    tickOut.graphics.add(graphicsOut);
                }

                for (ReplayCombatEvent combat : tick.getCombatEvents())
                {
                    CombatEventFile combatOut = new CombatEventFile();
                    combatOut.tick = combat.getTick();
                    combatOut.sourceLabel = combat.getSourceLabel();
                    combatOut.sourceKind = combat.getSourceKind() == null ? null : combat.getSourceKind().name();
                    combatOut.sourceId = combat.getSourceId();
                    combatOut.sourceInstanceId = combat.getSourceInstanceId();
                    combatOut.targetLabel = combat.getTargetLabel();
                    combatOut.targetKind = combat.getTargetKind() == null ? null : combat.getTargetKind().name();
                    combatOut.targetId = combat.getTargetId();
                    combatOut.targetInstanceId = combat.getTargetInstanceId();
                    combatOut.amount = combat.getAmount();
                    combatOut.hitsplatType = combat.getHitsplatType();
                    combatOut.hitsplatCategory = combat.getHitsplatCategory();
                    combatOut.mine = combat.isMine();
                    combatOut.others = combat.isOthers();
                    combatOut.damageToLocal = combat.isDamageToLocal();
                    combatOut.damageByLocal = combat.isDamageByLocal();
                    combatOut.disappearsOnCycle = combat.getDisappearsOnCycle();
                    combatOut.sourceInference = combat.getSourceInference();
                    tickOut.combatEvents.add(combatOut);
                }

                for (ReplayItemSnapshot item : tick.getEquipment())
                {
                    EquipmentFile equipmentOut = new EquipmentFile();
                    equipmentOut.slot = item.getSlot();
                    equipmentOut.itemId = item.getItemId();
                    equipmentOut.quantity = item.getQuantity();
                    tickOut.equipment.add(equipmentOut);
                }

                for (ReplayItemSnapshot item : tick.getInventory())
                {
                    EquipmentFile inventoryOut = new EquipmentFile();
                    inventoryOut.slot = item.getSlot();
                    inventoryOut.itemId = item.getItemId();
                    inventoryOut.quantity = item.getQuantity();
                    tickOut.inventory.add(inventoryOut);
                }

                out.ticks.add(tickOut);
            }
            return out;
        }
    }

    private static final class TickFile
    {
        private int tick;
        private int plane;
        private int baseX;
        private int baseY;
        private int gameCycle;
        private boolean instancedRegion;
        private List<Integer> mapRegions;
        private ActorRefFile localTarget;
        private List<ActorFile> actors;
        private List<EventFile> events;
        private List<ProjectileFile> projectiles;
        private List<GraphicsFile> graphics;
        private List<CombatEventFile> combatEvents;
        private ResourceFile resources;
        private List<EquipmentFile> equipment;
        private List<EquipmentFile> inventory;
    }

    private static final class ActorFile
    {
        private String actorKind;
        private String label;
        private int actorId;
        private Integer actorInstanceId;
        private int worldX;
        private int worldY;
        private int plane;
        private int orientation;
        private int animation;
        private int healthRatio;
        private int healthScale;
        private int combatLevel;
        private int poseAnimation;
        private int animationFrame;
        private String interactingLabel;
        private String interactingKind;
        private int interactingId;
        private Integer interactingInstanceId;
    }

    private static final class ActorRefFile
    {
        private String label;
        private String actorKind;
        private int actorId;
        private Integer actorInstanceId;
        private int worldX;
        private int worldY;
        private int plane;
    }

    private static final class EventFile
    {
        private int tick;
        private String type;
        private String subject;
        private String details;
    }

    private static final class ProjectileFile
    {
        private int id;
        private int worldX;
        private int worldY;
        private int plane;
        private int z;
        private int startCycle;
        private int endCycle;
    }

    private static final class GraphicsFile
    {
        private int id;
        private int worldX;
        private int worldY;
        private int plane;
        private int z;
        private int startCycle;
    }

    private static final class CombatEventFile
    {
        private int tick;
        private String sourceLabel;
        private String sourceKind;
        private int sourceId;
        private Integer sourceInstanceId;
        private String targetLabel;
        private String targetKind;
        private int targetId;
        private Integer targetInstanceId;
        private int amount;
        private int hitsplatType;
        private String hitsplatCategory;
        private boolean mine;
        private boolean others;
        private boolean damageToLocal;
        private boolean damageByLocal;
        private int disappearsOnCycle;
        private String sourceInference;
    }

    private static final class ResourceFile
    {
        private int hpCurrent;
        private int hpBase;
        private int prayerCurrent;
        private int prayerBase;
        private int runEnergy;
        private int attackCurrent;
        private int attackBase;
        private int strengthCurrent;
        private int strengthBase;
        private int defenceCurrent;
        private int defenceBase;
        private int rangedCurrent;
        private int rangedBase;
        private int magicCurrent;
        private int magicBase;
        private int specialAttackEnergy;
        private int poisonValue;
        private int weight;
        private List<String> activePrayers;
    }

    private static final class EquipmentFile
    {
        private int slot;
        private int itemId;
        private int quantity;
    }

    private enum ResourceValue
    {
        HP_CURRENT,
        HP_BASE,
        PRAYER_CURRENT,
        PRAYER_BASE,
        RUN_ENERGY,
        ATTACK_CURRENT,
        ATTACK_BASE,
        STRENGTH_CURRENT,
        STRENGTH_BASE,
        DEFENCE_CURRENT,
        DEFENCE_BASE,
        RANGED_CURRENT,
        RANGED_BASE,
        MAGIC_CURRENT,
        MAGIC_BASE,
        SPECIAL_ATTACK_ENERGY,
        POISON_VALUE,
        WEIGHT
    }
}
