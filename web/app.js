(() => {
  "use strict";

  const TICK_SECONDS = 0.6;
  const COLORS = {
    LOCAL_PLAYER: "#53c4ff",
    PLAYER: "#69e38b",
    NPC: "#ffb668",
    UNKNOWN: "#bbbbbb"
  };

  const state = {
    report: null,
    tickIndex: 0,
    playing: false,
    timer: null,
    combatByTick: new Map(),
    targetStats: []
  };

  const dom = {
    fileInput: document.getElementById("fileInput"),
    dropZone: document.getElementById("dropZone"),
    status: document.getElementById("status"),
    playPauseButton: document.getElementById("playPauseButton"),
    tickSlider: document.getElementById("tickSlider"),
    tickLabel: document.getElementById("tickLabel"),
    tickMeta: document.getElementById("tickMeta"),
    damageChart: document.getElementById("damageChart"),
    resourceChart: document.getElementById("resourceChart"),
    replayCanvas: document.getElementById("replayCanvas"),
    tickCombatEvents: document.getElementById("tickCombatEvents"),
    recentCombatEvents: document.getElementById("recentCombatEvents"),
    targetTableBody: document.querySelector("#targetTable tbody"),
    typeTableBody: document.querySelector("#typeTable tbody"),
    cardTicks: document.getElementById("cardTicks"),
    cardDuration: document.getElementById("cardDuration"),
    cardDealt: document.getElementById("cardDealt"),
    cardTaken: document.getElementById("cardTaken"),
    cardDpsDealt: document.getElementById("cardDpsDealt"),
    cardDpsTaken: document.getElementById("cardDpsTaken"),
    cardMaxDealt: document.getElementById("cardMaxDealt"),
    cardMaxTaken: document.getElementById("cardMaxTaken")
  };

  wireUi();

  function wireUi() {
    dom.fileInput.addEventListener("change", async () => {
      const file = dom.fileInput.files && dom.fileInput.files[0];
      if (file) {
        await loadFile(file);
      }
    });
    dom.dropZone.addEventListener("dragover", (e) => {
      e.preventDefault();
      dom.dropZone.classList.add("drag-over");
    });
    dom.dropZone.addEventListener("dragleave", () => dom.dropZone.classList.remove("drag-over"));
    dom.dropZone.addEventListener("drop", async (e) => {
      e.preventDefault();
      dom.dropZone.classList.remove("drag-over");
      const file = e.dataTransfer?.files?.[0];
      if (file) {
        await loadFile(file);
      }
    });
    dom.playPauseButton.addEventListener("click", togglePlayback);
    dom.tickSlider.addEventListener("input", () => setTickIndex(toInt(dom.tickSlider.value, 0)));
    window.addEventListener("resize", () => {
      if (state.report) {
        renderCharts();
        renderReplay();
      }
    });
  }

  async function loadFile(file) {
    try {
      stopPlayback();
      setStatus(`Loading ${file.name}...`);
      const raw = JSON.parse(await file.text());
      applyReport(normalizeReport(raw));
      setStatus(`Loaded ${file.name}`);
    } catch (error) {
      console.error(error);
      setStatus(`Failed to load file: ${error.message || error}`);
    }
  }

  function normalizeReport(data) {
    if (data && data.format === "recall_web_report_v1" && Array.isArray(data.ticks)) {
      return data;
    }
    if (data && Array.isArray(data.ticks)) {
      return convertRawSession(data);
    }
    throw new Error("Unsupported JSON. Expected Recall session or web report.");
  }

  function convertRawSession(raw) {
    const ticks = Array.isArray(raw.ticks) ? raw.ticks : [];
    const summary = {
      totalDamageDealt: 0,
      totalDamageTaken: 0,
      maxHitDealt: 0,
      maxHitTaken: 0,
      totalCombatEvents: 0,
      avgDpsDealt: 0,
      avgDpsTaken: 0,
      damageByTypeDealt: {},
      damageByTypeTaken: {},
      damageByTarget: {},
      damageBySource: {}
    };
    const timelines = {
      tickNumbers: [],
      damageDealt: [],
      damageTaken: [],
      hp: [],
      prayer: [],
      runEnergy: [],
      specialAttackEnergy: [],
      poisonValue: [],
      eventCount: [],
      combatEventCount: []
    };
    const dealtByType = new Map();
    const takenByType = new Map();
    const byTarget = new Map();
    const bySource = new Map();
    const outTicks = [];
    const combatEvents = [];

    ticks.forEach((tick, index) => {
      const events = Array.isArray(tick.combatEvents) ? tick.combatEvents : [];
      let dealt = 0;
      let taken = 0;
      for (const event of events) {
        const amount = toInt(event?.amount, 0);
        if (event) {
          combatEvents.push(normalizeCombatEvent(event));
        }
        if (amount <= 0) continue;
        if (event?.damageByLocal) {
          dealt += amount;
          summary.maxHitDealt = Math.max(summary.maxHitDealt, amount);
          merge(dealtByType, safe(event.hitsplatCategory), amount);
          merge(
            byTarget,
            actorKey(event.targetLabel, event.targetKind, event.targetId, event.targetInstanceId),
            amount
          );
        }
        if (event?.damageToLocal) {
          taken += amount;
          summary.maxHitTaken = Math.max(summary.maxHitTaken, amount);
          merge(takenByType, safe(event.hitsplatCategory), amount);
          merge(
            bySource,
            actorKey(event.sourceLabel, event.sourceKind, event.sourceId, event.sourceInstanceId),
            amount
          );
        }
      }

      const resources = tick.resources || null;
      const outTick = {
        index,
        tick: toInt(tick.tick, index),
        plane: toInt(tick.plane, 0),
        baseX: toInt(tick.baseX, 0),
        baseY: toInt(tick.baseY, 0),
        gameCycle: toInt(tick.gameCycle, 0),
        instancedRegion: !!tick.instancedRegion,
        mapRegions: Array.isArray(tick.mapRegions) ? tick.mapRegions.map((n) => toInt(n, 0)) : [],
        damageDealt: dealt,
        damageTaken: taken,
        eventCount: Array.isArray(tick.events) ? tick.events.length : 0,
        combatEventCount: events.length,
        projectileCount: Array.isArray(tick.projectiles) ? tick.projectiles.length : 0,
        graphicsCount: Array.isArray(tick.graphics) ? tick.graphics.length : 0,
        resources: resources ? { ...resources } : null,
        localTarget: tick.localTarget || null,
        actors: Array.isArray(tick.actors) ? tick.actors.map((a) => ({ ...a })) : []
      };

      summary.totalDamageDealt += dealt;
      summary.totalDamageTaken += taken;
      summary.totalCombatEvents += events.length;

      timelines.tickNumbers.push(outTick.tick);
      timelines.damageDealt.push(dealt);
      timelines.damageTaken.push(taken);
      timelines.hp.push(toInt(resources?.hpCurrent, -1));
      timelines.prayer.push(toInt(resources?.prayerCurrent, -1));
      timelines.runEnergy.push(toInt(resources?.runEnergy, -1));
      timelines.specialAttackEnergy.push(toInt(resources?.specialAttackEnergy, -1));
      timelines.poisonValue.push(toInt(resources?.poisonValue, 0));
      timelines.eventCount.push(outTick.eventCount);
      timelines.combatEventCount.push(outTick.combatEventCount);

      outTicks.push(outTick);
    });

    const durationSeconds = resolveDuration(raw.startedAt, raw.endedAt, ticks.length);
    const safeDuration = durationSeconds > 0 ? durationSeconds : Math.max(TICK_SECONDS, ticks.length * TICK_SECONDS);
    summary.avgDpsDealt = summary.totalDamageDealt / safeDuration;
    summary.avgDpsTaken = summary.totalDamageTaken / safeDuration;
    summary.damageByTypeDealt = sortObjectDesc(Object.fromEntries(dealtByType));
    summary.damageByTypeTaken = sortObjectDesc(Object.fromEntries(takenByType));
    summary.damageByTarget = sortObjectDesc(Object.fromEntries(byTarget));
    summary.damageBySource = sortObjectDesc(Object.fromEntries(bySource));

    return {
      format: "recall_web_report_v1",
      generatedAt: new Date().toISOString(),
      sourceSchemaVersion: String(raw.schemaVersion || "legacy"),
      session: {
        label: raw.label || "Session",
        startedAt: raw.startedAt || null,
        endedAt: raw.endedAt || null,
        totalTicks: ticks.length,
        durationSeconds,
        tickLengthSeconds: TICK_SECONDS
      },
      summary,
      timelines,
      ticks: outTicks,
      combatEvents
    };
  }

  function normalizeCombatEvent(event) {
    return {
      tick: toInt(event.tick, 0),
      sourceLabel: event.sourceLabel || "Unknown",
      sourceKind: event.sourceKind || "UNKNOWN",
      sourceId: toInt(event.sourceId, -1),
      sourceInstanceId: toInt(event.sourceInstanceId, -1),
      targetLabel: event.targetLabel || "Unknown",
      targetKind: event.targetKind || "UNKNOWN",
      targetId: toInt(event.targetId, -1),
      targetInstanceId: toInt(event.targetInstanceId, -1),
      amount: toInt(event.amount, 0),
      hitsplatType: toInt(event.hitsplatType, -1),
      hitsplatCategory: event.hitsplatCategory || "Unknown",
      damageToLocal: !!event.damageToLocal,
      damageByLocal: !!event.damageByLocal
    };
  }

  function applyReport(report) {
    state.report = report;
    state.tickIndex = 0;
    state.combatByTick = new Map();
    state.targetStats = [];
    for (const event of report.combatEvents || []) {
      const key = toInt(event.tick, 0);
      const bucket = state.combatByTick.get(key) || [];
      bucket.push(event);
      state.combatByTick.set(key, bucket);
    }
    dom.tickSlider.min = "0";
    dom.tickSlider.max = String(Math.max(0, report.ticks.length - 1));
    dom.tickSlider.value = "0";
    state.targetStats = buildTargetStats(report.combatEvents || []);
    renderSummary();
    renderTables();
    renderRecentEvents();
    renderCharts();
    setTickIndex(0);
  }

  function renderSummary() {
    const r = state.report;
    dom.cardTicks.textContent = fmtInt(r.session.totalTicks);
    dom.cardDuration.textContent = `${toNum(r.session.durationSeconds, 0).toFixed(1)}s`;
    dom.cardDealt.textContent = fmtInt(r.summary.totalDamageDealt);
    dom.cardTaken.textContent = fmtInt(r.summary.totalDamageTaken);
    dom.cardDpsDealt.textContent = toNum(r.summary.avgDpsDealt, 0).toFixed(2);
    dom.cardDpsTaken.textContent = toNum(r.summary.avgDpsTaken, 0).toFixed(2);
    dom.cardMaxDealt.textContent = fmtInt(r.summary.maxHitDealt);
    dom.cardMaxTaken.textContent = fmtInt(r.summary.maxHitTaken);
  }

  function renderTables() {
    const targetRows = state.targetStats.slice(0, 25);
    dom.targetTableBody.innerHTML = targetRows.length
      ? targetRows.map((row) =>
        `<tr><td>${esc(row.key)}</td><td>${fmtInt(row.hits)}</td><td>${fmtInt(row.total)}</td><td>${row.avg.toFixed(2)}</td><td>${fmtInt(row.max)}</td></tr>`
      ).join("")
      : `<tr><td colspan="5">No target damage data.</td></tr>`;

    const dealt = state.report.summary.damageByTypeDealt || {};
    const taken = state.report.summary.damageByTypeTaken || {};
    const keys = Array.from(new Set([...Object.keys(dealt), ...Object.keys(taken)]));
    keys.sort((a, b) => (toInt(dealt[b], 0) + toInt(taken[b], 0)) - (toInt(dealt[a], 0) + toInt(taken[a], 0)));
    dom.typeTableBody.innerHTML = keys.length
      ? keys.map((k) => `<tr><td>${esc(k)}</td><td>${fmtInt(dealt[k] || 0)}</td><td>${fmtInt(taken[k] || 0)}</td></tr>`).join("")
      : `<tr><td colspan="3">No type breakdown.</td></tr>`;
  }

  function buildTargetStats(events) {
    const byTarget = new Map();
    for (const event of events) {
      if (!event || !event.damageByLocal) continue;
      const amount = toInt(event.amount, 0);
      if (amount <= 0) continue;
      const key = actorKey(event.targetLabel, event.targetKind, event.targetId, event.targetInstanceId);
      const stat = byTarget.get(key) || { key, hits: 0, total: 0, max: 0, avg: 0 };
      stat.hits += 1;
      stat.total += amount;
      stat.max = Math.max(stat.max, amount);
      byTarget.set(key, stat);
    }

    const out = Array.from(byTarget.values());
    for (const row of out) {
      row.avg = row.hits > 0 ? row.total / row.hits : 0;
    }
    out.sort((a, b) => b.total - a.total);
    return out;
  }

  function renderRecentEvents() {
    const events = state.report.combatEvents || [];
    const recent = events.slice(Math.max(0, events.length - 250));
    dom.recentCombatEvents.innerHTML = recent.length
      ? recent.map((e) => {
          const tags = `${e.damageByLocal ? `<span class=\"tag dealt\">Dealt</span>` : ""}${e.damageToLocal ? `<span class=\"tag taken\">Taken</span>` : ""}`;
          return `<div class=\"row\">${tags}<strong>t${esc(e.tick)}</strong> ${esc(e.sourceLabel)} -> ${esc(e.targetLabel)} <strong>${esc(e.amount)}</strong> ${esc(e.hitsplatCategory)}</div>`;
        }).join("")
      : `<div class="row">No combat events.</div>`;
  }

  function setTickIndex(index) {
    const max = Math.max(0, state.report.ticks.length - 1);
    state.tickIndex = Math.max(0, Math.min(max, toInt(index, 0)));
    dom.tickSlider.value = String(state.tickIndex);
    dom.tickLabel.textContent = `${state.tickIndex + 1} / ${state.report.ticks.length}`;
    renderTick();
  }

  function renderTick() {
    const tick = state.report.ticks[state.tickIndex];
    if (!tick) {
      return;
    }
    const lines = [
      `Tick: ${tick.tick} (index ${tick.index})`,
      `Plane: ${tick.plane} | Cycle: ${tick.gameCycle}`,
      `Base: ${tick.baseX},${tick.baseY} | Instanced: ${tick.instancedRegion}`,
      `Actors: ${tick.actors.length} | Combat events: ${tick.combatEventCount}`,
      `Damage: dealt=${tick.damageDealt} taken=${tick.damageTaken}`
    ];
    if (tick.resources) {
      lines.push(`HP ${toInt(tick.resources.hpCurrent, -1)}/${toInt(tick.resources.hpBase, -1)} | Prayer ${toInt(tick.resources.prayerCurrent, -1)}/${toInt(tick.resources.prayerBase, -1)} | Run ${toInt(tick.resources.runEnergy, -1)}`);
      lines.push(`Spec ${toInt(tick.resources.specialAttackEnergy, -1)} | Poison ${toInt(tick.resources.poisonValue, 0)} | Weight ${toInt(tick.resources.weight, 0)}`);
    }
    lines.push(tick.localTarget ? `Local target: ${tick.localTarget.label} [${tick.localTarget.actorKind}]` : "Local target: none");
    dom.tickMeta.textContent = lines.join("\n");

    const events = state.combatByTick.get(tick.tick) || [];
    dom.tickCombatEvents.innerHTML = events.length
      ? events.map((e) => {
          const tags = `${e.damageByLocal ? `<span class=\"tag dealt\">Dealt</span>` : ""}${e.damageToLocal ? `<span class=\"tag taken\">Taken</span>` : ""}`;
          return `<div class=\"row\">${tags}${esc(e.sourceLabel)} -> ${esc(e.targetLabel)} <strong>${esc(e.amount)}</strong> ${esc(e.hitsplatCategory)}</div>`;
        }).join("")
      : `<div class="row">No combat events for this tick.</div>`;

    renderReplay();
  }

  function renderCharts() {
    const t = state.report.timelines;
    drawChart(dom.damageChart, [{ name: "Damage Dealt", data: t.damageDealt, color: "#69e38b" }, { name: "Damage Taken", data: t.damageTaken, color: "#ff8a7a" }], "Damage per Tick");
    drawChart(dom.resourceChart, [{ name: "HP", data: t.hp, color: "#53c4ff" }, { name: "Prayer", data: t.prayer, color: "#b38dff" }, { name: "Run", data: t.runEnergy, color: "#ffc857" }, { name: "Spec", data: t.specialAttackEnergy, color: "#ff6b99" }], "Resources per Tick");
  }

  function drawChart(canvas, series, title) {
    const ctx = canvas.getContext("2d");
    const dpr = window.devicePixelRatio || 1;
    const w = Math.max(300, canvas.clientWidth), h = Math.max(180, canvas.clientHeight);
    canvas.width = Math.floor(w * dpr);
    canvas.height = Math.floor(h * dpr);
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, w, h);
    ctx.fillStyle = "#111a22";
    ctx.fillRect(0, 0, w, h);

    const all = series.flatMap((s) => s.data || []).filter((n) => Number.isFinite(n) && n >= 0);
    if (!all.length) return;
    const l = 42, r = w - 12, t = 24, b = h - 22, pw = r - l, ph = b - t;
    const min = 0, max = Math.max(1, Math.max(...all));
    const points = Math.max(1, series.reduce((m, s) => Math.max(m, s.data.length), 0));
    ctx.strokeStyle = "#2a3a49";
    ctx.strokeRect(l, t, pw, ph);
    ctx.fillStyle = "#89a1b5";
    ctx.font = "12px Segoe UI";
    ctx.fillText(title, l, 14);
    for (let i = 0; i < 5; i++) {
      const y = t + (ph * i / 4);
      ctx.strokeStyle = "rgba(42,58,73,0.6)";
      ctx.beginPath(); ctx.moveTo(l, y); ctx.lineTo(r, y); ctx.stroke();
    }
    for (const s of series) {
      ctx.strokeStyle = s.color;
      ctx.lineWidth = 2;
      ctx.beginPath();
      let started = false;
      for (let i = 0; i < s.data.length; i++) {
        const v = s.data[i];
        if (!Number.isFinite(v) || v < 0) { started = false; continue; }
        const x = l + (points <= 1 ? 0 : (pw * i / (points - 1)));
        const y = t + ph * (1 - ((v - min) / (max - min)));
        if (!started) { ctx.moveTo(x, y); started = true; } else { ctx.lineTo(x, y); }
      }
      ctx.stroke();
    }
  }

  function renderReplay() {
    const tick = state.report.ticks[state.tickIndex];
    const canvas = dom.replayCanvas;
    const ctx = canvas.getContext("2d");
    const dpr = window.devicePixelRatio || 1;
    const w = Math.max(320, canvas.clientWidth), h = Math.max(220, canvas.clientHeight);
    canvas.width = Math.floor(w * dpr);
    canvas.height = Math.floor(h * dpr);
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, w, h);
    ctx.fillStyle = "#111a22";
    ctx.fillRect(0, 0, w, h);
    if (!tick) return;

    const actors = (tick.actors || []).filter((a) => toInt(a.plane, 0) === toInt(tick.plane, 0));
    if (!actors.length) return;

    let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity;
    if ((toInt(tick.baseX, 0) || toInt(tick.baseY, 0)) || ((tick.mapRegions || []).length > 0)) {
      minX = toInt(tick.baseX, 0); minY = toInt(tick.baseY, 0); maxX = minX + 104; maxY = minY + 104;
    } else {
      for (const a of actors) { minX = Math.min(minX, a.worldX); minY = Math.min(minY, a.worldY); maxX = Math.max(maxX, a.worldX); maxY = Math.max(maxY, a.worldY); }
      minX -= 2; minY -= 2; maxX += 2; maxY += 2;
    }
    if (maxX <= minX) maxX = minX + 1;
    if (maxY <= minY) maxY = minY + 1;

    const pad = 24, left = pad, top = pad, pw = w - pad * 2, ph = h - pad * 2;
    ctx.strokeStyle = "#2a3a49";
    ctx.strokeRect(left, top, pw, ph);
    const px = (x) => left + ((x - minX) / (maxX - minX)) * pw;
    const py = (y) => top + (1 - ((y - minY) / (maxY - minY))) * ph;

    for (const a of actors) {
      const color = COLORS[a.actorKind] || COLORS.UNKNOWN;
      const size = a.actorKind === "LOCAL_PLAYER" ? 8 : 6;
      ctx.fillStyle = "rgba(0,0,0,0.7)";
      ctx.beginPath(); ctx.arc(px(a.worldX), py(a.worldY), size + 1.5, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = color;
      ctx.beginPath(); ctx.arc(px(a.worldX), py(a.worldY), size, 0, Math.PI * 2); ctx.fill();
    }

    if (tick.localTarget && toInt(tick.localTarget.plane, 0) === toInt(tick.plane, 0)) {
      ctx.strokeStyle = "#ffe28a";
      ctx.lineWidth = 2;
      ctx.beginPath(); ctx.arc(px(tick.localTarget.worldX), py(tick.localTarget.worldY), 9, 0, Math.PI * 2); ctx.stroke();
    }
  }

  function togglePlayback() {
    if (!state.report || !state.report.ticks.length) return;
    if (state.playing) return stopPlayback();
    state.playing = true;
    dom.playPauseButton.textContent = "Pause";
    state.timer = setInterval(() => {
      const next = state.tickIndex + 1;
      if (next >= state.report.ticks.length) return stopPlayback();
      setTickIndex(next);
    }, Math.round(TICK_SECONDS * 1000));
  }

  function stopPlayback() {
    state.playing = false;
    dom.playPauseButton.textContent = "Play";
    if (state.timer) clearInterval(state.timer);
    state.timer = null;
  }

  function resolveDuration(startedAt, endedAt, tickCount) {
    const start = Date.parse(startedAt || "");
    const end = Date.parse(endedAt || "");
    if (Number.isFinite(start) && Number.isFinite(end) && end >= start) return (end - start) / 1000;
    return tickCount * TICK_SECONDS;
  }

  function merge(map, key, amount) { map.set(key, (map.get(key) || 0) + amount); }
  function sortObjectDesc(obj) { return Object.fromEntries(Object.entries(obj || {}).sort((a, b) => toInt(b[1], 0) - toInt(a[1], 0))); }
  function safe(value) { const s = String(value ?? "").trim(); return s || "Unknown"; }
  function actorKey(label, kind, id, instanceId) {
    const typeId = toInt(id, -1);
    const inst = toInt(instanceId, -1);
    const typeText = typeId >= 0 ? `#${typeId}` : "";
    const instText = inst >= 0 ? `~${inst}` : "";
    return `${safe(label)} [${safe(kind)}${typeText}${instText}]`;
  }
  function toInt(value, fallback) { const n = Number(value); return Number.isFinite(n) ? Math.trunc(n) : fallback; }
  function toNum(value, fallback) { const n = Number(value); return Number.isFinite(n) ? n : fallback; }
  function fmtInt(value) { return new Intl.NumberFormat().format(toInt(value, 0)); }
  function esc(value) { return String(value).replaceAll("&", "&amp;").replaceAll("<", "&lt;").replaceAll(">", "&gt;").replaceAll("\"", "&quot;"); }
  function setStatus(text) { dom.status.textContent = text; }
})();
