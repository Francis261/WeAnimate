(function () {
  "use strict";

  const PROTOCOL_VERSION = 1;
  const BINARY_MAGIC_0 = 0x57; // 'W'
  const BINARY_MAGIC_1 = 0x41; // 'A'

  // Session token stays strictly in JS memory (never persisted to browser storage)
  const runtime = {
    token: null,
    ws: null,
    connState: "pairing", // connecting | pairing | connected | reconnecting | disconnected | expired | error
    reconnectTimer: null,
    reconnectAttempt: 0,
    manualDisconnect: false,
    reqSeq: 1,
    pending: new Map(),
    editorState: null,
    projects: [],
    exports: [],
    catalog: null,
    zoom: 1,
    panX: 0,
    panY: 0,
    panMode: false,
    spacePan: false,
    activePointer: null,
    strokePoints: [],
    shapeStart: null,
    isPanning: false,
    panStart: { x: 0, y: 0, ox: 0, oy: 0 },
    lastFrameSize: { w: 960, h: 540 },
    toastTimer: null,
    initializedCatalog: false,
  };

  const $ = (id) => document.getElementById(id);

  const el = {
    pairingOverlay: $("pairingOverlay"),
    pairingForm: $("pairingForm"),
    pairingCodeInput: $("pairingCodeInput"),
    deviceLabelInput: $("deviceLabelInput"),
    pairingError: $("pairingError"),
    pairingStateMsg: $("pairingStateMsg"),
    connPill: $("connPill"),
    projectTitle: $("projectTitle"),
    saveStatus: $("saveStatus"),
    zoomReadout: $("zoomReadout"),
    renderedCanvas: $("renderedCanvas"),
    overlayCanvas: $("overlayCanvas"),
    canvasViewport: $("canvasViewport"),
    canvasFrame: $("canvasFrame"),
    canvasStage: $("canvasStage"),
    stageBanner: $("stageBanner"),
    selectionBar: $("selectionBar"),
    inspector: $("inspector"),
    layersList: $("layersList"),
    symbolsList: $("symbolsList"),
    exportsList: $("exportsList"),
    projectsGrid: $("projectsGrid"),
    timelineStrip: $("timelineStrip"),
    frameCounter: $("frameCounter"),
    fpsBadge: $("fpsBadge"),
    paletteGrid: $("paletteGrid"),
    toast: $("toast"),
  };

  const renderedCtx = el.renderedCanvas.getContext("2d");
  const overlayCtx = el.overlayCanvas.getContext("2d");

  function showToast(msg) {
    if (!msg) return;
    el.toast.textContent = msg;
    el.toast.classList.remove("hidden");
    clearTimeout(runtime.toastTimer);
    runtime.toastTimer = setTimeout(() => el.toast.classList.add("hidden"), 2600);
  }

  function setConnState(state, detail) {
    runtime.connState = state;
    const labels = {
      connecting: ["Connecting", "conn-connecting"],
      pairing: ["Pairing required", "conn-pairing"],
      connected: ["Connected", "conn-connected"],
      reconnecting: ["Reconnecting", "conn-reconnecting"],
      disconnected: ["Disconnected", "conn-disconnected"],
      expired: ["Session expired", "conn-expired"],
      error: ["Server unavailable", "conn-error"],
    };
    const [text, cls] = labels[state] || ["Unknown", "conn-error"];
    el.connPill.textContent = text;
    el.connPill.className = "conn-pill " + cls;

    if (detail && (state === "reconnecting" || state === "disconnected" || state === "error" || state === "expired")) {
      el.stageBanner.textContent = "";
      const row = document.createElement("div");
      row.className = "banner-row";
      const msgSpan = document.createElement("span");
      msgSpan.textContent = detail;
      row.appendChild(msgSpan);
      if ((state === "reconnecting" || state === "error") && runtime.token) {
        const retryBtn = document.createElement("button");
        retryBtn.className = "btn btn-small btn-primary";
        retryBtn.textContent = "Retry Now";
        retryBtn.onclick = () => {
          clearTimeout(runtime.reconnectTimer);
          connectWebSocket();
        };
        row.appendChild(retryBtn);
      }
      el.stageBanner.appendChild(row);
      el.stageBanner.classList.remove("hidden");
    } else {
      el.stageBanner.classList.add("hidden");
    }
  }

  function makeOpId() {
    if (window.crypto && window.crypto.randomUUID) {
      return "op_" + window.crypto.randomUUID();
    }
    return "op_" + Date.now() + "_" + Math.floor(Math.random() * 1e6);
  }

  function sendCommand(command, params = {}, withOpId = true) {
    return new Promise((resolve, reject) => {
      if (!runtime.ws || runtime.ws.readyState !== WebSocket.OPEN) {
        reject(new Error("Not connected to Android."));
        return;
      }
      const id = "r_" + runtime.reqSeq++;
      const opId = withOpId ? makeOpId() : "";
      runtime.pending.set(id, { resolve, reject });
      runtime.ws.send(JSON.stringify({
        v: PROTOCOL_VERSION,
        id,
        opId,
        command,
        params,
      }));
      setTimeout(() => {
        if (runtime.pending.has(id)) {
          runtime.pending.delete(id);
          reject(new Error("Command timed out."));
        }
      }, 20000);
    });
  }

  function fireCommand(command, params = {}, withOpId = true) {
    sendCommand(command, params, withOpId).then((res) => {
      if (!res.ok && res.message) showToast(res.message);
    }).catch((err) => showToast(err.message));
  }

  async function pairWithCode(code, label) {
    el.pairingError.classList.add("hidden");
    setConnState("connecting");
    try {
      const resp = await fetch("/api/pair", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ code, deviceLabel: label || detectDeviceLabel() }),
      });
      const json = await resp.json();
      if (!resp.ok || !json.ok || !json.token) {
        setConnState("pairing");
        el.pairingError.textContent = json.message || "Pairing failed.";
        el.pairingError.classList.remove("hidden");
        return false;
      }
      runtime.token = json.token;
      runtime.manualDisconnect = false;
      el.pairingOverlay.classList.add("hidden");
      // Scrub ?pair= query param from address bar immediately after pairing
      if (window.location.search) {
        window.history.replaceState({}, document.title, window.location.pathname);
      }
      connectWebSocket();
      return true;
    } catch (_err) {
      setConnState("error", "Android server is unreachable. Check your link, network, or tunnel.");
      el.pairingError.textContent = "Could not reach WeAnimate on Android.";
      el.pairingError.classList.remove("hidden");
      return false;
    }
  }

  function detectDeviceLabel() {
    const ua = navigator.userAgent || "";
    if (ua.includes("Mac")) return "macOS Browser";
    if (ua.includes("Win")) return "Windows Browser";
    if (ua.includes("Linux")) return "Linux Browser";
    return "Desktop Browser";
  }

  function connectWebSocket() {
    if (!runtime.token) {
      setConnState("pairing");
      el.pairingOverlay.classList.remove("hidden");
      return;
    }
    if (runtime.ws) {
      try { runtime.ws.close(); } catch (_e) {}
    }
    const proto = window.location.protocol === "https:" ? "wss:" : "ws:";
    const wsUrl = proto + "//" + window.location.host + "/ws";
    setConnState(runtime.reconnectAttempt > 0 ? "reconnecting" : "connecting", runtime.reconnectAttempt > 0 ? "Reconnecting to Android…" : "");

    const ws = new WebSocket(wsUrl);
    ws.binaryType = "arraybuffer";
    runtime.ws = ws;

    ws.onopen = () => {
      // Authenticate via first WS message so token is never placed in URL
      ws.send(JSON.stringify({ v: PROTOCOL_VERSION, type: "auth", token: runtime.token }));
    };

    ws.onmessage = async (ev) => {
      if (ev.data instanceof ArrayBuffer) {
        handleBinaryFrame(ev.data);
        return;
      }
      let msg;
      try { msg = JSON.parse(ev.data); } catch (_e) { return; }

      if (msg.type === "auth_ok") {
        runtime.reconnectAttempt = 0;
        setConnState("connected");
        clearInterval(runtime.pingTimer);
        runtime.pingTimer = setInterval(() => {
          if (runtime.ws && runtime.ws.readyState === WebSocket.OPEN) {
            try { runtime.ws.send(JSON.stringify({ v: PROTOCOL_VERSION, type: "ping" })); } catch (_e) {}
          }
        }, 20000);
        if (msg.state) {
          applyInitialPayload(msg.state);
        }
        fireCommand("canvas.render_frame", { maxEdge: 1080 }, false);
        showToast("Connected to WeAnimate on Android");
        return;
      }

      if (msg.type === "pong") {
        return;
      }

      if (msg.type === "auth_error") {
        runtime.token = null;
        runtime.manualDisconnect = true;
        setConnState(msg.errorCode === "SESSION_EXPIRED" ? "expired" : "pairing");
        el.pairingOverlay.classList.remove("hidden");
        el.pairingStateMsg.textContent = msg.message || "Please pair again using the code on Android.";
        return;
      }

      if (msg.type === "event") {
        if (msg.event === "state.updated" && msg.data) {
          const prevProjId = runtime.editorState?.project?.id;
          const nextProjId = msg.data?.project?.id;
          const prevRev = typeof runtime.editorState?.revision === "number" ? runtime.editorState.revision : -1;
          const nextRev = typeof msg.data?.revision === "number" ? msg.data.revision : -1;
          if (prevProjId && nextProjId && prevProjId === nextProjId && nextRev >= 0 && nextRev < prevRev) {
            return; // Ignore stale out-of-order snapshot
          }
          runtime.editorState = msg.data;
          renderAllUi();
        } else if (msg.event === "session.revoked") {
          runtime.token = null;
          runtime.manualDisconnect = true;
          setConnState("expired", "Session revoked from Android.");
          el.pairingOverlay.classList.remove("hidden");
          el.pairingStateMsg.textContent = "Disconnected from Android. Enter the new pairing code to reconnect.";
        }
        return;
      }

      if (msg.type === "response" && msg.id && runtime.pending.has(msg.id)) {
        const entry = runtime.pending.get(msg.id);
        runtime.pending.delete(msg.id);
        entry.resolve(msg);
      }
    };

    ws.onclose = () => {
      if (runtime.ws !== ws) return; // Ignore close from a superseded socket
      runtime.ws = null;
      clearInterval(runtime.pingTimer);
      runtime.pingTimer = null;
      for (const [id, entry] of runtime.pending.entries()) {
        entry.reject(new Error("Connection closed before command completed."));
        runtime.pending.delete(id);
      }
      if (runtime.manualDisconnect) return;
      if (!runtime.token) {
        setConnState("pairing");
        return;
      }
      runtime.reconnectAttempt = Math.min(runtime.reconnectAttempt + 1, 8);
      const delayMs = Math.min(800 * Math.pow(1.6, runtime.reconnectAttempt - 1), 8000);
      setConnState(
        "reconnecting",
        `Connection lost (attempt ${runtime.reconnectAttempt}). Keep WeAnimate running and check your network or tunnel — retrying in ${Math.round(delayMs / 1000)}s…`
      );
      clearTimeout(runtime.reconnectTimer);
      runtime.reconnectTimer = setTimeout(connectWebSocket, delayMs);
    };

    ws.onerror = () => {
      if (!runtime.manualDisconnect && runtime.connState !== "connected") {
        setConnState(
          "error",
          "Cannot reach WeAnimate on Android. Keep the app running, verify your network or tunnel, or open the latest shared link."
        );
      }
    };
  }

  function applyInitialPayload(initial) {
    if (initial.catalog && !runtime.initializedCatalog) {
      runtime.catalog = initial.catalog;
      populateCatalogSelects(initial.catalog);
      runtime.initializedCatalog = true;
    }
    if (Array.isArray(initial.projects)) runtime.projects = initial.projects;
    if (Array.isArray(initial.exports)) runtime.exports = initial.exports;
    if (initial.editor) runtime.editorState = initial.editor;
    renderAllUi();
    renderProjectsModal();
    renderExportsList();
  }

  function handleBinaryFrame(buf) {
    if (!buf || buf.byteLength < 20) return;
    const view = new DataView(buf);
    if (view.getUint8(0) !== BINARY_MAGIC_0 || view.getUint8(1) !== BINARY_MAGIC_1) return;
    const frameType = view.getUint8(2);
    const width = view.getInt32(12, false);
    const height = view.getInt32(16, false);
    const mime = frameType === 2 ? "image/png" : "image/jpeg";
    const imgBytes = new Uint8Array(buf, 20);
    const blob = new Blob([imgBytes], { type: mime });
    const url = URL.createObjectURL(blob);
    const img = new Image();
    img.onload = () => {
      if (width > 0 && height > 0 && (width !== runtime.lastFrameSize.w || height !== runtime.lastFrameSize.h)) {
        runtime.lastFrameSize = { w: width, h: height };
        el.renderedCanvas.width = width;
        el.renderedCanvas.height = height;
        el.overlayCanvas.width = width;
        el.overlayCanvas.height = height;
        fitCanvasToStage();
      }
      renderedCtx.clearRect(0, 0, el.renderedCanvas.width, el.renderedCanvas.height);
      renderedCtx.drawImage(img, 0, 0, el.renderedCanvas.width, el.renderedCanvas.height);
      URL.revokeObjectURL(url);
    };
    img.src = url;
  }

  function fitCanvasToStage() {
    const pad = 42;
    const sw = Math.max(120, el.canvasStage.clientWidth - pad);
    const sh = Math.max(120, el.canvasStage.clientHeight - pad);
    const aspect = runtime.lastFrameSize.w / Math.max(1, runtime.lastFrameSize.h);
    let dw = sw;
    let dh = dw / aspect;
    if (dh > sh) {
      dh = sh;
      dw = dh * aspect;
    }
    el.canvasFrame.style.width = Math.round(dw) + "px";
    el.canvasFrame.style.height = Math.round(dh) + "px";
    runtime.zoom = 1;
    runtime.panX = 0;
    runtime.panY = 0;
    applyViewportTransform();
  }

  function applyViewportTransform() {
    const flip = runtime.editorState?.flipHorizontal ? " scaleX(-1)" : "";
    el.canvasViewport.style.transform =
      `translate(${runtime.panX}px, ${runtime.panY}px) scale(${runtime.zoom})${flip}`;
    el.zoomReadout.textContent = Math.round(runtime.zoom * 100) + "%";
  }

  function populateSelect(selectEl, items, valKey = "id", labelKey = "label") {
    selectEl.textContent = "";
    for (const item of items) {
      const opt = document.createElement("option");
      if (typeof item === "string") {
        opt.value = item;
        opt.textContent = item;
      } else {
        opt.value = item[valKey];
        opt.textContent = item[labelKey];
      }
      selectEl.appendChild(opt);
    }
  }

  function populateCatalogSelects(cat) {
    populateSelect($("brushStyleSelect"), cat.brushes || []);
    populateSelect($("layerBlendSelect"), cat.blendModes || []);
    populateSelect($("shapeKindSelect"), cat.shapes || []);
    populateSelect($("fxEnhanceSelect"), cat.enhancePresets || []);
    populateSelect($("symmetrySelect"), cat.symmetries || []);
    populateSelect($("exportFormatSelect"), cat.exportFormats || []);
    populateSelect($("exportResSelect"), cat.exportResolutions || []);
    populateSelect($("newProjPreset"), cat.canvasPresets || []);
    populateSelect($("aiRunModeSelect"), cat.aiRunModes || []);
  }

  function renderAllUi() {
    const st = runtime.editorState;
    if (!st) return;
    const proj = st.project;

    el.projectTitle.textContent = proj ? proj.title : "No Project Open";
    el.saveStatus.textContent = proj ? `rev ${st.revision}` : "Open a project";
    $("btnUndo").disabled = !st.canUndo;
    $("btnRedo").disabled = !st.canRedo;
    $("btnOnion").classList.toggle("active", !!proj?.onionSkin?.enabled);
    $("btnGrid").classList.toggle("active", !!proj?.showGrid);
    $("btnFlipH").classList.toggle("active", !!st.flipHorizontal);
    $("btnLoop").classList.toggle("active", !!st.isLooping);
    $("btnPlay").textContent = st.isPlaying ? "⏸" : "▶";
    el.selectionBar.classList.toggle("hidden", !st.selectedElementId && (st.selectedCount || 0) === 0);

    // Sync tool rail highlight
    document.querySelectorAll(".tool-btn[data-tool]").forEach((btn) => {
      btn.classList.toggle("active", btn.dataset.tool === st.activeTool);
    });
    updateCanvasCursor();

    // Active color & brush controls
    const color = st.brushColor || "#16161D";
    $("btnQuickColor").style.background = color;
    $("colorPickerInput").value = color;
    $("colorHexLabel").textContent = color;
    $("brushStyleSelect").value = st.brushStyle || "PEN";
    $("brushSizeSlider").value = String(st.brushSizeNorm || 0.016);
    $("brushSizeVal").textContent = String(Math.round((st.brushSizeNorm || 0.016) * 1000));
    $("brushOpacitySlider").value = String(st.brushOpacity ?? 1);
    $("brushOpacityVal").textContent = Math.round((st.brushOpacity ?? 1) * 100) + "%";
    $("brushStabSlider").value = String(st.brushStabilizer ?? 0.25);
    $("brushStabVal").textContent = Math.round((st.brushStabilizer ?? 0.25) * 100) + "%";
    $("shapeKindSelect").value = st.shapeKind || "OVAL";
    $("shapeFilledCheck").checked = !!st.shapeFilled;
    $("fillTolSlider").value = String(st.fillTolerance ?? 46);
    $("fillTolVal").textContent = String(st.fillTolerance ?? 46);
    if (proj?.symmetryMode) $("symmetrySelect").value = proj.symmetryMode;

    // Palette
    el.paletteGrid.textContent = "";
    for (const hex of (st.palette || [])) {
      const b = document.createElement("button");
      b.className = "swatch-btn" + (hex.toUpperCase() === color.toUpperCase() ? " active" : "");
      b.style.background = hex;
      b.title = hex;
      b.onclick = () => fireCommand("brush.set", { color: hex });
      el.paletteGrid.appendChild(b);
    }

    // Layers
    el.layersList.textContent = "";
    if (proj && Array.isArray(proj.layers)) {
      const activeIdx = st.activeLayerIndex || 0;
      const reversed = proj.layers.slice().reverse();
      for (const layer of reversed) {
        const row = document.createElement("div");
        row.className = "layer-item" + (layer.index === activeIdx ? " active" : "");
        row.onclick = () => fireCommand("layer.select", { index: layer.index });

        const visBtn = document.createElement("button");
        visBtn.className = "mini-btn" + (layer.visible ? "" : " active");
        visBtn.textContent = layer.visible ? "👁" : "⊘";
        visBtn.title = "Toggle visibility";
        visBtn.onclick = (e) => { e.stopPropagation(); fireCommand("layer.toggle_visibility", { index: layer.index }); };

        const lockBtn = document.createElement("button");
        lockBtn.className = "mini-btn" + (layer.locked ? " active" : "");
        lockBtn.textContent = layer.locked ? "🔒" : "🔓";
        lockBtn.title = "Toggle lock";
        lockBtn.onclick = (e) => { e.stopPropagation(); fireCommand("layer.toggle_lock", { index: layer.index }); };

        const nameSpan = document.createElement("span");
        nameSpan.className = "layer-name";
        nameSpan.textContent = layer.name;
        nameSpan.ondblclick = (e) => {
          e.stopPropagation();
          const next = prompt("Rename layer", layer.name);
          if (next && next.trim()) fireCommand("layer.rename", { index: layer.index, name: next.trim() });
        };

        const upBtn = document.createElement("button");
        upBtn.className = "mini-btn";
        upBtn.textContent = "↑";
        upBtn.title = "Move up";
        upBtn.onclick = (e) => { e.stopPropagation(); fireCommand("layer.move", { index: layer.index, delta: 1 }); };

        const dnBtn = document.createElement("button");
        dnBtn.className = "mini-btn";
        dnBtn.textContent = "↓";
        dnBtn.title = "Move down";
        dnBtn.onclick = (e) => { e.stopPropagation(); fireCommand("layer.move", { index: layer.index, delta: -1 }); };

        const delBtn = document.createElement("button");
        delBtn.className = "mini-btn";
        delBtn.textContent = "✕";
        delBtn.title = "Delete layer";
        delBtn.onclick = (e) => {
          e.stopPropagation();
          fireCommand("layer.delete", { index: layer.index });
        };

        row.append(visBtn, lockBtn, nameSpan, upBtn, dnBtn, delBtn);
        el.layersList.appendChild(row);
      }

      const activeLayer = proj.layers[activeIdx];
      if (activeLayer) {
        $("layerOpacitySlider").value = String(activeLayer.opacity);
        $("layerOpacityVal").textContent = Math.round(activeLayer.opacity * 100) + "%";
        $("layerBlendSelect").value = activeLayer.blendMode || "NORMAL";
      }

      // Project inputs (avoid clobbering focused inputs)
      if (document.activeElement !== $("projTitleInput")) $("projTitleInput").value = proj.title;
      if (document.activeElement !== $("projFpsInput")) $("projFpsInput").value = String(proj.fps);
      if (document.activeElement !== $("projBgInput")) $("projBgInput").value = proj.backgroundColor || "#FFFFFF";
      $("onionPrevInput").value = String(proj.onionSkin?.prevFrames ?? 2);
      $("onionNextInput").value = String(proj.onionSkin?.nextFrames ?? 1);
      $("onionOpacitySlider").value = String(proj.onionSkin?.opacity ?? 0.32);

      // Timeline
      el.frameCounter.textContent = `F ${(st.currentFrameIndex || 0) + 1} / ${proj.frameCount}`;
      el.fpsBadge.textContent = `${proj.fps} fps`;
      el.timelineStrip.textContent = "";
      for (let i = 0; i < proj.frameCount; i++) {
        const cell = document.createElement("button");
        cell.className = "frame-cell"
          + (i === st.currentFrameIndex ? " active" : "")
          + (proj.framePopulated && proj.framePopulated[i] ? " populated" : "");
        cell.setAttribute("role", "option");
        cell.setAttribute("aria-selected", String(i === st.currentFrameIndex));
        const num = document.createElement("span");
        num.className = "frame-num";
        num.textContent = String(i + 1);
        cell.appendChild(num);
        cell.onclick = () => fireCommand("timeline.select_frame", { index: i }, false);
        el.timelineStrip.appendChild(cell);
      }
    }

    // Assets / Symbols
    el.symbolsList.textContent = "";
    const symbols = st.symbols || [];
    if (symbols.length === 0) {
      const empty = document.createElement("p");
      empty.className = "helper-text";
      empty.textContent = "No saved assets yet. Select a drawing or upload an image.";
      el.symbolsList.appendChild(empty);
    } else {
      for (const sym of symbols) {
        const card = document.createElement("div");
        card.className = "asset-card";
        const info = document.createElement("div");
        const title = document.createElement("div");
        title.textContent = sym.name;
        const meta = document.createElement("div");
        meta.className = "layer-meta";
        meta.textContent = sym.isAnimated ? "Animated asset" : `${sym.elementCount} item(s)`;
        info.append(title, meta);
        const btns = document.createElement("div");
        btns.style.display = "flex";
        btns.style.gap = "4px";
        const ins = document.createElement("button");
        ins.className = "btn btn-small btn-primary";
        ins.textContent = "Insert";
        ins.onclick = () => fireCommand("asset.insert_symbol", { symbolId: sym.id });
        const del = document.createElement("button");
        del.className = "btn btn-small btn-danger-ghost";
        del.textContent = "✕";
        del.onclick = () => fireCommand("asset.delete_symbol", { symbolId: sym.id });
        btns.append(ins, del);
        card.append(info, btns);
        el.symbolsList.appendChild(card);
      }
    }

    // Export status
    const ex = st.exportState || { status: "idle" };
    const box = $("exportProgressBox");
    if (ex.status === "idle") {
      box.classList.add("hidden");
    } else {
      box.classList.remove("hidden");
      box.textContent = "";
      if (ex.status === "rendering") {
        box.textContent = `Rendering ${ex.format}: ${Math.round((ex.progress || 0) * 100)}%`;
      } else if (ex.status === "completed") {
        const txt = document.createElement("span");
        txt.textContent = `Ready: ${ex.fileName} (${ex.sizeLabel}) `;
        const dl = document.createElement("button");
        dl.className = "btn btn-small btn-primary";
        dl.textContent = "Download";
        dl.onclick = () => downloadExportFile(ex.fileName);
        box.append(txt, dl);
      } else if (ex.status === "error") {
        box.textContent = `Export failed: ${ex.message || "Unknown error"}`;
      }
    }

    // AI Artist & Director Plan status
    const ai = st.aiArtist || {};
    $("aiStatusHeadline").textContent = ai.isRunning
      ? "Running…"
      : ai.isPaused
        ? "Paused"
        : ai.isCompleted
          ? "Completed"
          : (ai.directorSummary || "Idle");
    $("aiStatusOp").textContent = ai.objective || ai.lastOperation || "";

    const dirMeta = $("aiDirectorMeta");
    const dir = ai.director;
    if (dir && (dir.overallStatusLabel || dir.visualReviewSource || dir.checkpointCount > 0)) {
      dirMeta.classList.remove("hidden");
      const parts = [];
      if (dir.visualReviewSource) parts.push(`Review: ${dir.visualReviewSource}`);
      if (typeof dir.checkpointCount === "number") parts.push(`Checkpoints: ${dir.checkpointCount}`);
      if (typeof dir.continuityDefectCount === "number") parts.push(`Defects: ${dir.continuityDefectCount}`);
      if (typeof dir.aiLayerCount === "number") parts.push(`AI layers: ${dir.aiLayerCount}`);
      dirMeta.textContent = parts.join(" · ");
    } else {
      dirMeta.classList.add("hidden");
    }

    const palRow = $("aiPaletteRow");
    palRow.textContent = "";
    for (const hex of (ai.paletteHexes || []).slice(0, 12)) {
      const dot = document.createElement("span");
      dot.className = "palette-dot";
      dot.style.background = hex;
      dot.title = hex;
      palRow.appendChild(dot);
    }

    const stagesBox = $("aiStagesList");
    stagesBox.textContent = "";
    for (const stage of (ai.stages || [])) {
      const row = document.createElement("div");
      row.className = "ai-stage-row";
      const label = document.createElement("span");
      label.textContent = `${stage.title} (${stage.layerName})`;
      const badge = document.createElement("span");
      const stName = stage.status || "PENDING";
      badge.className = "stage-badge" +
        (stName === "COMPLETED" || stage.verified ? " done" : stName === "IN_PROGRESS" ? " active" : "");
      badge.textContent = stage.verified ? "VERIFIED" : stName;
      row.append(label, badge);
      stagesBox.appendChild(row);
    }

    const feed = $("aiLogFeed");
    feed.textContent = "";
    for (const line of (ai.logFeed || [])) {
      const div = document.createElement("div");
      div.className = "ai-log-item";
      div.textContent = line;
      feed.appendChild(div);
    }

    // FX Studio, Tracker Tags & Rig controls (active layer)
    const activeLayer = st.project?.layers?.[st.activeLayerIndex] || null;
    if (activeLayer && activeLayer.effects) {
      const fx = activeLayer.effects;
      $("fxEnhanceSelect").value = fx.enhancePreset || "NONE";
      $("fxBrightSlider").value = String(fx.brightness ?? 0);
      $("fxBrightVal").textContent = String(Math.round(fx.brightness ?? 0));
      $("fxContrastSlider").value = String(fx.contrast ?? 1);
      $("fxContrastVal").textContent = (fx.contrast ?? 1).toFixed(2);
      $("fxSatSlider").value = String(fx.saturation ?? 1);
      $("fxSatVal").textContent = (fx.saturation ?? 1).toFixed(2);
      $("fxTempSlider").value = String(fx.temperature ?? 0);
      $("fxTempVal").textContent = String(Math.round(fx.temperature ?? 0));
      $("fxGlowSlider").value = String(fx.glowRadius ?? 0);
      if (fx.glowColor) $("fxGlowColor").value = fx.glowColor;
      $("fxVigSlider").value = String(fx.vignette ?? 0);
      $("fxChromaSlider").value = String(fx.chromaticShift ?? 0);
      $("fxPixelSlider").value = String(fx.pixelate ?? 0);
    }

    const fxPresetsBox = $("fxPresetsList");
    fxPresetsBox.textContent = "";
    for (const fp of (st.fxPresets || []).slice(0, 12)) {
      const row = document.createElement("div");
      row.className = "tag-row";
      const nm = document.createElement("span");
      nm.className = "tag-name";
      nm.textContent = fp.name;
      const applyBtn = document.createElement("button");
      applyBtn.className = "btn btn-small btn-ghost";
      applyBtn.textContent = "Apply";
      applyBtn.onclick = () => fireCommand("fx.apply_preset", { presetId: fp.id });
      row.append(nm, applyBtn);
      fxPresetsBox.appendChild(row);
    }

    const tagsBox = $("trackerTagsList");
    tagsBox.textContent = "";
    const tags = st.project?.trackerTags || [];
    if (tags.length === 0) {
      const hint = document.createElement("div");
      hint.className = "helper-text";
      hint.textContent = "No tracker tags yet. Create one to tag strokes, layers, and FX looks.";
      tagsBox.appendChild(hint);
    } else {
      for (const tg of tags) {
        const row = document.createElement("div");
        row.className = "tag-row";
        const dot = document.createElement("span");
        dot.className = "tag-dot";
        dot.style.background = tg.color || "#00E5A3";
        const nm = document.createElement("span");
        nm.className = "tag-name";
        nm.textContent = tg.name + (st.activeBrushTagId === tg.id ? " ★" : "");
        const brushBtn = document.createElement("button");
        brushBtn.className = "mini-btn" + (st.activeBrushTagId === tg.id ? " active" : "");
        brushBtn.textContent = "✎";
        brushBtn.title = "Tag new brush strokes";
        brushBtn.onclick = () => fireCommand("tag.set_brush", { tagId: st.activeBrushTagId === tg.id ? "" : tg.id }, false);
        const selBtn = document.createElement("button");
        selBtn.className = "mini-btn";
        selBtn.textContent = "◎";
        selBtn.title = "Select elements with tag";
        selBtn.onclick = () => fireCommand("tag.select_elements", { tagId: tg.id }, false);
        const skipBtn = document.createElement("button");
        skipBtn.className = "mini-btn" + (tg.skipOnExport ? " active" : "");
        skipBtn.textContent = tg.skipOnExport ? "⊘" : "✓";
        skipBtn.title = tg.skipOnExport ? "Hidden on export (click to include)" : "Included in export (click to skip)";
        skipBtn.onclick = () => fireCommand("tag.toggle_skip_export", { tagId: tg.id });
        const delBtn = document.createElement("button");
        delBtn.className = "mini-btn";
        delBtn.textContent = "✕";
        delBtn.title = "Delete tag";
        delBtn.onclick = () => fireCommand("tag.delete", { tagId: tg.id });
        row.append(dot, nm, brushBtn, selBtn, skipBtn, delBtn);
        tagsBox.appendChild(row);
      }
    }

    $("btnRigOverlay").classList.toggle("active", Boolean(st.showRigOverlay));
    if (activeLayer && activeLayer.rig) {
      const rg = activeLayer.rig;
      $("rigEnabledCheck").checked = Boolean(rg.enabled);
      $("rigPivotX").value = String(rg.pivotX ?? 0.5);
      $("rigPivotY").value = String(rg.pivotY ?? 0.65);
      $("rigJointX").value = String(rg.jointX ?? 0.5);
      $("rigJointY").value = String(rg.jointY ?? 0.35);
      $("rigSwingStart").value = String(Math.round(rg.swingStartDeg ?? -22));
      $("rigSwingEnd").value = String(Math.round(rg.swingEndDeg ?? 22));
    }

    // Audio Timeline bar
    const audio = st.project?.audioTrack;
    const audioBar = $("audioBar");
    if (audio) {
      audioBar.classList.remove("hidden");
      $("audioTrackName").textContent = `♪ ${audio.displayName}`;
      $("btnAudioMute").classList.toggle("active", Boolean(audio.isMuted));
      $("btnAudioMute").textContent = audio.isMuted ? "Muted" : "Mute";
      $("audioVolSlider").value = String(audio.volume ?? 1);
      $("audioOffsetInput").value = String(audio.startFrameOffset ?? 0);
      $("btnAudioScrub").classList.toggle("active", Boolean(st.audioScrubEnabled));
    } else {
      audioBar.classList.add("hidden");
    }

    applyViewportTransform();
  }

  function renderProjectsModal() {
    el.projectsGrid.textContent = "";
    for (const p of runtime.projects) {
      const card = document.createElement("button");
      card.className = "project-card";
      const title = document.createElement("div");
      title.className = "project-card-title";
      title.textContent = p.title;
      const meta = document.createElement("div");
      meta.className = "project-card-meta";
      meta.textContent = `${p.frameCount} frames · ${p.fps} fps`;
      card.append(title, meta);
      card.onclick = () => {
        fireCommand("project.open", { projectId: p.id });
        $("projectsModal").classList.add("hidden");
      };
      el.projectsGrid.appendChild(card);
    }
  }

  function renderExportsList() {
    el.exportsList.textContent = "";
    for (const m of runtime.exports) {
      const card = document.createElement("div");
      card.className = "export-card";
      const info = document.createElement("div");
      const name = document.createElement("div");
      name.textContent = m.title + " (" + m.format + ")";
      const meta = document.createElement("div");
      meta.className = "layer-meta";
      meta.textContent = `${m.width}×${m.height} · ${m.sizeLabel}`;
      info.append(name, meta);
      const dl = document.createElement("button");
      dl.className = "btn btn-small btn-ghost";
      dl.textContent = "Get";
      dl.onclick = () => downloadExportFile(m.fileName);
      card.append(info, dl);
      el.exportsList.appendChild(card);
    }
  }

  async function downloadExportFile(fileName) {
    if (!runtime.token || !fileName) return;
    try {
      const resp = await fetch("/api/export/" + encodeURIComponent(fileName), {
        headers: { Authorization: "Bearer " + runtime.token },
      });
      if (!resp.ok) {
        showToast("Download failed (" + resp.status + ")");
        return;
      }
      const blob = await resp.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = fileName;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 4000);
    } catch (_err) {
      showToast("Failed to download export.");
    }
  }

  async function uploadImageFile(file) {
    if (!runtime.token || !file) return;
    if (file.size > 12 * 1024 * 1024) {
      showToast("Image must be 12 MB or smaller.");
      return;
    }
    try {
      const buf = await file.arrayBuffer();
      const resp = await fetch("/api/upload", {
        method: "POST",
        headers: {
          Authorization: "Bearer " + runtime.token,
          "Content-Type": file.type || "application/octet-stream",
          "X-File-Name": encodeURIComponent(file.name),
        },
        body: buf,
      });
      const json = await resp.json();
      showToast(json.message || (json.ok ? "Uploaded image" : "Upload failed"));
    } catch (_err) {
      showToast("Image upload failed.");
    }
  }

  // Interactive Canvas Drawing, Selection, Shapes, Pan & Zoom
  function updateCanvasCursor() {
    const tool = runtime.editorState?.activeTool || "DRAW";
    el.canvasFrame.classList.toggle("pan-cursor", runtime.panMode || runtime.spacePan);
    el.canvasFrame.classList.toggle("select-cursor", tool === "SELECT" && !runtime.panMode && !runtime.spacePan);
  }

  function pointerToNorm(ev) {
    const rect = el.overlayCanvas.getBoundingClientRect();
    let nx = (ev.clientX - rect.left) / Math.max(1, rect.width);
    const ny = (ev.clientY - rect.top) / Math.max(1, rect.height);
    if (runtime.editorState?.flipHorizontal) nx = 1 - nx;
    return {
      x: Math.max(0, Math.min(1, nx)),
      y: Math.max(0, Math.min(1, ny)),
      p: ev.pressure && ev.pressure > 0 ? Math.min(1.5, Math.max(0.1, ev.pressure)) : 0.65,
    };
  }

  function drawOverlayPreview() {
    const w = el.overlayCanvas.width;
    const h = el.overlayCanvas.height;
    overlayCtx.clearRect(0, 0, w, h);
    const st = runtime.editorState || {};

    if (runtime.strokePoints.length >= 1) {
      const isEraser = st.activeTool === "ERASER";
      overlayCtx.save();
      overlayCtx.lineCap = "round";
      overlayCtx.lineJoin = "round";
      overlayCtx.strokeStyle = isEraser ? "rgba(255,31,113,0.45)" : (st.brushColor || "#16161D");
      overlayCtx.globalAlpha = isEraser ? 0.65 : (st.brushOpacity ?? 1);
      overlayCtx.lineWidth = Math.max(1.5, (st.brushSizeNorm || 0.016) * Math.min(w, h));
      overlayCtx.beginPath();
      runtime.strokePoints.forEach((pt, idx) => {
        const px = pt.x * w;
        const py = pt.y * h;
        if (idx === 0) overlayCtx.moveTo(px, py);
        else overlayCtx.lineTo(px, py);
      });
      if (runtime.strokePoints.length === 1) {
        const p = runtime.strokePoints[0];
        overlayCtx.lineTo(p.x * w + 0.5, p.y * h + 0.5);
      }
      overlayCtx.stroke();
      overlayCtx.restore();
    } else if (runtime.shapeStart && runtime.shapeEnd) {
      overlayCtx.save();
      overlayCtx.strokeStyle = st.brushColor || "#16161D";
      overlayCtx.lineWidth = Math.max(2, (st.brushSizeNorm || 0.016) * Math.min(w, h));
      const x1 = runtime.shapeStart.x * w;
      const y1 = runtime.shapeStart.y * h;
      const x2 = runtime.shapeEnd.x * w;
      const y2 = runtime.shapeEnd.y * h;
      overlayCtx.strokeRect(Math.min(x1, x2), Math.min(y1, y2), Math.abs(x2 - x1), Math.abs(y2 - y1));
      overlayCtx.restore();
    }
  }

  el.overlayCanvas.addEventListener("pointerdown", (ev) => {
    if (!runtime.editorState?.project) {
      showToast("Open or create a project first.");
      return;
    }
    if (ev.button === 1 || runtime.panMode || runtime.spacePan) {
      runtime.isPanning = true;
      runtime.panStart = { x: ev.clientX, y: ev.clientY, ox: runtime.panX, oy: runtime.panY };
      el.overlayCanvas.setPointerCapture(ev.pointerId);
      return;
    }
    if (ev.button !== 0) return;

    const pt = pointerToNorm(ev);
    const tool = runtime.editorState.activeTool || "DRAW";
    runtime.activePointer = ev.pointerId;
    el.overlayCanvas.setPointerCapture(ev.pointerId);

    if (tool === "FILL") {
      fireCommand("canvas.fill_tap", { x: pt.x, y: pt.y });
      return;
    }
    if (tool === "EYEDROPPER") {
      fireCommand("canvas.pick_color", { x: pt.x, y: pt.y }, false);
      return;
    }
    if (tool === "TEXT") {
      $("textToolInput").value = "";
      $("textModal").classList.remove("hidden");
      $("textToolInput").focus();
      return;
    }
    if (tool === "SELECT") {
      fireCommand("canvas.select_at", { x: pt.x, y: pt.y }, false);
      return;
    }
    if (tool === "SHAPES") {
      runtime.shapeStart = pt;
      runtime.shapeEnd = pt;
      drawOverlayPreview();
      return;
    }
    runtime.strokePoints = [pt];
    drawOverlayPreview();
  });

  el.overlayCanvas.addEventListener("pointermove", (ev) => {
    if (runtime.isPanning) {
      runtime.panX = runtime.panStart.ox + (ev.clientX - runtime.panStart.x);
      runtime.panY = runtime.panStart.oy + (ev.clientY - runtime.panStart.y);
      applyViewportTransform();
      return;
    }
    if (runtime.activePointer !== ev.pointerId) return;
    const pt = pointerToNorm(ev);
    if (runtime.shapeStart) {
      runtime.shapeEnd = pt;
      drawOverlayPreview();
      return;
    }
    if (runtime.strokePoints.length > 0) {
      const last = runtime.strokePoints[runtime.strokePoints.length - 1];
      const dx = pt.x - last.x;
      const dy = pt.y - last.y;
      if (dx * dx + dy * dy > 0.000004) {
        runtime.strokePoints.push(pt);
        drawOverlayPreview();
      }
    }
  });

  function finishPointer(ev) {
    if (runtime.isPanning) {
      runtime.isPanning = false;
      return;
    }
    if (runtime.activePointer !== ev.pointerId) return;
    runtime.activePointer = null;
    if (runtime.shapeStart && runtime.shapeEnd) {
      const a = runtime.shapeStart;
      const b = runtime.shapeEnd;
      runtime.shapeStart = null;
      runtime.shapeEnd = null;
      drawOverlayPreview();
      fireCommand("canvas.add_shape", { x1: a.x, y1: a.y, x2: b.x, y2: b.y });
      return;
    }
    if (runtime.strokePoints.length > 0) {
      const pts = runtime.strokePoints.slice(0, 3800);
      runtime.strokePoints = [];
      drawOverlayPreview();
      fireCommand("canvas.draw_stroke", {
        points: pts,
        isEraser: (runtime.editorState?.activeTool || "DRAW") === "ERASER",
      });
    }
  }
  el.overlayCanvas.addEventListener("pointerup", finishPointer);
  el.overlayCanvas.addEventListener("pointercancel", finishPointer);

  // Wheel zoom centered gracefully
  el.canvasStage.addEventListener("wheel", (ev) => {
    ev.preventDefault();
    const factor = ev.deltaY < 0 ? 1.12 : 0.89;
    runtime.zoom = Math.max(0.25, Math.min(6, runtime.zoom * factor));
    applyViewportTransform();
  }, { passive: false });

  // Sidebar drag resize
  const resizer = $("sidebarResizer");
  let resizing = false;
  resizer.addEventListener("pointerdown", (ev) => { resizing = true; resizer.setPointerCapture(ev.pointerId); });
  resizer.addEventListener("pointermove", (ev) => {
    if (!resizing) return;
    const width = Math.max(240, Math.min(480, window.innerWidth - ev.clientX));
    document.documentElement.style.setProperty("--inspector-w", width + "px");
    fitCanvasToStage();
  });
  resizer.addEventListener("pointerup", () => { resizing = false; });

  // Wire UI Buttons & Inputs
  el.pairingForm.addEventListener("submit", (ev) => {
    ev.preventDefault();
    pairWithCode(el.pairingCodeInput.value.trim(), el.deviceLabelInput.value.trim());
  });

  $("btnUndo").onclick = () => fireCommand("undo", {}, false);
  $("btnRedo").onclick = () => fireCommand("redo", {}, false);
  $("btnZoomIn").onclick = () => { runtime.zoom = Math.min(6, runtime.zoom * 1.2); applyViewportTransform(); };
  $("btnZoomOut").onclick = () => { runtime.zoom = Math.max(0.25, runtime.zoom / 1.2); applyViewportTransform(); };
  $("btnFit").onclick = () => fitCanvasToStage();
  $("btnOnion").onclick = () => fireCommand("view.toggle_onion");
  $("btnGrid").onclick = () => fireCommand("view.toggle_grid");
  $("btnFlipH").onclick = () => fireCommand("view.toggle_flip_h");
  $("btnSave").onclick = () => fireCommand("project.save", {}, false);
  $("btnExportTab").onclick = () => activateTab("project");
  $("btnToggleSidebar").onclick = () => { el.inspector.classList.toggle("collapsed"); fitCanvasToStage(); };
  $("btnFullscreen").onclick = () => {
    if (!document.fullscreenElement) document.documentElement.requestFullscreen?.();
    else document.exitFullscreen?.();
  };
  $("btnDisconnect").onclick = () => {
    runtime.manualDisconnect = true;
    runtime.token = null;
    if (runtime.ws) runtime.ws.close();
    setConnState("disconnected", "Disconnected from Android.");
    el.pairingOverlay.classList.remove("hidden");
  };

  $("btnProjects").onclick = () => {
    sendCommand("project.list", {}, false).then((res) => {
      if (res.ok && Array.isArray(res.data?.projects)) {
        runtime.projects = res.data.projects;
        renderProjectsModal();
      }
    }).catch(() => {});
    $("projectsModal").classList.remove("hidden");
  };
  $("btnCloseProjects").onclick = () => $("projectsModal").classList.add("hidden");
  $("btnCreateProject").onclick = () => {
    const title = $("newProjTitle").value.trim() || "Untitled Desktop";
    const preset = $("newProjPreset").value || "LANDSCAPE";
    const fps = parseInt($("newProjFps").value, 10) || 12;
    sendCommand("project.create", { title, preset, fps, frameCount: 8 }).then((res) => {
      if (res.ok) {
        $("newProjTitle").value = "";
        $("projectsModal").classList.add("hidden");
        showToast("Created " + title);
      } else {
        showToast(res.message || "Could not create project");
      }
    }).catch((err) => showToast(err.message));
  };

  $("btnShortcuts").onclick = () => {
    window.WeAnimateShortcuts.renderList($("shortcutsList"));
    $("shortcutsModal").classList.remove("hidden");
  };
  $("btnCloseShortcuts").onclick = () => $("shortcutsModal").classList.add("hidden");

  $("btnCloseText").onclick = () => $("textModal").classList.add("hidden");
  $("btnTextCancel").onclick = () => $("textModal").classList.add("hidden");
  $("btnTextAddSubmit").onclick = () => {
    const text = $("textToolInput").value.trim();
    if (!text) return;
    fireCommand("canvas.add_text", { text });
    $("textModal").classList.add("hidden");
  };

  document.querySelectorAll(".tool-btn[data-tool]").forEach((btn) => {
    btn.onclick = () => {
      runtime.panMode = false;
      $("btnPanMode").classList.remove("active");
      fireCommand("tool.set", { tool: btn.dataset.tool }, false);
    };
  });
  $("btnPanMode").onclick = () => {
    runtime.panMode = !runtime.panMode;
    $("btnPanMode").classList.toggle("active", runtime.panMode);
    updateCanvasCursor();
  };
  $("btnQuickColor").onclick = () => activateTab("brush");

  function activateTab(tabId) {
    document.querySelectorAll(".tab-btn").forEach((b) => b.classList.toggle("active", b.dataset.tab === tabId));
    document.querySelectorAll(".tab-panel").forEach((p) => p.classList.toggle("active", p.id === "tab-" + tabId));
    if (tabId === "project") {
      sendCommand("export.list", {}, false).then((res) => {
        if (res.ok && Array.isArray(res.data?.exports)) {
          runtime.exports = res.data.exports;
          renderExportsList();
        }
      }).catch(() => {});
    }
  }
  document.querySelectorAll(".tab-btn").forEach((b) => { b.onclick = () => activateTab(b.dataset.tab); });

  // Selection floating bar
  $("btnSelDup").onclick = () => fireCommand("canvas.duplicate_selected");
  $("btnSelDel").onclick = () => fireCommand("canvas.delete_selected");
  $("btnSelSaveAsset").onclick = () => {
    const name = prompt("Save selection as asset", "Desktop Pose");
    if (name && name.trim()) fireCommand("asset.save_selection", { name: name.trim() });
  };
  $("btnSelClear").onclick = () => fireCommand("canvas.clear_selection", {}, false);

  // Layers
  $("btnAddLayer").onclick = () => fireCommand("layer.add");
  $("layerOpacitySlider").onchange = (ev) => fireCommand("layer.set_opacity", {
    index: runtime.editorState?.activeLayerIndex || 0,
    opacity: parseFloat(ev.target.value),
  });
  $("layerBlendSelect").onchange = (ev) => fireCommand("layer.set_blend", {
    index: runtime.editorState?.activeLayerIndex || 0,
    blendMode: ev.target.value,
  });

  // Brush & Color
  $("colorPickerInput").onchange = (ev) => fireCommand("brush.set", { color: ev.target.value }, false);
  $("brushStyleSelect").onchange = (ev) => fireCommand("brush.set", { style: ev.target.value }, false);
  $("brushSizeSlider").oninput = (ev) => { $("brushSizeVal").textContent = String(Math.round(parseFloat(ev.target.value) * 1000)); };
  $("brushSizeSlider").onchange = (ev) => fireCommand("brush.set", { sizeNorm: parseFloat(ev.target.value) }, false);
  $("brushOpacitySlider").onchange = (ev) => fireCommand("brush.set", { opacity: parseFloat(ev.target.value) }, false);
  $("brushStabSlider").onchange = (ev) => fireCommand("brush.set", { stabilizer: parseFloat(ev.target.value) }, false);
  $("symmetrySelect").onchange = (ev) => fireCommand("brush.set", { symmetry: ev.target.value }, false);
  $("shapeKindSelect").onchange = (ev) => fireCommand("brush.set", { shapeKind: ev.target.value }, false);
  $("shapeFilledCheck").onchange = (ev) => fireCommand("brush.set", { shapeFilled: ev.target.checked }, false);
  $("fillTolSlider").onchange = (ev) => fireCommand("brush.set", { fillTolerance: parseInt(ev.target.value, 10) }, false);

  // Assets upload
  $("btnUploadImage").onclick = () => $("fileUploadInput").click();
  $("fileUploadInput").onchange = (ev) => {
    const f = ev.target.files?.[0];
    if (f) uploadImageFile(f);
    ev.target.value = "";
  };

  // Project & Export
  $("btnApplyProjSettings").onclick = () => fireCommand("project.update_settings", {
    title: $("projTitleInput").value.trim(),
    fps: parseInt($("projFpsInput").value, 10) || 12,
    backgroundColor: $("projBgInput").value,
  });
  $("onionPrevInput").onchange = (ev) => fireCommand("view.set_onion", { prevFrames: parseInt(ev.target.value, 10) || 0 }, false);
  $("onionNextInput").onchange = (ev) => fireCommand("view.set_onion", { nextFrames: parseInt(ev.target.value, 10) || 0 }, false);
  $("onionOpacitySlider").onchange = (ev) => fireCommand("view.set_onion", { opacity: parseFloat(ev.target.value) }, false);
  $("btnStartExport").onclick = () => fireCommand("export.start", {
    format: $("exportFormatSelect").value,
    resolution: $("exportResSelect").value,
  });
  $("btnExportSvg").onclick = () => {
    sendCommand("export.svg_frame", {}, false).then((res) => {
      if (!res.ok || !res.data?.svg) {
        showToast(res.message || "SVG export failed");
        return;
      }
      const blob = new Blob([res.data.svg], { type: "image/svg+xml" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `weanimate_frame_${(res.data.frameIndex || 0) + 1}.svg`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 3000);
    }).catch((err) => showToast(err.message));
  };

  // AI Artist
  $("btnAiStart").onclick = () => {
    const prompt = $("aiPromptInput").value.trim();
    if (!prompt) { showToast("Enter an animation prompt."); return; }
    fireCommand("ai.start", { prompt, runMode: $("aiRunModeSelect").value });
  };
  $("btnAiPause").onclick = () => fireCommand("ai.pause_resume", {}, false);
  $("btnAiStop").onclick = () => fireCommand("ai.stop", {}, false);

  // FX Studio
  const pushFx = () => fireCommand("fx.set_layer_adjust", {
    layerIndex: runtime.editorState?.activeLayerIndex || 0,
    enhancePreset: $("fxEnhanceSelect").value,
    brightness: parseFloat($("fxBrightSlider").value),
    contrast: parseFloat($("fxContrastSlider").value),
    saturation: parseFloat($("fxSatSlider").value),
    temperature: parseFloat($("fxTempSlider").value),
    glowRadius: parseFloat($("fxGlowSlider").value),
    glowColor: $("fxGlowColor").value,
    vignette: parseFloat($("fxVigSlider").value),
    chromaticShift: parseFloat($("fxChromaSlider").value),
    pixelate: parseFloat($("fxPixelSlider").value),
  });
  ["fxEnhanceSelect", "fxBrightSlider", "fxContrastSlider", "fxSatSlider", "fxTempSlider", "fxGlowSlider", "fxGlowColor", "fxVigSlider", "fxChromaSlider", "fxPixelSlider"].forEach((id) => {
    $(id).onchange = pushFx;
  });
  $("btnFxReset").onclick = () => fireCommand("fx.reset_layer", { layerIndex: runtime.editorState?.activeLayerIndex || 0 });
  $("btnFxSaveLook").onclick = () => {
    const name = $("fxLookNameInput").value.trim();
    if (!name) { showToast("Enter a look name."); return; }
    fireCommand("fx.save_look", { name, layerIndex: runtime.editorState?.activeLayerIndex || 0 });
    $("fxLookNameInput").value = "";
  };

  // Tracker Tags
  $("btnTagCreate").onclick = () => {
    const name = $("tagNewNameInput").value.trim();
    if (!name) { showToast("Enter a tag name."); return; }
    fireCommand("tag.create", { name });
    $("tagNewNameInput").value = "";
  };

  // Rig / IK Pivot
  const pushRig = () => fireCommand("rig.update", {
    layerIndex: runtime.editorState?.activeLayerIndex || 0,
    enabled: $("rigEnabledCheck").checked,
    pivotX: parseFloat($("rigPivotX").value),
    pivotY: parseFloat($("rigPivotY").value),
    jointX: parseFloat($("rigJointX").value),
    jointY: parseFloat($("rigJointY").value),
    swingStartDeg: parseFloat($("rigSwingStart").value) || -22,
    swingEndDeg: parseFloat($("rigSwingEnd").value) || 22,
  });
  $("btnRigOverlay").onclick = () => fireCommand("rig.toggle_overlay", {}, false);
  ["rigEnabledCheck", "rigPivotX", "rigPivotY", "rigJointX", "rigJointY", "rigSwingStart", "rigSwingEnd"].forEach((id) => {
    $(id).onchange = pushRig;
  });
  $("btnRigBakeSwing").onclick = () => fireCommand("rig.bake_swing", {
    layerIndex: runtime.editorState?.activeLayerIndex || 0,
    startFrame: 0,
    endFrame: Math.max(0, (runtime.editorState?.project?.frameCount || 1) - 1),
    easeInOut: true,
    pingPong: true,
  });

  // Audio Timeline Controls
  $("btnAudioMute").onclick = () => fireCommand("audio.toggle_mute", {}, false);
  $("audioVolSlider").onchange = (ev) => fireCommand("audio.set_volume", { volume: parseFloat(ev.target.value) }, false);
  $("audioOffsetInput").onchange = (ev) => fireCommand("audio.set_offset", { offsetFrames: parseInt(ev.target.value, 10) || 0 });
  $("btnAudioScrub").onclick = () => fireCommand("audio.set_scrub", { enabled: !runtime.editorState?.audioScrubEnabled }, false);
  $("btnAudioRemove").onclick = () => fireCommand("audio.remove");

  // Timeline
  $("btnPrevFrame").onclick = () => fireCommand("timeline.step_frame", { delta: -1 }, false);
  $("btnNextFrame").onclick = () => fireCommand("timeline.step_frame", { delta: 1 }, false);
  $("btnPlay").onclick = () => fireCommand("playback.toggle", {}, false);
  $("btnLoop").onclick = () => fireCommand("playback.toggle_loop", {}, false);
  $("btnAddFrame").onclick = () => fireCommand("timeline.add_frame");
  $("btnDupFrame").onclick = () => fireCommand("timeline.duplicate_frame");
  $("btnClearFrame").onclick = () => fireCommand("timeline.clear_frame");
  $("btnDelFrame").onclick = () => fireCommand("timeline.delete_frame");
  $("timelineZoomSlider").oninput = (ev) => {
    el.timelineStrip.style.setProperty("--tl-zoom", ev.target.value);
  };

  // Keyboard shortcuts
  window.WeAnimateShortcuts.install({
    undo: () => fireCommand("undo", {}, false),
    redo: () => fireCommand("redo", {}, false),
    save: () => fireCommand("project.save", {}, false),
    play: () => fireCommand("playback.toggle", {}, false),
    tool_draw: () => fireCommand("tool.set", { tool: "DRAW" }, false),
    tool_eraser: () => fireCommand("tool.set", { tool: "ERASER" }, false),
    tool_select: () => fireCommand("tool.set", { tool: "SELECT" }, false),
    tool_shapes: () => fireCommand("tool.set", { tool: "SHAPES" }, false),
    tool_fill: () => fireCommand("tool.set", { tool: "FILL" }, false),
    tool_text: () => fireCommand("tool.set", { tool: "TEXT" }, false),
    tool_pick: () => fireCommand("tool.set", { tool: "EYEDROPPER" }, false),
    toggle_grid: () => fireCommand("view.toggle_grid"),
    toggle_onion: () => fireCommand("view.toggle_onion"),
    prev_frame: () => fireCommand("timeline.step_frame", { delta: -1 }, false),
    next_frame: () => fireCommand("timeline.step_frame", { delta: 1 }, false),
    zoom_in: () => { runtime.zoom = Math.min(6, runtime.zoom * 1.15); applyViewportTransform(); },
    zoom_out: () => { runtime.zoom = Math.max(0.25, runtime.zoom / 1.15); applyViewportTransform(); },
    zoom_fit: () => fitCanvasToStage(),
    delete_sel: () => {
      if (runtime.editorState?.selectedElementId) {
        fireCommand("canvas.delete_selected");
        return true;
      }
      return false;
    },
    onPanHold: (held) => {
      runtime.spacePan = held;
      updateCanvasCursor();
    },
  });

  window.addEventListener("resize", fitCanvasToStage);

  // Auto-pair if URL contains ?pair=XXXX (QR code scan convenience; scrubbed immediately)
  const params = new URLSearchParams(window.location.search);
  const autoCode = params.get("pair");
  if (autoCode) {
    el.pairingCodeInput.value = autoCode;
    pairWithCode(autoCode, detectDeviceLabel());
  } else {
    setConnState("pairing");
  }
})();
