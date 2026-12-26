/**
 * Enoc · Puente Permanente de Google Drive (Apps Script Web App — Gratis, sin caducidad de 7 días)
 *
 * INSTALACIÓN (3 minutos):
 * 1. Ve a https://script.google.com y pulsa "Nuevo proyecto".
 * 2. Borra el código que aparece y pega TODO este archivo.
 * 3. Pulsa el ícono de engranaje (Configuración del proyecto) → Propiedades de secuencia de comandos
 *    → Añadir propiedad:
 *      - Propiedad: ENOC_BRIDGE_TOKEN
 *      - Valor: una clave larga y privada tuya (ej. 24+ caracteres aleatorios)
 * 4. Pulsa Implementar → Nueva implementación → Tipo: "Aplicación web":
 *      - Ejecutar como: "Yo" (tu correo Gmail)
 *      - Quién tiene acceso: "Cualquier usuario" (protegido por ENOC_BRIDGE_TOKEN en cada llamada)
 * 5. Autoriza los permisos de Drive (solo para tu propio proyecto), copia la URL `/exec`
 *    y pégala junto con tu ENOC_BRIDGE_TOKEN en Enoc → Tareas → Drive
 *    (y opcionalmente en GitHub Secrets como ENOC_DRIVE_BRIDGE_URL y ENOC_DRIVE_BRIDGE_TOKEN).
 *
 * SEGURIDAD:
 * - Todas las operaciones están estrictamente confinadas dentro de la carpeta raíz "Enoc Workspace".
 * - Nunca accede, lee ni elimina otros archivos fuera de "Enoc Workspace".
 * - Los archivos "eliminados" se envían a la papelera de Drive (recuperables).
 */

const ROOT_FOLDER_NAME = 'Enoc Workspace';
const DEFAULT_SECTIONS = [
  'Proyectos',
  'Biblioteca Viva',
  'PDFs',
  'Documentos',
  'Imágenes',
  'ZIPs',
  'Tareas 24-7',
];
const MAX_UPLOAD_BYTES = 13 * 1024 * 1024; // ~13 MB binary safe ceiling

function doGet() {
  return jsonResponse({
    ok: true,
    service: 'Enoc Drive Bridge',
    version: '1.0',
    message: 'Endpoint activo. Usa POST JSON autenticado con ENOC_BRIDGE_TOKEN.',
  });
}

function doPost(e) {
  try {
    const raw = e && e.postData && e.postData.contents ? e.postData.contents : '{}';
    const req = JSON.parse(raw);

    const expectedToken = PropertiesService.getScriptProperties().getProperty('ENOC_BRIDGE_TOKEN') || '';
    if (!expectedToken) {
      return jsonResponse({
        ok: false,
        error: 'Falta configurar ENOC_BRIDGE_TOKEN en Propiedades de secuencia de comandos.',
      });
    }
    if (!constantTimeEquals(String(req.token || ''), expectedToken)) {
      return jsonResponse({ ok: false, error: 'Token inválido o no autorizado.' });
    }

    const action = String(req.action || 'ping');
    switch (action) {
      case 'ping':
        return handlePing();
      case 'ensure_structure':
        return handleEnsureStructure();
      case 'create_section':
        return handleCreateSection(req);
      case 'list_files':
        return handleListFiles(req);
      case 'upload_file':
        return handleUploadFile(req);
      case 'read_file':
        return handleReadFile(req);
      case 'move_file':
        return handleMoveFile(req);
      case 'delete_file':
        return handleDeleteFile(req);
      default:
        return jsonResponse({ ok: false, error: 'Acción no soportada: ' + action });
    }
  } catch (err) {
    return jsonResponse({ ok: false, error: String(err && err.message ? err.message : err) });
  }
}

function constantTimeEquals(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  }
  return diff === 0;
}

function jsonResponse(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

function sanitizeName(raw, fallback) {
  const clean = String(raw || '')
    .replace(/[\\/:*?"<>|\u0000-\u001F]/g, '_')
    .trim()
    .slice(0, 120);
  return clean || fallback;
}

function getOrCreateRootFolder() {
  const it = DriveApp.getFoldersByName(ROOT_FOLDER_NAME);
  while (it.hasNext()) {
    const f = it.next();
    if (!f.isTrashed()) return f;
  }
  return DriveApp.createFolder(ROOT_FOLDER_NAME);
}

function getOrCreateSectionFolder(root, sectionName) {
  const safeSection = sanitizeName(sectionName, 'Documentos');
  const it = root.getFoldersByName(safeSection);
  while (it.hasNext()) {
    const f = it.next();
    if (!f.isTrashed()) return f;
  }
  return root.createFolder(safeSection);
}

function ensureAllSections(root) {
  const sections = {};
  DEFAULT_SECTIONS.forEach(function (name) {
    const f = getOrCreateSectionFolder(root, name);
    sections[name] = f.getUrl();
  });
  const sub = root.getFolders();
  while (sub.hasNext()) {
    const f = sub.next();
    if (!f.isTrashed()) sections[f.getName()] = f.getUrl();
  }
  return sections;
}

function assertFileInsideRoot(file, rootId) {
  const visited = {};
  const queue = [];
  const parents = file.getParents();
  while (parents.hasNext()) queue.push(parents.next());

  while (queue.length > 0) {
    const cur = queue.shift();
    const id = cur.getId();
    if (id === rootId) return true;
    if (visited[id]) continue;
    visited[id] = true;
    const up = cur.getParents();
    while (up.hasNext()) queue.push(up.next());
  }
  return false;
}

function handlePing() {
  const root = getOrCreateRootFolder();
  const sections = [];
  const sub = root.getFolders();
  while (sub.hasNext()) {
    const f = sub.next();
    if (!f.isTrashed()) sections.push(f.getName());
  }
  sections.sort();
  return jsonResponse({
    ok: true,
    rootFolderName: ROOT_FOLDER_NAME,
    rootFolderId: root.getId(),
    rootFolderUrl: root.getUrl(),
    sections: sections,
    defaultSections: DEFAULT_SECTIONS,
  });
}

function handleEnsureStructure() {
  const root = getOrCreateRootFolder();
  const sectionMap = ensureAllSections(root);
  return jsonResponse({
    ok: true,
    rootFolderName: ROOT_FOLDER_NAME,
    rootFolderId: root.getId(),
    rootFolderUrl: root.getUrl(),
    sections: Object.keys(sectionMap).sort(),
    folderUrls: sectionMap,
  });
}

function handleCreateSection(req) {
  const root = getOrCreateRootFolder();
  const sectionName = sanitizeName(req.sectionName, '');
  if (!sectionName) return jsonResponse({ ok: false, error: 'Nombre de sección vacío.' });
  const folder = getOrCreateSectionFolder(root, sectionName);
  return jsonResponse({
    ok: true,
    sectionName: folder.getName(),
    folderId: folder.getId(),
    folderUrl: folder.getUrl(),
  });
}

function handleListFiles(req) {
  const root = getOrCreateRootFolder();
  const filterSection = req.section ? sanitizeName(req.section, '') : '';
  const limit = Math.min(Math.max(Number(req.limit || 60), 1), 100);
  const files = [];
  const sections = [];

  const subFolders = root.getFolders();
  while (subFolders.hasNext()) {
    const folder = subFolders.next();
    if (folder.isTrashed()) continue;
    const secName = folder.getName();
    sections.push(secName);
    if (filterSection && secName !== filterSection) continue;

    const it = folder.getFiles();
    while (it.hasNext() && files.length < limit) {
      const f = it.next();
      if (f.isTrashed()) continue;
      files.push({
        id: f.getId(),
        name: f.getName(),
        mimeType: f.getMimeType(),
        sizeBytes: f.getSize(),
        section: secName,
        url: f.getUrl(),
        updatedAtMs: f.getLastUpdated().getTime(),
      });
    }
  }

  if (!filterSection) {
    const rootIt = root.getFiles();
    while (rootIt.hasNext() && files.length < limit) {
      const f = rootIt.next();
      if (f.isTrashed()) continue;
      files.push({
        id: f.getId(),
        name: f.getName(),
        mimeType: f.getMimeType(),
        sizeBytes: f.getSize(),
        section: 'Raíz',
        url: f.getUrl(),
        updatedAtMs: f.getLastUpdated().getTime(),
      });
    }
  }

  files.sort(function (a, b) {
    return b.updatedAtMs - a.updatedAtMs;
  });
  sections.sort();

  return jsonResponse({
    ok: true,
    rootFolderUrl: root.getUrl(),
    sections: sections,
    files: files.slice(0, limit),
  });
}

function handleUploadFile(req) {
  const root = getOrCreateRootFolder();
  const sectionName = sanitizeName(req.section, 'Documentos');
  const fileName = sanitizeName(req.fileName, 'archivo_enoc.txt');
  const mimeType = String(req.mimeType || 'text/plain; charset=utf-8');
  const overwrite = Boolean(req.overwrite);
  const folder = getOrCreateSectionFolder(root, sectionName);

  let blob;
  if (req.base64Data) {
    const bytes = Utilities.base64Decode(String(req.base64Data));
    if (bytes.length > MAX_UPLOAD_BYTES) {
      return jsonResponse({ ok: false, error: 'El archivo supera el límite seguro de 13 MB.' });
    }
    blob = Utilities.newBlob(bytes, mimeType, fileName);
  } else {
    const text = String(req.textContent || '');
    blob = Utilities.newBlob(text, mimeType, fileName);
  }

  if (overwrite) {
    const existing = folder.getFilesByName(fileName);
    while (existing.hasNext()) {
      const old = existing.next();
      if (!old.isTrashed()) old.setTrashed(true);
    }
  }

  const created = folder.createFile(blob);
  return jsonResponse({
    ok: true,
    file: {
      id: created.getId(),
      name: created.getName(),
      mimeType: created.getMimeType(),
      sizeBytes: created.getSize(),
      section: folder.getName(),
      url: created.getUrl(),
      updatedAtMs: created.getLastUpdated().getTime(),
    },
  });
}

function handleReadFile(req) {
  const fileId = String(req.fileId || '').trim();
  if (!fileId) return jsonResponse({ ok: false, error: 'fileId requerido.' });
  const root = getOrCreateRootFolder();
  const file = DriveApp.getFileById(fileId);
  if (!assertFileInsideRoot(file, root.getId())) {
    return jsonResponse({ ok: false, error: 'Archivo fuera de Enoc Workspace.' });
  }
  const mime = file.getMimeType();
  let content = '';
  if (mime === MimeType.GOOGLE_DOCS) {
    content = DocumentApp.openById(fileId).getBody().getText();
  } else if (
    mime.indexOf('text/') === 0 ||
    mime === 'application/json' ||
    mime === 'application/xml' ||
    mime === 'application/javascript'
  ) {
    content = file.getBlob().getDataAsString('UTF-8');
  } else {
    return jsonResponse({
      ok: true,
      id: file.getId(),
      name: file.getName(),
      mimeType: mime,
      url: file.getUrl(),
      isBinary: true,
      content: 'Archivo binario (' + file.getSize() + ' bytes). Ábrelo directamente en Google Drive.',
    });
  }
  return jsonResponse({
    ok: true,
    id: file.getId(),
    name: file.getName(),
    mimeType: mime,
    url: file.getUrl(),
    isBinary: false,
    content: content.slice(0, 30000),
  });
}

function handleMoveFile(req) {
  const fileId = String(req.fileId || '').trim();
  const targetSection = sanitizeName(req.targetSection, '');
  if (!fileId || !targetSection) {
    return jsonResponse({ ok: false, error: 'fileId y targetSection requeridos.' });
  }
  const root = getOrCreateRootFolder();
  const file = DriveApp.getFileById(fileId);
  if (!assertFileInsideRoot(file, root.getId())) {
    return jsonResponse({ ok: false, error: 'Archivo fuera de Enoc Workspace.' });
  }
  const dest = getOrCreateSectionFolder(root, targetSection);
  file.moveTo(dest);
  return jsonResponse({
    ok: true,
    id: file.getId(),
    name: file.getName(),
    section: dest.getName(),
    url: file.getUrl(),
  });
}

function handleDeleteFile(req) {
  const fileId = String(req.fileId || '').trim();
  if (!fileId) return jsonResponse({ ok: false, error: 'fileId requerido.' });
  const root = getOrCreateRootFolder();
  const file = DriveApp.getFileById(fileId);
  if (!assertFileInsideRoot(file, root.getId())) {
    return jsonResponse({ ok: false, error: 'Archivo fuera de Enoc Workspace.' });
  }
  file.setTrashed(true);
  return jsonResponse({ ok: true, id: fileId, trashed: true });
}
