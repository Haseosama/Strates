"use strict";
const $ = id => document.getElementById(id), N = window.Native || null;
const el = (tag, cls, txt) => { const e = document.createElement(tag); if (cls) e.className = cls; if (txt != null) e.textContent = txt; return e; };
const btn = (cls, txt, fn) => { const b = el("button", cls, txt); b.onclick = fn; return b; };
const P = {
  fil: "M5 8h14M4 12.5h16M3 17h18", msg: "M4 5h16v11H10l-4 3.5V16H4z", social: "M12 20s-7.5-4.4-7.5-10A4.2 4.2 0 0 1 12 7.6 4.2 4.2 0 0 1 19.5 10c0 5.600-7.500 10-7.500 10z",
  mail: "M3.500 6h17v12h-17zM4 7l8 6 8-6", call: "M6 4h3l1.500 4.500-2 1.500a11 11 0 0 0 5.500 5.500l1.500-2L20 15v3a2 2 0 0 1-2 2A14 14 0 0 1 4 6a2 2 0 0 1 2-2z",
  other: "M6 12h.01M12 12h.01M18 12h.01", find: "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM16 16l4.500 4.500", gear: "M4 7h9M17 7h3M15 5v4M4 12h3M11 12h9M9 10v4M4 17h9M17 17h3M15 15v4",
  back: "M15 5l-7 7 7 7", close: "M6 6l12 12M18 6 6 18"
};
const svg = n => { const s = document.createElementNS("http://www.w3.org/2000/svg", "svg"), p = document.createElementNS("http://www.w3.org/2000/svg", "path"); s.setAttribute("viewBox", "0 0 24 24"); s.setAttribute("aria-hidden", "true"); p.setAttribute("d", P[n]); if (n === "other") s.style.strokeWidth = 3.4; s.append(p); return s; };
const TABS = [["fil", "Fil"], ["msg", "Messages"], ["social", "Réseaux"], ["mail", "E-mails"], ["call", "Appels"], ["other", "Autres"]];

// Tout ce qui vient d'un réseau social va aussi dans « Réseaux », messages privés compris.
const SOC = new Set(["com.instagram.android", "com.instagram.barcelona", "com.facebook.katana", "com.facebook.lite", "com.facebook.orca", "com.twitter.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.snapchat.android", "com.reddit.frontpage", "com.linkedin.android", "com.pinterest", "com.google.android.youtube", "tv.twitch.android.app", "xyz.blueskyweb.app", "org.joinmastodon.android", "com.bereal.ft", "com.tumblr", "com.discord"]);
let all = [], view = [], tab = "fil", person = null, query = "", demo = false, state = {};
let pos = 0, vel = 0, target = null, raf = 0, last = 0, tickAt = 0, H = 500, cardH = 300, focusY = 200;
const nodes = new Map();
let glass = true; try { glass = localStorage.getItem("cartes") !== "pleines"; } catch (e) { }
function look(v) { glass = v; try { localStorage.setItem("cartes", v ? "verre" : "pleines"); } catch (e) { } document.body.className = v ? "glass" : "plain"; }
look(glass);

/* ---------- couleur de l'heure : chaque carte prend la lumière du moment où elle est arrivée ---------- */
const SKY = [[0, .35, .085, 275], [5, .41, .1, 300], [7, .76, .1, 45], [10, .86, .065, 220], [14, .9, .075, 100], [17.5, .8, .13, 70], [20, .62, .16, 30], [22, .43, .12, 335], [24, .35, .085, 275]];
function sky(t) {
  const d = new Date(t), h = d.getHours() + d.getMinutes() / 60; let i = 0;
  while (SKY[i + 1][0] < h) i++;
  const A = SKY[i], B = SKY[i + 1], k = (h - A[0]) / (B[0] - A[0]), r = Math.PI / 180, m = (x, y) => x + (y - x) * k;
  const L = m(A[1], B[1]), a = m(A[2] * Math.cos(A[3] * r), B[2] * Math.cos(B[3] * r)), b = m(A[2] * Math.sin(A[3] * r), B[2] * Math.sin(B[3] * r));
  return { bg: `oklab(${L.toFixed(3)} ${a.toFixed(3)} ${b.toFixed(3)})`, fg: L > .6 ? "#11131c" : "#f6f7fb", mix: (l, al) => `oklab(${Math.min(L, l).toFixed(3)} ${(a * 1.25).toFixed(3)} ${(b * 1.25).toFixed(3)} / ${al})` };
}

/* ---------- dates ---------- */
const f2 = n => String(n).padStart(2, "0"), hm = t => { const d = new Date(t); return d.getHours() + ":" + f2(d.getMinutes()); };
const d0 = t => new Date(t).setHours(0, 0, 0, 0);
function dayName(t) {
  const k = Math.round((d0(Date.now()) - d0(t)) / 864e5);
  if (k === 0) return "Aujourd'hui"; if (k === 1) return "Hier";
  const d = new Date(t), s = d.toLocaleDateString("fr-FR", { weekday: "long", day: "numeric", month: "long", year: d.getFullYear() === new Date().getFullYear() ? undefined : "numeric" });
  return s[0].toUpperCase() + s.slice(1);
}
function ago(t) {
  const m = Math.round((Date.now() - t) / 6e4);
  if (m < 1) return "à l'instant"; if (m < 60) return `il y a ${m} min`; if (m < 1440) return `il y a ${Math.round(m / 60)} h`;
  const j = Math.round((d0(Date.now()) - d0(t)) / 864e5); return `il y a ${j} jour${j > 1 ? "s" : ""}`;
}
const norm = s => (s || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase().trim();
const dur = s => s < 60 ? `${s} s` : `${Math.floor(s / 60)} min${s % 60 ? " " + f2(s % 60) : ""}`;
function words(m) {
  if (m.src !== "c") return m.text;
  if (m.out) return m.dur ? `Appel passé, ${dur(m.dur)}` : "Appel passé, sans réponse";
  if (m.ctype === 3) return "Appel manqué"; if (m.ctype === 5) return "Appel refusé"; if (m.ctype === 4) return "Message vocal"; if (m.ctype === 6) return "Appel bloqué";
  return m.dur ? `Appel reçu, ${dur(m.dur)}` : "Appel reçu";
}
const meta = m => (m.out && m.src !== "c" ? "Toi, " : "") + m.app + (m.group && m.group !== m.who ? " · " + m.group : "");

/* ---------- données ---------- */
function merge(list) {
  // Un SMS arrive en double (notification + boîte SMS) : on garde la notification, qui permet de répondre ici.
  const seen = new Map();
  for (const m of list) if (m.src === "n" && m.cat === "msg") { const k = m.pkg + "|" + m.text; (seen.get(k) || seen.set(k, []).get(k)).push(m.t); }
  return list.filter(m => m.src !== "s" || !(seen.get(m.pkg + "|" + m.text) || []).some(t => Math.abs(t - m.t) < 18e4)).sort((a, b) => b.t - a.t);
}
function reload() {
  if (N) { state = JSON.parse(N.state()); if (!demo) all = merge(JSON.parse(N.load())); }
  if (demo) all = demoItems();
  refilter(true);
  if (!$("set").hidden) settings();
  if (!$("hello").hidden && state.listen) { $("hello").hidden = true; }
}
function refilter(keep) {
  const cur = keep && pos > .5 && view[Math.round(pos)] ? view[Math.round(pos)].id : null;
  const q = norm(query);
  view = all.filter(m => person ? norm(m.who) === person.key || norm(m.group) === person.key : tab === "fil" ? m.cat !== "other" : m.cat === tab || (tab === "social" && SOC.has(m.pkg)));
  if (q) view = (person ? view : all).filter(m => norm(m.who + " " + m.group + " " + m.text + " " + m.app).includes(q));
  const i = cur ? view.findIndex(m => m.id === cur) : -1;
  pos = i >= 0 ? i : 0; vel = 0; target = null;
  nodes.forEach(n => n.remove()); nodes.clear();
  rail(); empty(); head(); wake();
}

/* ---------- pile ---------- */
function avatar(m) {
  const a = el("span", "av");
  const src = m.av || m.icon;
  if (src) { const i = el("img"); i.alt = ""; i.src = src; i.onerror = () => { a.textContent = initials(m.who); }; a.append(i); }
  else a.textContent = initials(m.who);
  return a;
}
const initials = s => { const w = (s || "").replace(/[^\p{L}\p{N} ]/gu, "").trim().split(/\s+/); return /^\d/.test(w[0] || "") || !w[0] ? "#" : (w[0][0] + (w[1] ? w[1][0] : "")).toUpperCase(); };
function make(i) {
  const m = view[i], c = el("article", "card"), s = sky(m.t);
  c._s = s; if (!glass) { c.style.background = s.bg; c.style.color = s.fg; } c.style.height = cardH + "px";
  const top = el("div", "top"), nm = el("div", "nm", m.who); nm.append(el("small", "", meta(m)));
  top.append(avatar(m), nm, el("time", "hr", hm(m.t))); c.append(top);
  if (m.pic) { const p = el("img", "pic"); p.alt = ""; p.src = m.pic; p.onerror = () => p.remove(); c.append(p); }
  c.append(el("div", "body", words(m)));
  const acts = el("div", "acts");
  if (canReply(m)) acts.append(btn("", "Répondre", () => detail(m, true)));
  acts.append(btn("", m.src === "c" ? "Rappeler" : m.src === "s" ? "Écrire" : "Ouvrir", () => open(m)));
  if (!person) acts.append(btn("", "Historique", () => showPerson(m)));
  c.append(acts); c._i = i; c._m = m;
  $("cards").append(c); return c;
}
const canReply = m => !m.demo && m.src === "n" && !m.out && !!m.key && !!N && N.canReply(m.key);
function layout() {
  const r = $("stage").getBoundingClientRect(); H = r.height;
  cardH = Math.round(Math.max(190, Math.min(380, H * .5))); focusY = H - cardH - 18;
  if (focusY < 60) focusY = Math.max(8, H - cardH - 6);
  nodes.forEach(n => n.remove()); nodes.clear(); rail(); wake();
}
function draw() {
  const lo = Math.max(0, Math.floor(pos) - 1), hi = Math.min(view.length - 1, Math.ceil(pos) + 11);
  nodes.forEach((n, i) => { if (i < lo || i > hi) { n.remove(); nodes.delete(i); } });
  const gap = Math.min(82, focusY * .235), q = .8;
  for (let i = lo; i <= hi; i++) {
    let n = nodes.get(i); if (!n) nodes.set(i, n = make(i));
    const d = i - pos;
    let y, k = 1, rx = 0, o = 1;
    if (d >= 0) { y = focusY - gap * (1 - q ** d) / (1 - q); k = .955 ** d; rx = -Math.min(24, d * 3.2); o = Math.max(0, Math.min(1, 9.5 - d)); }
    else { y = focusY - d * (cardH + 60); rx = d * 14; }
    n.style.transform = `translate3d(0,${y.toFixed(1)}px,0) scale(${k.toFixed(4)}) rotateX(${rx.toFixed(2)}deg)`;
    n.style.zIndex = 200 - Math.round(d * 10); n.style.opacity = o;
    if (glass) { const al = (.58 + .38 * Math.max(0, Math.min(1, (d - 2.5) / 2.5))).toFixed(2); if (n._a !== al) { n._a = al; n.style.setProperty("--tint", n._s.mix(.43, al)); } n.classList.toggle("blur", d < 5.5); n.classList.toggle("far", d > 3.5); n.style.setProperty("--sh", (d * 22).toFixed(1) + "%"); }
    const f = Math.abs(d) < .5; if (n._f !== f) { n._f = f; n.lastChild.style.visibility = f ? "" : "hidden"; n.setAttribute("aria-hidden", !f); }
  }
  const i = Math.round(pos);
  if (i !== tickAt) { tickAt = i; if (N && (vel || drag)) N.tick(); head(); }
  $("now").hidden = pos < 6 || !!drag;
  const th = $("rail").lastChild; if (th && view.length > 1) th.style.top = railY(pos) + "px";
}
function wake() { if (!raf) { last = 0; raf = requestAnimationFrame(step); } }
function step(ts) {
  raf = 0; const dt = last ? Math.min(.05, (ts - last) / 1000) : .016; last = ts; let more = false; const max = Math.max(0, view.length - 1);
  if (!drag) {
    if (target != null) { pos += (target - pos) * (1 - Math.exp(-dt * 13)); if (Math.abs(target - pos) < .002) { pos = target; target = null; vel = 0; } else more = true; }
    else if (vel) {
      pos += vel * dt; vel *= Math.exp(-dt * 2.6); more = true;
      if (pos < 0 || pos > max || Math.abs(vel) < 1.6) target = Math.max(0, Math.min(max, Math.round(pos + vel * .18)));
    } else if (pos < 0 || pos > max || pos % 1) { target = Math.max(0, Math.min(max, Math.round(pos))); more = true; }
  }
  draw(); if (more) raf = requestAnimationFrame(step);
}
function go(i) { target = Math.max(0, Math.min(view.length - 1, i)); vel = 0; if (Math.abs(target - pos) > 25) pos = target + Math.sign(pos - target) * 12; wake(); }

/* ---------- gestes ---------- */
let drag = null;
const stage = $("stage");
stage.addEventListener("pointerdown", e => {
  if (e.target.closest("button")) { drag = null; return; }
  if (!view.length) return;
  drag = { x: e.clientX, y: e.clientY, p: pos, moved: false, axis: "", rail: !!e.target.closest("#rail"), ly: e.clientY, lt: e.timeStamp, v: 0, card: e.target.closest(".card"), live: Math.abs(vel) > 2 };
  vel = 0; target = null; stage.setPointerCapture(e.pointerId);
  if (drag.rail) scrub(e);
});
stage.addEventListener("pointermove", e => {
  if (!drag) return;
  if (drag.rail) return scrub(e);
  const dx = e.clientX - drag.x, dy = e.clientY - drag.y;
  if (!drag.axis && Math.hypot(dx, dy) > 9) { drag.axis = Math.abs(dx) > Math.abs(dy) * 1.4 ? "x" : "y"; drag.moved = true; }
  if (drag.axis !== "y") return;
  const per = 105, dt = Math.max(1, e.timeStamp - drag.lt);
  drag.v = drag.v * .6 + ((e.clientY - drag.ly) / per / dt * 1000) * .4; drag.ly = e.clientY; drag.lt = e.timeStamp;
  let p = drag.p + dy / per; const max = view.length - 1; if (p < 0) p *= .3; if (p > max) p = max + (p - max) * .3;
  pos = p; wake();
});
const up = e => {
  if (!drag) return; const g = drag; drag = null; $("bub").hidden = true;
  if (g.rail) { target = Math.round(pos); return wake(); }
  if (g.axis === "x") { const dx = e.clientX - g.x; if (Math.abs(dx) > 50 && !person && !query) { const k = TABS.findIndex(t => t[0] === tab) + (dx < 0 ? 1 : -1); if (TABS[k]) setTab(TABS[k][0]); } return wake(); }
  if (!g.moved) { if (g.card && !g.live && e.type === "pointerup") { if (Math.abs(g.card._i - pos) < .5) detail(g.card._m); else go(g.card._i); } return wake(); }
  vel = e.timeStamp - g.lt > 90 ? 0 : Math.max(-60, Math.min(60, g.v)); wake();
};
stage.addEventListener("pointerup", up); stage.addEventListener("pointercancel", up);
stage.addEventListener("wheel", e => { if (view.length) go(Math.round(target ?? pos) + Math.sign(-e.deltaY)); }, { passive: true });
document.addEventListener("keydown", e => { if (e.target.matches("input,textarea")) return; if (e.key === "ArrowDown") go(Math.round(target ?? pos) - 1); if (e.key === "ArrowUp") go(Math.round(target ?? pos) + 1); });

/* ---------- frise des jours ---------- */
const railY = p => (H - 24) - (H - 48) * p / Math.max(1, view.length - 1);
function rail() {
  const r = $("rail"); r.textContent = ""; if (view.length < 2) return;
  let prev = null, ly = 1e9;
  view.forEach((m, i) => { const d = d0(m.t); if (d !== prev) { prev = d; const y = railY(i); if (ly - y >= 7) { const t = el("i"); t.style.top = y + "px"; if (new Date(d).getDay() === 1) { t.style.width = "14px"; } r.append(t); ly = y; } } });
  r.append(el("b"));
}
function scrub(e) {
  const y = e.clientY - stage.getBoundingClientRect().top, max = view.length - 1;
  pos = Math.max(0, Math.min(max, ((H - 24) - y) / (H - 48) * max)); const m = view[Math.round(pos)], b = $("bub");
  b.hidden = false; b.textContent = dayName(m.t) + ", " + hm(m.t); b.style.top = Math.max(24, Math.min(H - 24, y)) + "px"; wake();
}

/* ---------- en-tête, filtres, vide ---------- */
function head() {
  const m = view[Math.max(0, Math.min(view.length - 1, Math.round(pos)))];
  if (glass) { const t = m ? m.t : Date.now(), g = $("glow").style; g.setProperty("--g1", sky(t).mix(.52, 1)); g.setProperty("--g2", sky(t - 108e5).mix(.5, 1)); }
  $("back").hidden = !person && !searching();
  $("day").textContent = person ? person.name : m ? dayName(m.t) : "Strates";
  $("sub").textContent = person ? `${view.length} échange${view.length > 1 ? "s" : ""}${m ? " · " + dayName(m.t).toLowerCase() : ""}` : m ? ago(m.t) + (demo ? " · exemple" : "") : "";
}
const searching = () => !$("q").hidden;
function setTab(t) { tab = t; [...$("nav").children].forEach(b => b.setAttribute("aria-pressed", b.dataset.t === t)); refilter(); }
function showPerson(m) { const n = m.group || m.who; closeSearch(); person = { key: norm(n), name: n }; $("nav").hidden = true; $("find").hidden = true; $("det").hidden = true; refilter(); const i = view.findIndex(v => v.id === m.id); if (i > 0) pos = i; layout(); }
function leave() { if (person) { person = null; $("nav").hidden = false; $("find").hidden = false; refilter(); layout(); } else closeSearch(true); }
function closeSearch(r) { $("q").hidden = true; $("q").value = query = ""; $("when").hidden = false; $("find").hidden = false; if (r) refilter(); }
function empty() {
  const v = $("void"); v.textContent = ""; v.hidden = view.length > 0; if (view.length) return;
  if (query) v.append(el("h2", "", "Aucun résultat"), el("p", "", `Rien ne contient « ${query} ».`));
  else if (!all.length) { v.append(el("h2", "", "La première carte arrive bientôt"), el("p", "", "Chaque nouvelle notification se posera ici. Pour remplir la pile tout de suite, ajoute tes SMS et tes appels."), btn("main", "Ajouter SMS et appels", () => openSettings())); }
  else if (N && !state.listen && tab !== "call") v.append(el("h2", "", "L'accès aux notifications est coupé"), el("p", "", "Sans lui, Strates ne voit que tes SMS et tes appels."), btn("main", "Donner accès aux notifications", () => N.ask("listen")), btn("sec", "Android refuse ? Voir comment faire", openSettings));
  else if (tab === "social") v.append(el("h2", "", "Pas encore de notification de réseau"), el("p", "", "Instagram, Facebook, TikTok et les autres apparaîtront ici dès leur prochaine notification. Strates ne peut pas récupérer celles d'avant l'installation, ni les publications de leur fil."), el("p", "", "Toujours vide ? Vérifie que les notifications de ces applis sont activées dans Android."));
  else v.append(el("h2", "", "Rien dans ce filtre"), el("p", "", tab === "other" ? "Les notifications d'applis hors messages, réseaux et e-mails se rangent ici, à l'écart du fil." : "Les prochaines notifications de ce type arriveront ici."));
}

/* ---------- fiche ---------- */
function open(m) { if (m.demo) return toast("C'est un exemple : rien à ouvrir."); if (N) N.open(m.key || "", m.pkg || "", m.num || "", m.src, m.url || ""); }
function title(p, txt, fn, icon) { const h = el("div", "hd"), b = btn("ib", null, fn); b.setAttribute("aria-label", "Fermer"); b.append(svg(icon || "close")); h.append(b, el("h2", "", txt)); p.append(h); }
function detail(m, focus) {
  const p = $("det"); p.textContent = ""; p.hidden = false; p.scrollTop = 0;
  title(p, m.who, () => { p.hidden = true; });
  p.append(el("p", "", `${meta(m)}, ${dayName(m.t).toLowerCase()} à ${hm(m.t)}`));
  if (m.pic) { const i = el("img", "big"); i.alt = "Image jointe"; i.src = m.pic; p.append(i); }
  p.append(el("div", "txt", words(m)));
  if (canReply(m)) {
    const f = el("div"); f.id = "rep"; const t = el("textarea"); t.rows = 1; t.placeholder = "Répondre à " + (m.group || m.who); t.setAttribute("aria-label", t.placeholder);
    f.append(t, btn("main", "Envoyer", () => {
      const s = t.value.trim(); if (!s) return t.focus();
      if (N.reply(m.key, s, m.pkg, m.app, m.group || m.who, m.group, m.av)) { p.hidden = true; toast("Réponse transmise à " + m.app); }
      else toast(`${m.app} n'accepte plus de réponse ici. Ouvre la conversation.`);
    })); p.append(f); if (focus) t.focus();
  } else if (m.src === "n" && m.cat === "msg" && !m.out && !m.demo) p.append(el("p", "", "Cette notification n'accepte pas de réponse directe : ouvre l'appli pour répondre."));
  const c = el("div", "col");
  c.append(btn(canReply(m) ? "sec" : "main", m.src === "c" ? "Rappeler" : m.src === "s" ? "Écrire un SMS" : "Ouvrir " + m.app, () => open(m)));
  if (!person) c.append(btn("sec", "Tout voir avec " + (m.group || m.who), () => showPerson(m)));
  if (m.src === "n" && !m.demo) c.append(
    btn("sec", "Retirer cette carte", () => { N.remove(m.id); p.hidden = true; reload(); }),
    btn("sec", `Ne plus afficher ${m.app}`, () => { N.hide(m.pkg, true); p.hidden = true; reload(); toast(`${m.app} est masqué. Tu peux le remettre dans les réglages.`); }));
  p.append(c);
}

/* ---------- réglages ---------- */
function openSettings() { $("set").hidden = false; settings(); $("set").scrollTop = 0; }
function settings() {
  const p = $("set"), y = p.scrollTop; p.textContent = ""; title(p, "Réglages", () => { p.hidden = true; });
  const acc = (name, sub, ok, what) => { const r = btn("row", null, () => N && N.ask(what)), s = el("span", "", name); s.append(el("small", "", sub)); r.append(s, el("em", ok ? "ok" : "", ok ? "Activé" : "Activer")); p.append(r); };
  p.append(el("h3", "", "Ce que Strates peut lire"));
  acc("Notifications", "Messages, réseaux et e-mails de toutes tes applis", state.listen, "listen");
  acc("Appels", "Journal d'appels et noms des contacts", state.calls, "calls");
  acc("SMS", "Les SMS déjà reçus et envoyés", state.sms, "sms");
  if (state.relay) { const r = btn("row", null, () => N.ask("relay")), s = el("span", "", "Instagram et Facebook"); s.append(el("small", "", "Tes publications et leurs commentaires, avec Strates Relais")); r.append(s, el("em", "", "Ouvrir")); p.append(r); }
  if (!state.listen || !state.calls || !state.sms) blocked(p);
  if (state.xiaomi) {
    p.append(el("h3", "", "Rester actif sur Xiaomi"));
    const row = (n, s, w) => { const r = btn("row", null, () => N.ask(w)), t = el("span", "", n); t.append(el("small", "", s)); r.append(t, el("em", "", "Ouvrir")); p.append(r); };
    row("Démarrage automatique", "Active Strates dans la liste, sinon HyperOS coupe l'écoute", "autostart");
    row("Batterie", "Dans Économiseur de batterie, choisis « Aucune restriction »", "info");
  }
  p.append(el("h3", "", "Aspect des cartes"));
  const v = el("div", "seg"); [[true, "Verre"], [false, "Pleines"]].forEach(([k, t]) => { const b = btn("", t, () => { look(k); layout(); head(); settings(); }); b.setAttribute("aria-pressed", glass === k); v.append(b); }); p.append(v);
  p.append(el("h3", "", "Garder l'historique"));
  const g = el("div", "seg"); [[30, "30 jours"], [90, "3 mois"], [365, "1 an"]].forEach(([n, t]) => { const b = btn("", t, () => { if (N) N.days(n); reload(); }); b.setAttribute("aria-pressed", (state.days || 90) === n); g.append(b); }); p.append(g);
  if (state.apps && state.apps.length) {
    p.append(el("h3", "", "Applis affichées"));
    state.apps.forEach(a => { const r = btn("row", null, () => { N.hide(a.pkg, !a.hidden); reload(); }); r.setAttribute("role", "switch"); r.setAttribute("aria-checked", !a.hidden); if (a.icon) { const i = el("img"); i.alt = ""; i.src = a.icon; r.append(i); } const s = el("span", "", a.app); s.append(el("small", "", `${a.n} carte${a.n > 1 ? "s" : ""}`)); r.append(s, el("i", "sw")); p.append(r); });
  }
  p.append(el("h3", "", "Confidentialité"), el("p", "", "Strates n'a pas accès à Internet. L'historique reste dans ce téléphone et disparaît si tu désinstalles l'appli."));
  const c = el("div", "col"); let armed = false;
  const w = btn("sec", "Effacer l'historique", () => { if (!armed) { armed = true; w.textContent = "Appuie encore pour tout effacer"; return; } if (N) N.clear(); reload(); toast("Historique effacé"); }); c.append(w);
  c.append(btn("sec", demo ? "Quitter l'exemple" : "Voir un exemple", () => { demo = !demo; p.hidden = true; if (!demo) all = []; reload(); if (!demo) hello(); }));
  p.append(c); p.scrollTop = y;
}
function blocked(p) {
  const n = el("div", "note"); n.append(el("p", "", "Android dit « Paramètre restreint » ? C'est normal pour une appli installée hors du Play Store. Ouvre les infos de l'appli, touche le menu ⋮ en haut à droite, puis « Autoriser les paramètres restreints »."));
  const b = btn("sec", "Infos de l'appli", () => N && N.ask("info")); b.style.marginTop = "12px"; b.style.width = "100%"; n.append(b); p.append(n);
}
function hello() {
  if (state.listen || demo) return; const p = $("hello"); p.hidden = false; p.textContent = "";
  const h = el("h2", "", "Tous tes échanges, dans une seule pile"); h.style.marginTop = "56px"; h.style.fontSize = "34px";
  const t = el("p", "", "Strates range les notifications de tes applis par ordre d'arrivée. La couleur d'une carte est celle du ciel à l'heure où elle est arrivée."); t.style.marginTop = "14px";
  p.append(h, t); const c = el("div", "col");
  c.append(btn("main", "Donner accès aux notifications", () => N && N.ask("listen")), btn("sec", "Voir un exemple d'abord", () => { demo = true; p.hidden = true; reload(); })); p.append(c); blocked(p);
  const s = el("p", "", "L'appli n'a pas accès à Internet : rien ne quitte ton téléphone."); s.style.marginTop = "16px"; p.append(s);
}
let tt; function toast(s) { const t = $("toast"); t.textContent = s; t.hidden = false; clearTimeout(tt); tt = setTimeout(() => { t.hidden = true; }, 3200); }

/* ---------- appels depuis Android ---------- */
let lt; function onData() { clearTimeout(lt); lt = setTimeout(() => { if (drag || vel) return onData(); reload(); }, 150); }
function onInsets(t, b, l, r) { const s = document.documentElement.style; s.setProperty("--it", t + "px"); s.setProperty("--ib", b + "px"); s.setProperty("--il", l + "px"); s.setProperty("--ir", r + "px"); layout(); }
function onBack() {
  if (!$("det").hidden) { $("det").hidden = true; return true; }
  if (!$("set").hidden) { $("set").hidden = true; return true; }
  if (person || searching()) { leave(); return true; }
  if (pos > .5) { go(0); return true; }
  return false;
}

/* ---------- démarrage ---------- */
TABS.forEach(([t, n]) => { const b = btn("", null, () => setTab(t)); b.dataset.t = t; b.append(svg(t), el("span", "", n)); $("nav").append(b); });
$("back").append(svg("back")); $("find").append(svg("find")); $("gear").append(svg("gear"));
$("back").onclick = leave; $("gear").onclick = openSettings; $("now").onclick = () => go(0);
$("find").onclick = () => { $("q").hidden = false; $("when").hidden = true; $("find").hidden = true; $("back").hidden = false; $("q").focus(); };
$("q").oninput = e => { query = e.target.value; refilter(); };
addEventListener("resize", layout);
if (!N) demo = true;
setTab("fil"); reload(); layout(); hello();
setInterval(() => head(), 30000);
