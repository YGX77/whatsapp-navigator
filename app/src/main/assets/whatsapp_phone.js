/*
 * Pocket Browser: phone layout for web.whatsapp.com (Settings › WhatsApp › Layout › Phone).
 *
 * WhatsApp only serves its two-pane desktop client. This script only changes how that client
 * is laid out: it shows one pane at a time, the chat list or the open conversation, and adds a
 * back arrow to the conversation header. It reads no messages, sends nothing anywhere, and
 * does not touch WhatsApp's data or network traffic. The only messages to the app are
 * "which pane is showing" and "back was tapped".
 *
 * WhatsApp's class names are generated and change often, so panes are found by structure:
 * #side (chat list) and #main (open conversation) and their common layout container.
 * If they cannot be found, nothing is changed. While no chat list is showing (login, loading),
 * the app keeps the scaled 600 px layout; it switches to the screen width once the script
 * reports the "list" pane.
 */
(() => {
  'use strict';
  if (window.__pocketPhone || location.hostname !== 'web.whatsapp.com') return;

  const doc = document;
  const root = doc.documentElement;
  const channel = window.PocketWhatsApp || null;
  const post = (o) => { try { if (channel) channel.postMessage(JSON.stringify(o)); } catch (e) { /* ignore */ } };

  const CSS = `
html[data-pocket-view], html[data-pocket-view] body { overflow: hidden !important; }
html[data-pocket-view] #app > div, html[data-pocket-view] #app > div > div,
html[data-pocket-view] [data-pocket-fit] {
  min-width: 0 !important; max-width: none !important;
}
html[data-pocket-view] [data-pocket-fit] {
  width: 100% !important; height: 100% !important; top: 0 !important; left: 0 !important; margin: 0 !important;
}
html[data-pocket-view] [data-pocket=cols] { display: flex !important; flex-direction: row !important; }
html[data-pocket-view] [data-pocket=cols] > * { min-width: 0 !important; }
html[data-pocket-view] [data-pocket=rail] { flex: 0 0 auto !important; }
html[data-pocket-view] [data-pocket=pane] {
  flex: 1 1 auto !important; width: auto !important; max-width: none !important;
}
html[data-pocket-view] [data-pocket-hide] { display: none !important; }
/* WhatsApp's see-through overlay layers (Archived, new chat, media preview...): full screen. */
html[data-pocket-view] [data-pocket=layer] {
  left: 0 !important; right: 0 !important; width: auto !important; max-width: none !important;
}
html[data-pocket-view] [data-pocket-region] {
  position: absolute !important; top: 0 !important; bottom: 0 !important; left: 0 !important; right: 0 !important;
  width: auto !important; max-width: none !important; min-width: 0 !important; flex: none !important;
  border-left-width: 0 !important; border-right-width: 0 !important;
}
html[data-pocket-view=list] [data-pocket-region=chat] { display: none !important; }
html[data-pocket-view=chat] [data-pocket-region=list],
html[data-pocket-view=drawer] [data-pocket-region=list] { display: none !important; }
html[data-pocket-view=chat] #main header { padding-left: 50px !important; }
#pocket-back {
  all: initial; position: fixed; z-index: 2147483000; display: none; box-sizing: border-box;
  width: 42px; height: 42px; border-radius: 50%; cursor: pointer;
  align-items: center; justify-content: center; -webkit-tap-highlight-color: transparent;
}
#pocket-back:active { background: rgba(127, 127, 127, .25); }
#pocket-back svg { width: 24px; height: 24px; fill: currentColor; }
html[data-pocket-view=chat]:not([data-pocket-modal]) #pocket-back { display: flex; }
`;

  root.setAttribute('data-pocket-phone', '');
  const style = doc.createElement('style');
  style.id = 'pocket-phone-style';
  style.textContent = CSS;
  root.appendChild(style);

  let cols = null;         // the element whose children are the side-by-side panes
  let listCol = null;      // child of cols containing #side
  let userHidChat = false; // back pressed but WhatsApp kept the chat open
  let hiddenChatKey = '';
  let view = '';           // reported: list, panel, chat, drawer ('' = not recognised)
  let backBtn = null;

  const TAGS = ['data-pocket', 'data-pocket-hide', 'data-pocket-region', 'data-pocket-fit'];

  function clearTags() {
    doc.querySelectorAll(TAGS.map((t) => '[' + t + ']').join(',')).forEach((el) => {
      TAGS.forEach((t) => el.removeAttribute(t));
    });
    cols = null;
    listCol = null;
  }

  /** Icon names in a subtree. WhatsApp names icons with <svg><title>ic-…</title> (older: data-icon). */
  function iconNames(el) {
    const names = [];
    el.querySelectorAll('svg title').forEach((t) => names.push(t.textContent || ''));
    el.querySelectorAll('[data-icon]').forEach((i) => names.push(i.getAttribute('data-icon') || ''));
    return names;
  }
  const CLOSE_RE = /(^|[-_])(close|x|back|arrow-back)($|[-_])/;
  const hasCloseIcon = (el) => iconNames(el).some((n) => CLOSE_RE.test(n));
  const hasIcons = (el) => !!el.querySelector('svg, [data-icon]');

  /** Finds the pane container: the closest ancestor of #side that also holds a pane to its right. */
  function findCols(side) {
    root.removeAttribute('data-pocket-view'); // measure WhatsApp's own layout
    let child = side;
    for (let p = side.parentElement; p && p !== doc.body; child = p, p = p.parentElement) {
      const r = child.getBoundingClientRect();
      for (const o of p.children) {
        if (o === child || o.tagName === 'STYLE' || o.tagName === 'SCRIPT') continue;
        const q = o.getBoundingClientRect();
        if (q.width > 40 && q.height > 40 && q.left >= r.right - 2) return { cols: p, list: child };
      }
    }
    return null;
  }

  function tag(side) {
    if (cols && cols.isConnected && listCol && listCol.isConnected && listCol.contains(side)) return true;
    clearTags();
    const found = findCols(side);
    if (!found) return false;
    cols = found.cols;
    listCol = found.list;
    cols.setAttribute('data-pocket', 'cols');
    for (let p = cols; p && p.id !== 'app'; p = p.parentElement) p.setAttribute('data-pocket-fit', '');
    return true;
  }

  /** The open chat's name (first text span of its header), used only to notice a different chat. */
  function chatKey(main) {
    const n = main.querySelector('header span[dir="auto"]');
    return n ? n.textContent.slice(0, 80) : '';
  }

  function setAttr(el, name, value) {
    if (value === null) { if (el.hasAttribute(name)) el.removeAttribute(name); }
    else if (el.getAttribute(name) !== value) el.setAttribute(name, value);
  }

  /** Returns [layout view for CSS, view reported to the app]. */
  function compute() {
    const side = doc.getElementById('side');
    if (!side || !tag(side)) {
      if (cols) clearTags();
      return ['', ''];
    }
    const main = doc.getElementById('main');
    if (!main) userHidChat = false;
    else if (userHidChat && chatKey(main) !== hiddenChatKey) userHidChat = false;

    const kids = Array.from(cols.children).filter((k) => k.tagName !== 'STYLE' && k.tagName !== 'SCRIPT');
    const listIdx = kids.indexOf(listCol);
    const chatCol = main ? kids.find((k) => k.contains(main)) : null;
    const chatShown = !!chatCol && !userHidChat;

    let rail = null;
    let drawer = null;          // contact info and similar panels next to the chat
    const layers = [];          // absolutely positioned overlay layers
    kids.forEach((k, i) => {
      if (k === listCol || k === chatCol) return;
      const pos = getComputedStyle(k).position;
      if (pos === 'fixed') return; // toasts and similar: leave alone
      if (i < listIdx && !rail && k.tagName === 'HEADER') { rail = k; return; }
      if (pos === 'absolute') { layers.push({ k, before: i < listIdx }); return; }
      if (i > listIdx && !drawer && hasCloseIcon(k)) drawer = k;
    });

    // Regions of overlay layers: the part that belongs to the chat list, and the part that
    // belongs to the conversation (WhatsApp lays them out like its two columns).
    let listPanelOpen = false;
    let chatPanelOpen = false;
    const regionOf = new Map();
    layers.forEach(({ k, before }) => {
      const parts = Array.from(k.children);
      parts.forEach((part, j) => {
        let region;
        if (!before) region = 'all';
        else if (parts.length === 1) region = 'list';
        else region = j === 0 ? 'list' : 'chat';
        regionOf.set(part, region);
        if (hasIcons(part)) {
          if (region === 'chat') chatPanelOpen = true;
          else if (region === 'list') listPanelOpen = true;
        }
      });
    });

    const css = chatShown ? (drawer ? 'drawer' : 'chat') : 'list';
    let report = css;
    if (css === 'list' && listPanelOpen) report = 'panel';
    if (css === 'chat' && chatPanelOpen) report = 'drawer';

    kids.forEach((k) => {
      let role = null;
      let hide = false;
      if (k === rail) { role = 'rail'; hide = css !== 'list'; }
      else if (k === listCol) { role = 'pane'; hide = css !== 'list'; }
      else if (k === chatCol) { role = 'pane'; hide = css !== 'chat' && css !== 'drawer'; }
      else if (k === drawer) { role = 'pane'; hide = css !== 'drawer'; }
      else if (layers.some((l) => l.k === k)) role = 'layer';
      else if (getComputedStyle(k).position !== 'fixed' && kids.indexOf(k) > listIdx) hide = true; // intro, closed drawers
      setAttr(k, 'data-pocket', role);
      setAttr(k, 'data-pocket-hide', hide ? '' : null);
    });
    if (drawer && css === 'drawer' && chatCol) setAttr(chatCol, 'data-pocket-hide', '');
    regionOf.forEach((region, part) => setAttr(part, 'data-pocket-region', region));
    return [css, report];
  }

  function ensureBackButton() {
    if (backBtn && backBtn.isConnected) return backBtn;
    backBtn = doc.createElement('div');
    backBtn.id = 'pocket-back';
    backBtn.setAttribute('role', 'button');
    backBtn.setAttribute('aria-label', 'Back to chats');
    backBtn.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/></svg>';
    backBtn.addEventListener('click', (e) => { e.preventDefault(); e.stopPropagation(); requestBack(); }, true);
    root.appendChild(backBtn);
    return backBtn;
  }

  function placeBackButton() {
    const header = doc.querySelector('#main header');
    if (!header) return;
    const btn = ensureBackButton();
    const r = header.getBoundingClientRect();
    btn.style.top = Math.round(r.top + (r.height - 42) / 2) + 'px';
    btn.style.left = Math.round(r.left + 4) + 'px';
    const icon = header.querySelector('svg') || header;
    btn.style.color = getComputedStyle(icon).color || getComputedStyle(header).color;
  }

  let scheduled = false;
  function sync() {
    scheduled = false;
    const [css, report] = compute();
    setAttr(root, 'data-pocket-view', css || null);
    // The back arrow only shows on a plain conversation (not under dialogs or panels).
    setAttr(root, 'data-pocket-modal', report !== 'chat' || doc.querySelector('[role="dialog"]') ? '' : null);
    if (report !== view) {
      view = report;
      post({ k: 'view', v: report || 'none' });
    }
    if (css === 'chat') placeBackButton();
  }
  function schedule() {
    if (scheduled) return;
    scheduled = true;
    setTimeout(sync, 60);
  }

  /** Asks the app to send a real Escape key (WhatsApp closes the chat or panel on Escape). */
  function requestBack() {
    if (channel) post({ k: 'back' });
    else {
      const t = doc.activeElement || doc.body;
      t.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', code: 'Escape', keyCode: 27, which: 27, bubbles: true }));
      const from = view;
      setTimeout(() => afterBack(from), 350);
    }
  }

  /**
   * Called after Escape with the view that was showing when back was pressed. If back was
   * pressed on a plain conversation and WhatsApp kept it open, the chat list is shown anyway.
   */
  function afterBack(from) {
    const main = doc.getElementById('main');
    if (from === 'chat' && view === 'chat' && main) {
      userHidChat = true;
      hiddenChatKey = chatKey(main);
    }
    sync();
  }

  // Tapping the hidden chat again in a list shows it again.
  doc.addEventListener('click', (e) => {
    if (!userHidChat || !hiddenChatKey || !(e.target instanceof Element)) return;
    const row = e.target.closest('[role="row"],[role="listitem"]');
    if (row && (row.textContent || '').includes(hiddenChatKey)) {
      userHidChat = false;
      setTimeout(schedule, 0);
    }
  }, true);

  new MutationObserver(schedule).observe(root, { childList: true, subtree: true });
  window.addEventListener('resize', schedule);
  schedule();

  window.__pocketPhone = { back: requestBack, afterBack, view: () => view || 'none', sync };
})();
