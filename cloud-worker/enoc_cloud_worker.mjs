/**
 * Enoc Cloud Tasks Worker (Option B — GitHub Actions Free Tier)
 * Zero external npm dependencies (uses Node.js 20+ built-in `crypto` and `fetch`).
 *
 * Hybrid Coordination with Option A (Android WorkManager):
 * - Gives Android Option A a 15-minute grace window after `scheduledAtMillis`.
 * - Skips any task currently marked `RUNNING` (updated < 10 min ago).
 * - Respects recurrence cooldowns (DAILY: 20h, WEEKLY: 6d20h) parsed from `ts=<epochMs>`.
 * - Never executes tasks marked `requiresApproval == true` or `AWAITING_APPROVAL` (Sentinel safety).
 * - Uses only environment variables / GitHub Secrets. Zero hardcoded keys.
 */

import crypto from 'node:crypto';

const DEFAULT_DATABASE_ID = 'ai-studio-android-enoc-7669bc55-0516-45fb-80b2-88c076aeeeba';
const ANDROID_GRACE_WINDOW_MS = 15 * 60 * 1000;
const STALE_RUNNING_MS = 10 * 60 * 1000;
const DAILY_COOLDOWN_MS = 20 * 60 * 60 * 1000;
const WEEKLY_COOLDOWN_MS = (6 * 24 + 20) * 60 * 60 * 1000;
const MAX_TASKS_PER_RUN = 5;

const USER_AGENT = 'EnocCloudWorker/1.0 (+https://github.com)';

function env(name) {
  const val = process.env[name];
  return typeof val === 'string' ? val.trim() : '';
}

function base64Url(input) {
  return Buffer.from(input)
    .toString('base64')
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/g, '');
}

async function getGoogleAccessToken(serviceAccount) {
  const nowSec = Math.floor(Date.now() / 1000);
  const header = base64Url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const payload = base64Url(
    JSON.stringify({
      iss: serviceAccount.client_email,
      sub: serviceAccount.client_email,
      aud: 'https://oauth2.googleapis.com/token',
      scope: 'https://www.googleapis.com/auth/datastore',
      iat: nowSec,
      exp: nowSec + 3600,
    }),
  );
  const signingInput = `${header}.${payload}`;
  const signer = crypto.createSign('RSA-SHA256');
  signer.update(signingInput);
  signer.end();
  const signature = signer
    .sign(serviceAccount.private_key)
    .toString('base64')
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/g, '');

  const res = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion: `${signingInput}.${signature}`,
    }),
    signal: AbortSignal.timeout(15_000),
  });
  if (!res.ok) {
    throw new Error(`OAuth token exchange failed: HTTP ${res.status}`);
  }
  const data = await res.json();
  return data.access_token;
}

// ---- Firestore REST Helpers ----

function parseFirestoreValue(field) {
  if (!field || typeof field !== 'object') return undefined;
  if ('stringValue' in field) return field.stringValue;
  if ('integerValue' in field) return Number(field.integerValue);
  if ('doubleValue' in field) return Number(field.doubleValue);
  if ('booleanValue' in field) return Boolean(field.booleanValue);
  if ('timestampValue' in field) return new Date(field.timestampValue).getTime();
  if ('nullValue' in field) return null;
  if ('arrayValue' in field) {
    return (field.arrayValue.values || []).map(parseFirestoreValue);
  }
  if ('mapValue' in field) {
    const out = {};
    for (const [k, v] of Object.entries(field.mapValue.fields || {})) {
      out[k] = parseFirestoreValue(v);
    }
    return out;
  }
  return undefined;
}

function docToObject(doc) {
  const out = { id: doc.name.split('/').pop() };
  for (const [k, v] of Object.entries(doc.fields || {})) {
    out[k] = parseFirestoreValue(v);
  }
  return out;
}

function fsBaseUrl(projectId, databaseId) {
  return `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(
    projectId,
  )}/databases/${encodeURIComponent(databaseId)}/documents`;
}

async function listCollection(baseUrl, token, collectionPath, pageSize = 50) {
  const url = `${baseUrl}/${collectionPath}?pageSize=${pageSize}`;
  const res = await fetch(url, {
    headers: { Authorization: `Bearer ${token}` },
    signal: AbortSignal.timeout(15_000),
  });
  if (res.status === 404) return [];
  if (!res.ok) {
    throw new Error(`Firestore list ${collectionPath} failed: HTTP ${res.status}`);
  }
  const data = await res.json();
  return (data.documents || []).map(docToObject);
}

async function getDocument(baseUrl, token, docPath) {
  const res = await fetch(`${baseUrl}/${docPath}`, {
    headers: { Authorization: `Bearer ${token}` },
    signal: AbortSignal.timeout(15_000),
  });
  if (res.status === 404) return null;
  if (!res.ok) {
    throw new Error(`Firestore get ${docPath} failed: HTTP ${res.status}`);
  }
  return docToObject(await res.json());
}

async function patchTaskFields(baseUrl, token, userId, taskId, fields) {
  const params = new URLSearchParams();
  Object.keys(fields).forEach((k) => params.append('updateMask.fieldPaths', k));
  params.append('updateMask.fieldPaths', 'updatedAt');

  const fsFields = {
    updatedAt: { timestampValue: new Date().toISOString() },
  };
  if ('status' in fields) fsFields.status = { stringValue: String(fields.status) };
  if ('progressPercent' in fields) {
    fsFields.progressPercent = {
      integerValue: String(Math.max(0, Math.min(100, Math.round(Number(fields.progressPercent))))),
    };
  }
  if ('lastResult' in fields) {
    fsFields.lastResult = { stringValue: String(fields.lastResult).slice(0, 15_000) };
  }

  const res = await fetch(
    `${baseUrl}/users/${encodeURIComponent(userId)}/tasks/${encodeURIComponent(taskId)}?${params.toString()}`,
    {
      method: 'PATCH',
      headers: {
        Authorization: `Bearer ${token}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ fields: fsFields }),
      signal: AbortSignal.timeout(15_000),
    },
  );
  if (!res.ok) {
    throw new Error(`Firestore patch task ${taskId} failed: HTTP ${res.status}`);
  }
}

async function writeAuditLog(baseUrl, token, userId, summary, status, latencyMs) {
  try {
    const res = await fetch(`${baseUrl}/users/${encodeURIComponent(userId)}/auditLogs`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${token}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        fields: {
          userId: { stringValue: userId },
          actionType: { stringValue: 'TASK_RUN' },
          summary: { stringValue: String(summary).slice(0, 400) },
          status: { stringValue: status },
          latencyMs: { integerValue: String(Math.max(0, Math.round(latencyMs))) },
          createdAt: { timestampValue: new Date().toISOString() },
        },
      }),
      signal: AbortSignal.timeout(10_000),
    });
    if (!res.ok) {
      console.warn(`Audit log write returned HTTP ${res.status}`);
    }
  } catch (err) {
    console.warn(`Audit log write skipped: ${err.message}`);
  }
}

// ---- Coordination Helpers ----

function extractLastTimestampMs(lastResult) {
  if (typeof lastResult !== 'string') return 0;
  const m = lastResult.slice(0, 260).match(/ts=(\d{10,})/);
  return m ? Number(m[1]) : 0;
}

function isWithinCooldown(recurrence, lastRunMs, nowMs) {
  if (!lastRunMs || lastRunMs <= 0) return false;
  const elapsed = nowMs - lastRunMs;
  if (recurrence === 'DAILY') return elapsed < DAILY_COOLDOWN_MS;
  if (recurrence === 'WEEKLY') return elapsed < WEEKLY_COOLDOWN_MS;
  return false;
}

function formatDateEs(ms) {
  const d = new Date(ms);
  const pad = (n) => String(n).padStart(2, '0');
  return `${pad(d.getUTCDate())}/${pad(d.getUTCMonth() + 1)}/${d.getUTCFullYear()} ${pad(
    d.getUTCHours(),
  )}:${pad(d.getUTCMinutes())} UTC`;
}

function shouldRunTask(task, nowMs, forceRun) {
  if (!task || !task.id || !task.title || !task.instruction) return false;
  if (task.requiresApproval === true) return false;
  if (task.status === 'PAUSED' || task.status === 'AWAITING_APPROVAL') return false;
  if (task.taskType === 'ONE_TIME' && task.status === 'COMPLETED') return false;

  const updatedAtMs = Number(task.updatedAt || 0);
  if (task.status === 'RUNNING' && updatedAtMs > 0 && nowMs - updatedAtMs < STALE_RUNNING_MS) {
    console.log(`Skip ${task.id}: already RUNNING (updated ${Math.round((nowMs - updatedAtMs) / 1000)}s ago).`);
    return false;
  }

  const lastRunMs = extractLastTimestampMs(task.lastResult);
  if (task.taskType !== 'ONE_TIME' && isWithinCooldown(task.recurrence, lastRunMs, nowMs)) {
    console.log(`Skip ${task.id}: recurring cooldown active (${task.recurrence}).`);
    return false;
  }

  const scheduledAt = Number(task.scheduledAtMillis || 0);
  if (!forceRun) {
    if (task.taskType === 'ONE_TIME') {
      // Give Android Option A a 15-minute head start after scheduled time.
      if (scheduledAt > 0 && nowMs < scheduledAt + ANDROID_GRACE_WINDOW_MS) {
        const minsLeft = Math.ceil((scheduledAt + ANDROID_GRACE_WINDOW_MS - nowMs) / 60_000);
        console.log(`Defer ${task.id}: waiting ${minsLeft}m for Android Option A grace window.`);
        return false;
      }
    } else if (scheduledAt > 0 && nowMs < scheduledAt + ANDROID_GRACE_WINDOW_MS && lastRunMs === 0) {
      const minsLeft = Math.ceil((scheduledAt + ANDROID_GRACE_WINDOW_MS - nowMs) / 60_000);
      console.log(`Defer recurring ${task.id}: waiting ${minsLeft}m for first Option A window.`);
      return false;
    }
  }
  return true;
}

// ---- Free Zero-Key Web & Academic Search Cascade ----

function cleanKeywords(raw) {
  const stop = new Set([
    'el', 'la', 'los', 'las', 'de', 'del', 'en', 'y', 'o', 'a', 'para', 'por', 'con', 'que', 'un', 'una',
    'sobre', 'buscar', 'busca', 'resume', 'resumen', 'investiga', 'noticias', 'actualiza', 'actualización',
    'the', 'and', 'for', 'with', 'about', 'latest', 'daily', 'weekly', 'report', 'update',
  ]);
  const tokens = raw
    .toLowerCase()
    .replace(/[^\p{L}\p{N}\s-]/gu, ' ')
    .split(/\s+/)
    .filter((w) => w.length > 2 && !stop.has(w));
  return [...new Set(tokens)].slice(0, 6).join(' ') || raw.slice(0, 80);
}

function stripTags(str) {
  return String(str || '')
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1')
    .replace(/<[^>]+>/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/\s+/g, ' ')
    .trim();
}

async function fetchJsonSafe(url, timeoutMs = 10_000) {
  const res = await fetch(url, {
    headers: { 'User-Agent': USER_AGENT, Accept: 'application/json' },
    signal: AbortSignal.timeout(timeoutMs),
  });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.json();
}

async function fetchTextSafe(url, timeoutMs = 10_000) {
  const res = await fetch(url, {
    headers: { 'User-Agent': USER_AGENT },
    signal: AbortSignal.timeout(timeoutMs),
  });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.text();
}

async function searchFreeSources(rawQuery, lang = 'es') {
  const query = cleanKeywords(rawQuery);
  const enc = encodeURIComponent(query);
  const hl = lang === 'en' ? 'en-US' : 'es-419';
  const gl = lang === 'en' ? 'US' : 'ES';

  const tasks = [
    // Google News RSS
    (async () => {
      const xml = await fetchTextSafe(
        `https://news.google.com/rss/search?q=${enc}&hl=${hl}&gl=${gl}&ceid=${gl}:${lang}`,
      );
      const items = [...xml.matchAll(/<item>([\s\S]*?)<\/item>/g)].slice(0, 3);
      return items.map((m) => {
        const block = m[1];
        const title = stripTags((block.match(/<title>([\s\S]*?)<\/title>/) || [])[1]);
        const link = stripTags((block.match(/<link>([\s\S]*?)<\/link>/) || [])[1]);
        const pub = stripTags((block.match(/<pubDate>([\s\S]*?)<\/pubDate>/) || [])[1]);
        return { engine: 'Google News RSS', title, url: link, snippet: pub };
      });
    })(),
    // Wikipedia API
    (async () => {
      const data = await fetchJsonSafe(
        `https://${lang === 'en' ? 'en' : 'es'}.wikipedia.org/w/api.php?action=query&list=search&srsearch=${enc}&srlimit=2&format=json`,
      );
      return (data?.query?.search || []).map((item) => ({
        engine: 'Wikipedia',
        title: item.title,
        url: `https://${lang === 'en' ? 'en' : 'es'}.wikipedia.org/wiki/${encodeURIComponent(
          String(item.title).replace(/\s+/g, '_'),
        )}`,
        snippet: stripTags(item.snippet),
      }));
    })(),
    // OpenAlex Academic API
    (async () => {
      const data = await fetchJsonSafe(
        `https://api.openalex.org/works?search=${enc}&per-page=2&select=title,publication_year,doi,primary_location`,
      );
      return (data?.results || []).map((w) => ({
        engine: 'OpenAlex',
        title: w.title || 'Publicación',
        url: w.doi || w?.primary_location?.landing_page_url || 'https://openalex.org',
        snippet: `Año ${w.publication_year || 's/f'}`,
      }));
    })(),
    // Hacker News Algolia
    (async () => {
      const data = await fetchJsonSafe(
        `https://hn.algolia.com/api/v1/search?query=${enc}&hitsPerPage=2`,
      );
      return (data?.hits || [])
        .filter((h) => h.title)
        .map((h) => ({
          engine: 'HN Algolia',
          title: h.title,
          url: h.url || `https://news.ycombinator.com/item?id=${h.objectID}`,
          snippet: `${h.points || 0} pts · ${h.num_comments || 0} comentarios`,
        }));
    })(),
  ];

  const settled = await Promise.allSettled(tasks);
  const hits = [];
  for (const s of settled) {
    if (s.status === 'fulfilled' && Array.isArray(s.value)) {
      hits.push(...s.value.filter((h) => h.title));
    }
  }
  return { query, hits: hits.slice(0, 8) };
}

// ---- Free AI Synthesis Cascade ----

async function callGeminiIfConfigured(systemPrompt, userPrompt) {
  const apiKey = env('GEMINI_API_KEY');
  if (!apiKey) return null;
  const models = ['gemini-2.5-flash-lite', 'gemini-2.5-flash', 'gemini-2.0-flash'];
  for (const model of models) {
    try {
      const res = await fetch(
        `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${encodeURIComponent(
          apiKey,
        )}`,
        {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            systemInstruction: { parts: [{ text: systemPrompt }] },
            contents: [{ role: 'user', parts: [{ text: userPrompt }] }],
            generationConfig: { temperature: 0.35, maxOutputTokens: 1600 },
          }),
          signal: AbortSignal.timeout(35_000),
        },
      );
      if (!res.ok) continue;
      const data = await res.json();
      const text = data?.candidates?.[0]?.content?.parts?.map((p) => p.text || '').join('').trim();
      if (text) return { text, model };
    } catch {
      // try next model
    }
  }
  return null;
}

async function callOpenAiCompat(endpoint, apiKey, model, systemPrompt, userPrompt, label) {
  if (!apiKey) return null;
  try {
    const res = await fetch(endpoint, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${apiKey}`,
        'Content-Type': 'application/json',
        'User-Agent': USER_AGENT,
      },
      body: JSON.stringify({
        model,
        messages: [
          { role: 'system', content: systemPrompt },
          { role: 'user', content: userPrompt },
        ],
        temperature: 0.35,
        max_tokens: 1400,
      }),
      signal: AbortSignal.timeout(35_000),
    });
    if (!res.ok) return null;
    const data = await res.json();
    const text = data?.choices?.[0]?.message?.content?.trim();
    return text ? { text, model: label } : null;
  } catch {
    return null;
  }
}

async function callPollinationsKeyless(systemPrompt, userPrompt) {
  try {
    const res = await fetch('https://text.pollinations.ai/openai', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'User-Agent': USER_AGENT },
      body: JSON.stringify({
        model: 'openai',
        messages: [
          { role: 'system', content: systemPrompt },
          { role: 'user', content: userPrompt },
        ],
      }),
      signal: AbortSignal.timeout(45_000),
    });
    if (!res.ok) return null;
    const data = await res.json();
    const text = data?.choices?.[0]?.message?.content?.trim();
    if (text) return { text, model: 'Pollinations (sin clave)' };
  } catch {
    // fallback below
  }
  return null;
}

function buildSearchDigestFallback(task, searchOutcome) {
  if (!searchOutcome.hits.length) {
    return `Se ejecutó la tarea **${task.title}** desde la nube, pero los motores de IA gratuitos estaban congestionados temporalmente y no se recuperaron titulares nuevos. Reintenta o agrega \`GROQ_API_KEY\` / \`GEMINI_API_KEY\` opcional en GitHub Secrets para síntesis prioritaria.`;
  }
  const bullets = searchOutcome.hits
    .map((h) => `- **[${h.engine}] ${h.title}** — ${h.snippet || 'Sin resumen'} (${h.url})`)
    .join('\n');
  return `### Hallazgos recopilados en la nube (${searchOutcome.query})\n\n${bullets}\n\n*Nota: Los proveedores IA gratuitos superaron cuota temporal; se guardaron las fuentes en vivo para revisión.*`;
}

async function synthesizeTask(task, searchOutcome, settings, memories) {
  const lang = String(settings?.preferredLanguage || 'ES').toUpperCase() === 'EN' ? 'en' : 'es';
  const webContext = searchOutcome.hits.length
    ? searchOutcome.hits
        .map((h, i) => `${i + 1}. [${h.engine}] ${h.title} | ${h.snippet} | ${h.url}`)
        .join('\n')
    : 'Sin resultados web adicionales.';
  const memContext = memories.length
    ? memories
        .filter((m) => m.active !== false && m.content)
        .slice(0, 8)
        .map((m) => `- ${m.content}`)
        .join('\n')
    : '';

  const systemPrompt = [
    lang === 'en'
      ? 'You are Enoc executing a scheduled background task in the cloud. Be clear, factual, structured, and cite provided links when relevant.'
      : 'Eres Enoc ejecutando una tarea programada en la nube (Opción B). Responde con claridad, rigor, estructura accionable y cita los enlaces proporcionados cuando corresponda.',
    settings?.responseStyle ? `Estilo preferido: ${settings.responseStyle}` : '',
    memContext ? `Memorias activas del usuario:\n${memContext}` : '',
  ]
    .filter(Boolean)
    .join('\n\n');

  const userPrompt = [
    `Título: ${task.title}`,
    `Tipo: ${task.taskType} | Prioridad: ${task.priority}`,
    `Instrucción: ${task.instruction}`,
    `Fuentes web en vivo (${searchOutcome.query}):\n${webContext}`,
  ].join('\n\n');

  return (
    (await callGeminiIfConfigured(systemPrompt, userPrompt)) ||
    (await callOpenAiCompat(
      'https://api.groq.com/openai/v1/chat/completions',
      env('GROQ_API_KEY'),
      'llama-3.3-70b-versatile',
      systemPrompt,
      userPrompt,
      'Groq Llama 3.3',
    )) ||
    (await callOpenAiCompat(
      'https://openrouter.ai/api/v1/chat/completions',
      env('OPENROUTER_API_KEY'),
      'meta-llama/llama-3.3-70b-instruct:free',
      systemPrompt,
      userPrompt,
      'OpenRouter :free',
    )) ||
    (await callPollinationsKeyless(systemPrompt, userPrompt)) || {
      text: buildSearchDigestFallback(task, searchOutcome),
      model: 'Digest Web Enoc',
    }
  );
}

async function saveReportToDriveBridge(task, markdownReport, doneAtMs) {
  const bridgeUrl = env('ENOC_DRIVE_BRIDGE_URL');
  const bridgeToken = env('ENOC_DRIVE_BRIDGE_TOKEN');
  if (!bridgeUrl || !bridgeToken || !bridgeUrl.startsWith('https://script.google.com/')) {
    return;
  }
  const slug = String(task.title || 'tarea')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '')
    .slice(0, 42) || 'tarea';
  const dateTag = new Date(doneAtMs).toISOString().slice(0, 16).replace(/[:T]/g, '-');
  const fileName = `${dateTag}_${slug}.md`;

  try {
    const res = await fetch(bridgeUrl, {
      method: 'POST',
      redirect: 'follow',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        token: bridgeToken,
        action: 'upload_file',
        section: 'Tareas 24-7',
        fileName,
        mimeType: 'text/markdown; charset=utf-8',
        textContent: `# ${task.title}\n\n${markdownReport}`,
        overwrite: false,
      }),
      signal: AbortSignal.timeout(25_000),
    });
    if (!res.ok) {
      console.warn(`Drive bridge HTTP ${res.status} for task ${task.id}`);
      return;
    }
    const data = await res.json();
    if (data?.ok) {
      console.log(`Saved report to Google Drive: Tareas 24-7/${fileName}`);
    } else {
      console.warn(`Drive bridge declined: ${data?.error || 'unknown error'}`);
    }
  } catch (err) {
    console.warn(`Drive bridge upload skipped: ${err.message}`);
  }
}

// ---- Main Entrypoint ----

async function main() {
  const saRaw = env('FIREBASE_SERVICE_ACCOUNT_JSON');
  const userId = env('ENOC_TARGET_USER_ID');
  const databaseId = env('FIREBASE_DATABASE_ID') || DEFAULT_DATABASE_ID;
  const forceRun = env('FORCE_RUN') === 'true';

  if (!saRaw || !userId) {
    console.error(
      'Missing required GitHub Secrets: FIREBASE_SERVICE_ACCOUNT_JSON and ENOC_TARGET_USER_ID.',
    );
    process.exit(1);
  }

  let serviceAccount;
  try {
    serviceAccount = JSON.parse(saRaw);
  } catch (err) {
    console.error(`Invalid JSON in FIREBASE_SERVICE_ACCOUNT_JSON: ${err.message}`);
    process.exit(1);
  }

  const token = await getGoogleAccessToken(serviceAccount);
  const baseUrl = fsBaseUrl(serviceAccount.project_id, databaseId);
  const tasks = await listCollection(baseUrl, token, `users/${encodeURIComponent(userId)}/tasks`, 50);

  const nowMs = Date.now();
  const candidates = tasks.filter((t) => shouldRunTask(t, nowMs, forceRun)).slice(0, MAX_TASKS_PER_RUN);

  if (!candidates.length) {
    console.log(`Checked ${tasks.length} tasks. No tasks due for Option B cloud failover.`);
    return;
  }

  const settings = await getDocument(
    baseUrl,
    token,
    `users/${encodeURIComponent(userId)}/profile/settings`,
  );
  const memories = await listCollection(
    baseUrl,
    token,
    `users/${encodeURIComponent(userId)}/memories`,
    20,
  );
  const lang = String(settings?.preferredLanguage || 'ES').toLowerCase() === 'en' ? 'en' : 'es';

  for (const task of candidates) {
    const startMs = Date.now();
    console.log(`Executing Option B cloud task: ${task.id} (${task.title})`);
    try {
      await patchTaskFields(baseUrl, token, userId, task.id, {
        status: 'RUNNING',
        progressPercent: 35,
      });

      const searchOutcome =
        settings?.webSearchDefault === false
          ? { query: task.title, hits: [] }
          : await searchFreeSources(`${task.title} ${task.instruction}`, lang);

      const aiResult = await synthesizeTask(task, searchOutcome, settings, memories);
      const doneAtMs = Date.now();
      const header = `> **Ejecución:** Nube · GitHub Actions (Opción B) | ${formatDateEs(
        doneAtMs,
      )} | ${aiResult.model} | ts=${doneAtMs}`;
      const finalResult = `${header}\n\n${aiResult.text.trim()}`.slice(0, 15_000);
      const finalStatus = task.taskType === 'ONE_TIME' ? 'COMPLETED' : 'PENDING';

      await patchTaskFields(baseUrl, token, userId, task.id, {
        status: finalStatus,
        progressPercent: 100,
        lastResult: finalResult,
      });

      await saveReportToDriveBridge(task, finalResult, doneAtMs);

      await writeAuditLog(
        baseUrl,
        token,
        userId,
        `Opción B (GitHub Actions): ${task.title}`,
        'COMPLETED',
        doneAtMs - startMs,
      );
      console.log(`Completed ${task.id} via ${aiResult.model} in ${doneAtMs - startMs}ms.`);
    } catch (err) {
      console.error(`Failed task ${task.id}: ${err.message}`);
      await patchTaskFields(baseUrl, token, userId, task.id, {
        status: 'PENDING',
      }).catch(() => {});
      await writeAuditLog(
        baseUrl,
        token,
        userId,
        `Error Opción B: ${task.title} — ${err.message}`,
        'ERROR',
        Date.now() - startMs,
      );
    }
  }
}

main().catch((err) => {
  console.error(`Fatal cloud worker error: ${err.message}`);
  process.exit(1);
});
