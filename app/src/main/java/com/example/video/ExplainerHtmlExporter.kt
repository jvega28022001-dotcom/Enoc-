package com.example.video

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates a single self-contained, zero-CDN HTML5/Canvas interactive storyboard player
 * inspired by `kaomei/explainer-video` (MIT).
 *
 * - Runs 100% offline in any desktop or mobile browser (great for PC recording at 1080p+).
 * - Zero dynamic code loading inside Android; exports pure static HTML/JS text.
 * - Strict XSS hygiene: HTML-escapes markup, neutralizes `</script` inside embedded JSON,
 *   and renders all dynamic text strictly via Canvas `fillText` and DOM `textContent`.
 */
object ExplainerHtmlExporter {

    private fun outputDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, "enoc_artifacts")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun slug(raw: String): String = raw.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .take(36)
        .ifBlank { "enoc_explainer" }

    private fun escapeHtml(raw: String): String = buildString(raw.length + 16) {
        raw.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    private fun safeScriptJson(json: String): String = json
        .replace("</", "<\\/")
        .replace("<!--", "<\\!--")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

    private data class HtmlPalette(
        val bgTop: String,
        val bgBottom: String,
        val ink: String,
        val accent: String,
        val secondary: String,
        val captionBg: String,
        val captionText: String,
        val isLight: Boolean = false,
    )

    private fun paletteFor(style: StickmanStyle): HtmlPalette = when (style) {
        StickmanStyle.EXPLAINER_VOX -> HtmlPalette("#F5F1E6", "#E7DFCE", "#181818", "#FACC15", "#DC2626", "rgba(24,24,24,0.92)", "#FEF08A", true)
        StickmanStyle.EXPLAINER_KURZGESAGT -> HtmlPalette("#1A1347", "#0A0826", "#FFFFFF", "#00E5FF", "#FF6B6B", "rgba(14,12,42,0.90)", "#E0F7FF")
        StickmanStyle.EXPLAINER_3B1B -> HtmlPalette("#0B0F1A", "#06080F", "#F0F4F8", "#58C4DD", "#F4D35E", "rgba(10,14,24,0.90)", "#E3F6FC")
        StickmanStyle.EXPLAINER_FERN -> HtmlPalette("#182026", "#0E1418", "#EDF2F4", "#F59E0B", "#2DD4BF", "rgba(16,22,26,0.92)", "#F8FAFC")
        StickmanStyle.EXPLAINER_KEYNOTE -> HtmlPalette("#1C1D22", "#0B0B0E", "#F9FAFB", "#D4AF37", "#94A3B8", "rgba(15,16,20,0.88)", "#F3F4F6")
        StickmanStyle.EXPLAINER_LEMMINO -> HtmlPalette("#161618", "#09090B", "#E5E5E5", "#E0A458", "#B9382C", "rgba(12,12,14,0.92)", "#F5EFE6")
        StickmanStyle.EXPLAINER_BRANCH -> HtmlPalette("#0E2A47", "#07182B", "#EBF5FF", "#38BDF8", "#FDE047", "rgba(6,22,40,0.92)", "#E0F2FE")
        StickmanStyle.EXPLAINER_HARRIS -> HtmlPalette("#212722", "#121714", "#F2EEE3", "#EA584C", "#EAB308", "rgba(18,22,19,0.92)", "#FAF6EE")
        StickmanStyle.EXPLAINER_ABDAAL -> HtmlPalette("#FAF6F0", "#EFE7DA", "#1F2937", "#4F7A65", "#D97757", "rgba(31,41,55,0.90)", "#FAF6F0", true)
        StickmanStyle.EXPLAINER_FIRESHIP -> HtmlPalette("#13151B", "#0B0C10", "#F8FAFC", "#22C55E", "#EC4899", "rgba(12,14,20,0.92)", "#DCFCE7")
        StickmanStyle.EXPLAINER_MAGNATES -> HtmlPalette("#1B1710", "#090806", "#FDF8ED", "#D4AF37", "#F59E0B", "rgba(14,11,7,0.92)", "#FEF3C7")
        StickmanStyle.EXPLAINER_POLYMATT -> HtmlPalette("#E6ECF2", "#D4DEE8", "#172033", "#3B5BDB", "#E8590C", "rgba(23,32,51,0.90)", "#F1F5F9", true)
        StickmanStyle.EXPLAINER_COLDFUSION -> HtmlPalette("#0D1530", "#060A18", "#F0F9FF", "#14F1D9", "#A78BFA", "rgba(9,13,30,0.90)", "#CCFBF1")
        StickmanStyle.B9_WHITEBOARD, StickmanStyle.B1_MINIMAL -> HtmlPalette("#FBF8F1", "#EFE8D8", "#1E1E1E", "#D4AF37", "#94A3B8", "rgba(30,30,30,0.90)", "#F9FAFB", true)
        StickmanStyle.B3_RETRO_CRT -> HtmlPalette("#071B10", "#020A05", "#4ADE80", "#22C55E", "#86EFAC", "rgba(4,20,10,0.92)", "#BBF7D0")
        else -> HtmlPalette("#141724", "#090B12", "#F1F5F9", "#D4AF37", "#38BDF8", "rgba(12,15,24,0.90)", "#F8FAFC")
    }

    fun buildHtmlDocument(project: StickmanProject): String {
        val pal = paletteFor(project.style)
        val width = if (project.aspectRatio == VideoAspectRatio.PORTRAIT_9_16) 720 else 1280
        val height = if (project.aspectRatio == VideoAspectRatio.PORTRAIT_9_16) 1280 else 720

        val payload = JSONObject().apply {
            put("title", project.title)
            put("styleCode", project.style.code)
            put("styleLabel", project.style.labelEs)
            put("width", width)
            put("height", height)
            put("motion", project.motionPersonality.labelEs)
            put("palette", JSONObject().apply {
                put("bgTop", pal.bgTop)
                put("bgBottom", pal.bgBottom)
                put("ink", pal.ink)
                put("accent", pal.accent)
                put("secondary", pal.secondary)
                put("captionBg", pal.captionBg)
                put("captionText", pal.captionText)
                put("isLight", pal.isLight)
            })
            put("scenes", JSONArray().apply {
                project.scenes.forEachIndexed { idx, s ->
                    put(JSONObject().apply {
                        put("index", idx)
                        put("durationSec", s.durationSec.toDouble().coerceAtLeast(2.0))
                        put("headline", s.headline)
                        put("caption", s.caption.ifBlank { s.narration })
                        put("narration", s.narration)
                        put("prop", s.prop.labelEs)
                        put("cameraMove", s.cameraMove.name)
                    })
                }
            })
        }

        val safeTitle = escapeHtml(project.title)
        val safeStyleBadge = escapeHtml("${project.style.code} · ${project.style.labelEs}")
        val safeJson = safeScriptJson(payload.toString())

        return """
<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1.0">
<title>$safeTitle — Enoc Explainer</title>
<style>
  :root { color-scheme: dark; --gold: #D4AF37; --bg: #0D0E12; --card: #161820; --line: rgba(212,175,55,0.28); }
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body { font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif; background: var(--bg); color: #F5F5F4; min-height: 100vh; display: flex; flex-direction: column; align-items: center; padding: 16px; gap: 14px; }
  header { width: 100%; max-width: 1120px; display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px; }
  header h1 { font-size: 1.05rem; color: var(--gold); letter-spacing: 0.02em; }
  .badge { font-size: 0.72rem; padding: 4px 10px; border-radius: 999px; border: 1px solid var(--line); background: rgba(212,175,55,0.12); color: var(--gold); }
  .stage-wrap { width: 100%; max-width: 1120px; display: flex; justify-content: center; }
  canvas { width: 100%; max-height: 68vh; object-fit: contain; border-radius: 14px; border: 1px solid var(--line); background: #000; box-shadow: 0 18px 48px rgba(0,0,0,0.45); }
  .controls { width: 100%; max-width: 1120px; background: var(--card); border: 1px solid var(--line); border-radius: 14px; padding: 12px 14px; display: flex; flex-direction: column; gap: 10px; }
  .row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
  button, select { min-height: 40px; padding: 0 14px; border-radius: 10px; border: 1px solid var(--line); background: #222530; color: #F5F5F4; font-size: 0.84rem; cursor: pointer; }
  button.primary { background: var(--gold); color: #121212; border-color: var(--gold); font-weight: 600; }
  button.active { border-color: var(--gold); color: var(--gold); background: rgba(212,175,55,0.16); }
  input[type="range"] { flex: 1; min-width: 160px; accent-color: var(--gold); }
  .time { font-variant-numeric: tabular-nums; font-size: 0.8rem; color: #D4D4D8; min-width: 92px; text-align: right; }
  .scenes { display: flex; gap: 6px; overflow-x: auto; padding-bottom: 2px; }
  .scene-chip { min-height: 36px; padding: 0 12px; white-space: nowrap; font-size: 0.76rem; }
</style>
</head>
<body>
<header>
  <h1>$safeTitle</h1>
  <span class="badge">$safeStyleBadge · HTML5 Offline</span>
</header>
<div class="stage-wrap">
  <canvas id="stage" width="$width" height="$height"></canvas>
</div>
<div class="controls">
  <div class="row">
    <button id="playBtn" class="primary">Reproducir</button>
    <button id="prevBtn">Anterior</button>
    <button id="nextBtn">Siguiente</button>
    <button id="restartBtn">Inicio</button>
    <select id="speedSel" title="Velocidad">
      <option value="0.75">0.75x</option>
      <option value="1" selected>1x</option>
      <option value="1.25">1.25x</option>
      <option value="1.5">1.5x</option>
    </select>
    <button id="voiceBtn">Voz: Off</button>
    <button id="fsBtn">Pantalla completa</button>
  </div>
  <div class="row">
    <input id="scrub" type="range" min="0" max="1000" value="0" aria-label="Línea de tiempo">
    <span class="time" id="timeLbl">00:00 / 00:00</span>
  </div>
  <div class="scenes" id="sceneChips"></div>
</div>
<script type="application/json" id="enoc-data">$safeJson</script>
<script>
(function() {
  const data = JSON.parse(document.getElementById('enoc-data').textContent);
  const canvas = document.getElementById('stage');
  const ctx = canvas.getContext('2d');
  const playBtn = document.getElementById('playBtn');
  const prevBtn = document.getElementById('prevBtn');
  const nextBtn = document.getElementById('nextBtn');
  const restartBtn = document.getElementById('restartBtn');
  const speedSel = document.getElementById('speedSel');
  const voiceBtn = document.getElementById('voiceBtn');
  const fsBtn = document.getElementById('fsBtn');
  const scrub = document.getElementById('scrub');
  const timeLbl = document.getElementById('timeLbl');
  const chipsEl = document.getElementById('sceneChips');

  const W = data.width, H = data.height, unit = Math.min(W, H) / 720;
  const pal = data.palette;
  const scenes = data.scenes.length ? data.scenes : [{ index: 0, durationSec: 5, headline: data.title, caption: '', narration: '', prop: '', cameraMove: 'STATIC' }];
  const totalSec = scenes.reduce((a, s) => a + s.durationSec, 0);

  let playing = false, tSec = 0, lastTs = 0, speed = 1, speakEnabled = false, lastSpokenIdx = -1;

  const chipBtns = scenes.map((s, idx) => {
    const b = document.createElement('button');
    b.className = 'scene-chip';
    b.textContent = 'E' + (idx + 1) + ' · ' + s.headline.slice(0, 18);
    b.onclick = () => jumpToScene(idx);
    chipsEl.appendChild(b);
    return b;
  });

  function startOfScene(idx) {
    let acc = 0;
    for (let i = 0; i < idx; i++) acc += scenes[i].durationSec;
    return acc;
  }

  function resolve(sec) {
    let acc = 0;
    for (let i = 0; i < scenes.length; i++) {
      const end = acc + scenes[i].durationSec;
      if (sec <= end || i === scenes.length - 1) {
        return { scene: scenes[i], idx: i, localP: Math.max(0, Math.min(1, (sec - acc) / Math.max(0.1, scenes[i].durationSec))) };
      }
      acc = end;
    }
    return { scene: scenes[0], idx: 0, localP: 0 };
  }

  function fmt(sec) {
    const s = Math.max(0, Math.floor(sec));
    const m = Math.floor(s / 60), r = s % 60;
    return String(m).padStart(2, '0') + ':' + String(r).padStart(2, '0');
  }

  function easeOutCubic(x) { return 1 - Math.pow(1 - Math.max(0, Math.min(1, x)), 3); }

  function wrapText(text, maxW, maxLines) {
    const words = String(text || '').split(/\s+/).filter(Boolean);
    const lines = [];
    let cur = '';
    for (const w of words) {
      const next = cur ? cur + ' ' + w : w;
      if (ctx.measureText(next).width <= maxW) {
        cur = next;
      } else {
        if (cur) lines.push(cur);
        cur = w;
        if (lines.length >= maxLines - 1) break;
      }
    }
    if (cur && lines.length < maxLines) lines.push(cur);
    return lines;
  }

  function drawBg(code, time) {
    const grad = ctx.createLinearGradient(0, 0, 0, H);
    grad.addColorStop(0, pal.bgTop);
    grad.addColorStop(1, pal.bgBottom);
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, W, H);

    ctx.save();
    if (code === 'VOX') {
      ctx.fillStyle = 'rgba(24,24,24,0.12)';
      const st = 34 * unit;
      for (let y = st; y < H; y += st) for (let x = st; x < W; x += st) { ctx.beginPath(); ctx.arc(x, y, 2 * unit, 0, Math.PI * 2); ctx.fill(); }
      ctx.save(); ctx.translate(W * 0.5, H * 0.22); ctx.rotate(-0.045); ctx.fillStyle = 'rgba(250,204,21,0.45)'; ctx.fillRect(-W * 0.6, -24 * unit, W * 1.2, 48 * unit); ctx.restore();
    } else if (code === 'KRZ') {
      const g1 = ctx.createRadialGradient(W * 0.24, H * 0.3, 10, W * 0.24, H * 0.3, W * 0.42);
      g1.addColorStop(0, 'rgba(0,229,255,0.34)'); g1.addColorStop(1, 'transparent');
      ctx.fillStyle = g1; ctx.fillRect(0, 0, W, H);
      ctx.strokeStyle = 'rgba(255,255,255,0.22)'; ctx.lineWidth = 2 * unit;
      const r = Math.min(W, H) * 0.36;
      ctx.beginPath(); ctx.arc(W * 0.5, H * 0.48, r, 0, Math.PI * 2); ctx.stroke();
      ctx.fillStyle = pal.accent; ctx.beginPath(); ctx.arc(W * 0.5 + Math.cos(time * 0.4) * r, H * 0.48 + Math.sin(time * 0.4) * r, 13 * unit, 0, Math.PI * 2); ctx.fill();
    } else if (code === 'MTH') {
      ctx.strokeStyle = 'rgba(88,196,221,0.16)'; ctx.lineWidth = 1.2 * unit;
      const st = 56 * unit;
      for (let x = (W * 0.5) % st; x < W; x += st) { ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, H); ctx.stroke(); }
      for (let y = (H * 0.5) % st; y < H; y += st) { ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(W, y); ctx.stroke(); }
      ctx.strokeStyle = pal.secondary; ctx.lineWidth = 3.2 * unit; ctx.beginPath();
      for (let x = W * 0.08; x <= W * 0.92; x += 10 * unit) {
        const y = H * 0.5 - Math.sin(((x - W * 0.08) / (W * 0.84)) * Math.PI * 3 + time * 1.4) * 56 * unit;
        if (x === W * 0.08) ctx.moveTo(x, y); else ctx.lineTo(x, y);
      }
      ctx.stroke();
    } else if (code === 'BRC') {
      const st = 28 * unit;
      for (let x = 0, i = 0; x <= W; x += st, i++) { ctx.strokeStyle = i % 4 === 0 ? 'rgba(56,189,248,0.28)' : 'rgba(186,230,253,0.12)'; ctx.lineWidth = (i % 4 === 0 ? 1.6 : 1) * unit; ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, H); ctx.stroke(); }
      for (let y = 0, i = 0; y <= H; y += st, i++) { ctx.strokeStyle = i % 4 === 0 ? 'rgba(56,189,248,0.28)' : 'rgba(186,230,253,0.12)'; ctx.lineWidth = (i % 4 === 0 ? 1.6 : 1) * unit; ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(W, y); ctx.stroke(); }
      ctx.strokeStyle = 'rgba(235,245,255,0.4)'; ctx.lineWidth = 2 * unit; ctx.strokeRect(22 * unit, 22 * unit, W - 44 * unit, H - 44 * unit);
    } else if (code === 'MAP') {
      ctx.strokeStyle = 'rgba(242,238,227,0.18)'; ctx.lineWidth = 1.4 * unit;
      for (let k = 1; k <= 5; k++) { ctx.beginPath(); ctx.ellipse(W * (0.34 + k * 0.02), H * 0.52, W * (0.14 + k * 0.07), H * (0.10 + k * 0.05), 0, 0, Math.PI * 2); ctx.stroke(); }
      ctx.setLineDash([14 * unit, 10 * unit]); ctx.lineDashOffset = -time * 24 * unit;
      ctx.strokeStyle = pal.secondary; ctx.lineWidth = 3 * unit; ctx.beginPath();
      ctx.moveTo(W * 0.14, H * 0.68); ctx.quadraticCurveTo(W * 0.45, H * 0.30, W * 0.84, H * 0.42); ctx.stroke(); ctx.setLineDash([]);
      ctx.fillStyle = pal.accent; ctx.beginPath(); ctx.arc(W * 0.84, H * 0.42, 9 * unit, 0, Math.PI * 2); ctx.fill();
    } else if (code === 'LEM') {
      const r = Math.min(W, H) * 0.34;
      ctx.strokeStyle = 'rgba(224,164,88,0.22)'; ctx.lineWidth = 1.4 * unit;
      ctx.beginPath(); ctx.arc(W * 0.5, H * 0.48, r, 0, Math.PI * 2); ctx.stroke();
      ctx.beginPath(); ctx.arc(W * 0.5, H * 0.48, r * 0.62, 0, Math.PI * 2); ctx.stroke();
      ctx.fillStyle = pal.secondary; ctx.beginPath(); ctx.arc(W * 0.5 + Math.cos(time * 0.3) * r, H * 0.48 + Math.sin(time * 0.3) * r, 6 * unit, 0, Math.PI * 2); ctx.fill();
    } else if (code === 'CLI') {
      ctx.fillStyle = 'rgba(22,26,36,0.9)'; ctx.fillRect(0, 0, W, H * 0.08);
      ['#EF4444','#F59E0B','#22C55E'].forEach((c, i) => { ctx.fillStyle = c; ctx.beginPath(); ctx.arc((26 + i * 22) * unit, H * 0.04, 7 * unit, 0, Math.PI * 2); ctx.fill(); });
      for (let r = 0; r < 7; r++) {
        ctx.fillStyle = r % 2 === 0 ? 'rgba(34,197,94,0.18)' : 'rgba(236,72,153,0.16)';
        ctx.fillRect(W * 0.07, H * (0.16 + r * 0.08), W * (0.18 + ((r * 37) % 34) / 100), 10 * unit);
      }
    } else if (code === 'CRD') {
      const drift = Math.sin(time * 0.9) * 8 * unit;
      ctx.fillStyle = 'rgba(255,255,255,0.62)';
      ctx.beginPath(); ctx.roundRect(W * 0.06, H * 0.14 + drift, W * 0.40, H * 0.32, 22 * unit); ctx.fill();
      ctx.beginPath(); ctx.roundRect(W * 0.56, H * 0.44 - drift, W * 0.38, H * 0.32, 22 * unit); ctx.fill();
    } else if (code === 'GLD' || code === 'KEY') {
      const g = ctx.createRadialGradient(W * 0.5, H * 0.38, 10, W * 0.5, H * 0.38, Math.max(W, H) * 0.6);
      g.addColorStop(0, 'rgba(212,175,55,0.24)'); g.addColorStop(1, 'transparent');
      ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
      ctx.strokeStyle = 'rgba(212,175,55,0.38)'; ctx.lineWidth = 2 * unit; ctx.strokeRect(24 * unit, 24 * unit, W - 48 * unit, H - 48 * unit);
    } else if (code === 'NEO') {
      ctx.lineWidth = 3 * unit; ctx.strokeStyle = 'rgba(20,241,217,0.55)'; ctx.beginPath();
      for (let x = 0; x <= W; x += 14 * unit) { const y = H * 0.64 + Math.sin(x / W * Math.PI * 2.5 + time * 1.1) * 34 * unit; if (x === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y); }
      ctx.stroke();
      ctx.strokeStyle = 'rgba(167,139,250,0.48)'; ctx.beginPath();
      for (let x = 0; x <= W; x += 14 * unit) { const y = H * 0.70 + Math.cos(x / W * Math.PI * 2 - time * 0.9) * 28 * unit; if (x === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y); }
      ctx.stroke();
    } else if (code === 'PLY') {
      const sh = Math.sin(time * 0.6) * 10 * unit;
      ctx.fillStyle = 'rgba(59,91,219,0.16)'; ctx.fillRect(W * 0.62, H * 0.08 + sh, W * 0.4, H * 0.34);
      ctx.fillStyle = 'rgba(232,89,12,0.15)'; ctx.beginPath(); ctx.arc(W * 0.14, H * 0.28 - sh, Math.min(W, H) * 0.18, 0, Math.PI * 2); ctx.fill();
    } else {
      ctx.strokeStyle = 'rgba(148,163,184,0.14)'; ctx.lineWidth = 1.2 * unit;
      const st = 64 * unit;
      for (let off = -H; off < W + H; off += st) { ctx.beginPath(); ctx.moveTo(off, 0); ctx.lineTo(off + H * 0.6, H); ctx.stroke(); }
    }
    ctx.restore();
  }

  function render(time) {
    const { scene, idx, localP } = resolve(tSec);
    drawBg(data.styleCode, time);

    const enter = easeOutCubic(Math.min(1, localP / 0.24));
    const exit = localP > 0.92 ? 1 - (localP - 0.92) / 0.08 * 0.4 : 1;
    const alpha = Math.max(0, Math.min(1, enter * exit));

    // Top scene badge
    ctx.save();
    ctx.globalAlpha = 0.92;
    ctx.fillStyle = pal.accent;
    ctx.font = '700 ' + Math.round(20 * unit) + 'px system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText('ESCENA ' + (idx + 1) + ' / ' + scenes.length + (scene.prop ? '  ·  ' + scene.prop.toUpperCase() : ''), W * 0.5, H * 0.14);
    ctx.restore();

    // Headline centered with smooth ease-in-out
    ctx.save();
    ctx.globalAlpha = alpha;
    const yOff = (1 - enter) * -28 * unit;
    ctx.fillStyle = pal.ink;
    ctx.font = '800 ' + Math.round((H > W ? 48 : 54) * unit) + 'px system-ui, sans-serif';
    ctx.textAlign = 'center';
    const hLines = wrapText(scene.headline, W * 0.82, 3);
    const hLineH = (H > W ? 58 : 64) * unit;
    const hStartY = H * 0.40 - ((hLines.length - 1) * hLineH) / 2 + yOff;
    hLines.forEach((ln, i) => ctx.fillText(ln, W * 0.5, hStartY + i * hLineH));

    // Accent underline draw
    const lineW = W * 0.34 * easeOutCubic(Math.min(1, localP / 0.32));
    ctx.fillStyle = pal.accent;
    ctx.fillRect(W * 0.5 - lineW / 2, hStartY + hLines.length * hLineH - hLineH * 0.58, lineW, 6 * unit);
    ctx.restore();

    // Caption bar
    const capText = scene.caption || scene.narration || '';
    if (capText) {
      ctx.save();
      ctx.globalAlpha = easeOutCubic(Math.min(1, Math.max(0, (localP - 0.12) / 0.2))) * exit;
      ctx.font = '600 ' + Math.round((H > W ? 28 : 26) * unit) + 'px system-ui, sans-serif';
      const cLines = wrapText(capText, W * 0.78, 3);
      const lineH = 38 * unit;
      const boxH = cLines.length * lineH + 34 * unit;
      const boxW = W * 0.86;
      const boxX = (W - boxW) / 2;
      const boxY = H - boxH - 52 * unit;
      ctx.fillStyle = pal.captionBg;
      ctx.beginPath(); ctx.roundRect(boxX, boxY, boxW, boxH, 18 * unit); ctx.fill();
      ctx.strokeStyle = pal.accent; ctx.lineWidth = 2 * unit; ctx.stroke();
      ctx.fillStyle = pal.captionText; ctx.textAlign = 'center';
      cLines.forEach((ln, i) => ctx.fillText(ln, W * 0.5, boxY + 42 * unit + i * lineH));
      ctx.restore();
    }

    // Bottom progress bar
    ctx.fillStyle = 'rgba(255,255,255,0.16)';
    ctx.fillRect(0, H - 8 * unit, W, 8 * unit);
    ctx.fillStyle = pal.accent;
    ctx.fillRect(0, H - 8 * unit, W * (tSec / Math.max(0.1, totalSec)), 8 * unit);

    chipBtns.forEach((b, i) => b.classList.toggle('active', i === idx));
    scrub.value = String(Math.round((tSec / Math.max(0.1, totalSec)) * 1000));
    timeLbl.textContent = fmt(tSec) + ' / ' + fmt(totalSec);

    if (speakEnabled && playing && idx !== lastSpokenIdx && 'speechSynthesis' in window) {
      lastSpokenIdx = idx;
      window.speechSynthesis.cancel();
      const u = new SpeechSynthesisUtterance(scene.narration || scene.caption || scene.headline);
      u.lang = 'es-ES';
      u.rate = speed;
      window.speechSynthesis.speak(u);
    }
  }

  function jumpToScene(idx) {
    tSec = startOfScene(Math.max(0, Math.min(scenes.length - 1, idx)));
    lastSpokenIdx = -1;
    render(performance.now() / 1000);
  }

  function tick(ts) {
    if (!lastTs) lastTs = ts;
    const dt = Math.min(0.1, (ts - lastTs) / 1000);
    lastTs = ts;
    if (playing) {
      tSec += dt * speed;
      if (tSec >= totalSec) { tSec = totalSec; playing = false; playBtn.textContent = 'Reproducir'; }
    }
    render(ts / 1000);
    requestAnimationFrame(tick);
  }

  playBtn.onclick = () => {
    if (tSec >= totalSec) tSec = 0;
    playing = !playing;
    playBtn.textContent = playing ? 'Pausar' : 'Reproducir';
    if (!playing && 'speechSynthesis' in window) window.speechSynthesis.cancel();
    if (playing) lastSpokenIdx = -1;
  };
  prevBtn.onclick = () => jumpToScene(resolve(tSec).idx - 1);
  nextBtn.onclick = () => jumpToScene(resolve(tSec).idx + 1);
  restartBtn.onclick = () => { tSec = 0; lastSpokenIdx = -1; };
  speedSel.onchange = () => { speed = parseFloat(speedSel.value) || 1; };
  voiceBtn.onclick = () => {
    speakEnabled = !speakEnabled;
    voiceBtn.textContent = speakEnabled ? 'Voz: On' : 'Voz: Off';
    voiceBtn.classList.toggle('active', speakEnabled);
    if (!speakEnabled && 'speechSynthesis' in window) window.speechSynthesis.cancel();
  };
  fsBtn.onclick = () => { if (canvas.requestFullscreen) canvas.requestFullscreen(); };
  scrub.oninput = () => { tSec = (Number(scrub.value) / 1000) * totalSec; lastSpokenIdx = -1; };

  requestAnimationFrame(tick);
})();
</script>
</body>
</html>
        """.trimIndent()
    }

    suspend fun exportToHtmlFile(
        context: Context,
        project: StickmanProject,
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(outputDir(context), "${slug(project.title)}_explainer_$stamp.html")
            val html = buildHtmlDocument(project)
            file.writeText(html, StandardCharsets.UTF_8)
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openHtmlExternally(context: Context, file: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "text/html")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun shareHtml(context: Context, file: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir Explainer HTML5"))
        true
    }.getOrDefault(false)
}
