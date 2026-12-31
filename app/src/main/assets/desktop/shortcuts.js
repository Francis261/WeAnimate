(function () {
  "use strict";

  const DEFAULT_BINDINGS = [
    { id: "undo", label: "Undo", combo: "Mod+Z" },
    { id: "redo", label: "Redo", combo: "Mod+Shift+Z" },
    { id: "save", label: "Save project", combo: "Mod+S" },
    { id: "play", label: "Play / Pause", combo: "Mod+Enter" },
    { id: "tool_draw", label: "Draw brush tool", combo: "B" },
    { id: "tool_eraser", label: "Eraser tool", combo: "E" },
    { id: "tool_select", label: "Select tool", combo: "V" },
    { id: "tool_shapes", label: "Shapes tool", combo: "S" },
    { id: "tool_fill", label: "Paint bucket fill", combo: "F" },
    { id: "tool_text", label: "Text tool", combo: "T" },
    { id: "tool_pick", label: "Eyedropper picker", combo: "I" },
    { id: "toggle_grid", label: "Toggle grid overlay", combo: "G" },
    { id: "toggle_onion", label: "Toggle onion skin", combo: "O" },
    { id: "prev_frame", label: "Previous frame", combo: "ArrowLeft" },
    { id: "next_frame", label: "Next frame", combo: "ArrowRight" },
    { id: "zoom_in", label: "Zoom in", combo: "=" },
    { id: "zoom_out", label: "Zoom out", combo: "-" },
    { id: "zoom_fit", label: "Fit canvas", combo: "0" },
    { id: "delete_sel", label: "Delete selection", combo: "Delete" },
    { id: "pan_hold", label: "Hold to pan canvas", combo: "Space" },
  ];

  function isEditableTarget(el) {
    if (!el) return false;
    const tag = (el.tagName || "").toUpperCase();
    return tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT" || el.isContentEditable;
  }

  function matchCombo(ev, combo) {
    const parts = combo.split("+");
    const needMod = parts.includes("Mod");
    const needShift = parts.includes("Shift");
    const keyPart = parts[parts.length - 1];
    const hasMod = ev.ctrlKey || ev.metaKey;
    if (needMod !== hasMod) return false;
    if (needShift !== ev.shiftKey) return false;
    if (keyPart.length === 1) {
      return ev.key.toUpperCase() === keyPart.toUpperCase();
    }
    return ev.key === keyPart;
  }

  window.WeAnimateShortcuts = {
    bindings: DEFAULT_BINDINGS,
    install(handlers) {
      let spaceDown = false;
      window.addEventListener("keydown", (ev) => {
        if (isEditableTarget(ev.target)) return;
        if (ev.code === "Space" && !ev.repeat) {
          spaceDown = true;
          ev.preventDefault();
          handlers.onPanHold?.(true);
          return;
        }
        // Avoid hijacking browser tabs/reload/devtools
        const hasMod = ev.ctrlKey || ev.metaKey;
        if (hasMod && ["r", "t", "w", "n", "l"].includes(ev.key.toLowerCase())) return;

        if (ev.key === "Backspace" || ev.key === "Delete") {
          if (handlers.delete_sel?.()) ev.preventDefault();
          return;
        }
        for (const b of DEFAULT_BINDINGS) {
          if (b.id === "pan_hold" || b.id === "delete_sel") continue;
          if (matchCombo(ev, b.combo)) {
            if (typeof handlers[b.id] === "function") {
              ev.preventDefault();
              handlers[b.id]();
              return;
            }
          }
        }
      });

      window.addEventListener("keyup", (ev) => {
        if (ev.code === "Space" && spaceDown) {
          spaceDown = false;
          handlers.onPanHold?.(false);
        }
      });
    },
    renderList(container) {
      container.textContent = "";
      for (const b of DEFAULT_BINDINGS) {
        const row = document.createElement("div");
        row.className = "shortcut-row";
        const lbl = document.createElement("span");
        lbl.textContent = b.label;
        const kbd = document.createElement("span");
        kbd.className = "kbd";
        kbd.textContent = b.combo.replace("Mod", "Ctrl/⌘");
        row.appendChild(lbl);
        row.appendChild(kbd);
        container.appendChild(row);
      }
    },
  };
})();
