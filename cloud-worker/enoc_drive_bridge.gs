// Enoc Drive Bridge - Google Apps Script Web App (Gratis, sin caducidad de 7 dias)
// Propiedad requerida en Configuracion del proyecto -> Propiedades de secuencia de comandos:
// ENOC_BRIDGE_TOKEN = tu clave privada larga

var ROOT_FOLDER_NAME = 'Enoc Workspace';
var DEFAULT_SECTIONS = [
  'Proyectos',
  'Biblioteca Viva',
  'PDFs',
  'Documentos',
  'Imágenes',
  'ZIPs',
  'Tareas 24-7'
];
var MAX_UPLOAD_BYTES = 13 * 1024 * 1024;

function doGet() {
  return jsonOut({ ok: true, service: 'Enoc Drive Bridge', version: '1.1' });
}

function doPost(e) {
  try {
    var raw = e && e.postData && e.postData.contents ? e.postData.contents : '{}';
    var req = JSON.parse(raw);
    var expected = PropertiesService.getScriptProperties().getProperty('ENOC_BRIDGE_TOKEN') || '';
    if (!expected) {
      return jsonOut({ ok: false, error: 'Falta ENOC_BRIDGE_TOKEN en Propiedades de secuencia de comandos.' });
    }
    if (!safeEquals(String(req.token || ''), expected)) {
      return jsonOut({ ok: false, error: 'Token invalido o no autorizado.' });
    }
    var action = String(req.action || 'ping');
    if (action === 'ping') return handlePing();
    if (action === 'ensure_structure') return handleEnsureStructure();
    if (action === 'create_section') return handleCreateSection(req);
    if (action === 'list_files') return handleListFiles(req);
    if (action === 'upload_file') return handleUploadFile(req);
    if (action === 'read_file') return handleReadFile(req);
    if (action === 'move_file') return handleMoveFile(req);
    if (action === 'delete_file') return handleDeleteFile(req);
    return jsonOut({ ok: false, error: 'Accion no soportada: ' + action });
  } catch (err) {
    return jsonOut({ ok: false, error: String(err && err.message ? err.message : err) });
  }
}

function safeEquals(a, b) {
  if (a.length !== b.length) return false;
  var diff = 0;
  for (var i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

function jsonOut(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

function cleanName(raw, fallback) {
  var s = String(raw || '').replace(/[\\/:*?"<>|]/g, '_').replace(/[\r\n\t]/g, ' ').trim();
  return s ? s.slice(0, 120) : fallback;
}

function getRoot() {
  var it = DriveApp.getFoldersByName(ROOT_FOLDER_NAME);
  while (it.hasNext()) {
    var f = it.next();
    if (!f.isTrashed()) return f;
  }
  return DriveApp.createFolder(ROOT_FOLDER_NAME);
}

function getSection(root, name) {
  var safe = cleanName(name, 'Documentos');
  var it = root.getFoldersByName(safe);
  while (it.hasNext()) {
    var f = it.next();
    if (!f.isTrashed()) return f;
  }
  return root.createFolder(safe);
}

function isInsideRoot(file, rootId) {
  var seen = {};
  var queue = [];
  var parents = file.getParents();
  while (parents.hasNext()) queue.push(parents.next());
  while (queue.length > 0) {
    var cur = queue.shift();
    var id = cur.getId();
    if (id === rootId) return true;
    if (seen[id]) continue;
    seen[id] = true;
    var up = cur.getParents();
    while (up.hasNext()) queue.push(up.next());
  }
  return false;
}

function handlePing() {
  var root = getRoot();
  var sections = [];
  var sub = root.getFolders();
  while (sub.hasNext()) {
    var f = sub.next();
    if (!f.isTrashed()) sections.push(f.getName());
  }
  sections.sort();
  return jsonOut({
    ok: true,
    rootFolderName: ROOT_FOLDER_NAME,
    rootFolderId: root.getId(),
    rootFolderUrl: root.getUrl(),
    sections: sections,
    defaultSections: DEFAULT_SECTIONS
  });
}

function handleEnsureStructure() {
  var root = getRoot();
  var urls = {};
  for (var i = 0; i < DEFAULT_SECTIONS.length; i++) {
    var folder = getSection(root, DEFAULT_SECTIONS[i]);
    urls[DEFAULT_SECTIONS[i]] = folder.getUrl();
  }
  var sub = root.getFolders();
  while (sub.hasNext()) {
    var f = sub.next();
    if (!f.isTrashed()) urls[f.getName()] = f.getUrl();
  }
  return jsonOut({
    ok: true,
    rootFolderName: ROOT_FOLDER_NAME,
    rootFolderId: root.getId(),
    rootFolderUrl: root.getUrl(),
    sections: Object.keys(urls).sort(),
    folderUrls: urls
  });
}

function handleCreateSection(req) {
  var root = getRoot();
  var name = cleanName(req.sectionName, '');
  if (!name) return jsonOut({ ok: false, error: 'Nombre de seccion vacio.' });
  var folder = getSection(root, name);
  return jsonOut({ ok: true, sectionName: folder.getName(), folderId: folder.getId(), folderUrl: folder.getUrl() });
}

function handleListFiles(req) {
  var root = getRoot();
  var filter = req.section ? cleanName(req.section, '') : '';
  var limit = Math.min(Math.max(Number(req.limit || 60), 1), 100);
  var files = [];
  var sections = [];
  var sub = root.getFolders();
  while (sub.hasNext()) {
    var folder = sub.next();
    if (folder.isTrashed()) continue;
    var sec = folder.getName();
    sections.push(sec);
    if (filter && sec !== filter) continue;
    var it = folder.getFiles();
    while (it.hasNext() && files.length < limit) {
      var f = it.next();
      if (f.isTrashed()) continue;
      files.push({
        id: f.getId(), name: f.getName(), mimeType: f.getMimeType(),
        sizeBytes: f.getSize(), section: sec, url: f.getUrl(),
        updatedAtMs: f.getLastUpdated().getTime()
      });
    }
  }
  if (!filter) {
    var rootIt = root.getFiles();
    while (rootIt.hasNext() && files.length < limit) {
      var rf = rootIt.next();
      if (rf.isTrashed()) continue;
      files.push({
        id: rf.getId(), name: rf.getName(), mimeType: rf.getMimeType(),
        sizeBytes: rf.getSize(), section: 'Raíz', url: rf.getUrl(),
        updatedAtMs: rf.getLastUpdated().getTime()
      });
    }
  }
  files.sort(function(a, b) { return b.updatedAtMs - a.updatedAtMs; });
  sections.sort();
  return jsonOut({ ok: true, rootFolderUrl: root.getUrl(), sections: sections, files: files.slice(0, limit) });
}

function handleUploadFile(req) {
  var root = getRoot();
  var sec = cleanName(req.section, 'Documentos');
  var name = cleanName(req.fileName, 'archivo_enoc.txt');
  var mime = String(req.mimeType || 'text/plain; charset=utf-8');
  var folder = getSection(root, sec);
  var blob;
  if (req.base64Data) {
    var bytes = Utilities.base64Decode(String(req.base64Data));
    if (bytes.length > MAX_UPLOAD_BYTES) return jsonOut({ ok: false, error: 'Supera el limite de 13 MB.' });
    blob = Utilities.newBlob(bytes, mime, name);
  } else {
    blob = Utilities.newBlob(String(req.textContent || ''), mime, name);
  }
  if (req.overwrite) {
    var old = folder.getFilesByName(name);
    while (old.hasNext()) {
      var of = old.next();
      if (!of.isTrashed()) of.setTrashed(true);
    }
  }
  var c = folder.createFile(blob);
  return jsonOut({
    ok: true,
    file: {
      id: c.getId(), name: c.getName(), mimeType: c.getMimeType(),
      sizeBytes: c.getSize(), section: folder.getName(), url: c.getUrl(),
      updatedAtMs: c.getLastUpdated().getTime()
    }
  });
}

function handleReadFile(req) {
  var id = String(req.fileId || '').trim();
  if (!id) return jsonOut({ ok: false, error: 'fileId requerido.' });
  var root = getRoot();
  var file = DriveApp.getFileById(id);
  if (!isInsideRoot(file, root.getId())) return jsonOut({ ok: false, error: 'Archivo fuera de Enoc Workspace.' });
  var mime = file.getMimeType();
  var content = '';
  if (mime === MimeType.GOOGLE_DOCS) {
    content = DocumentApp.openById(id).getBody().getText();
  } else if (mime.indexOf('text/') === 0 || mime === 'application/json' || mime === 'application/xml' || mime === 'application/javascript') {
    content = file.getBlob().getDataAsString('UTF-8');
  } else {
    return jsonOut({
      ok: true, id: file.getId(), name: file.getName(), mimeType: mime, url: file.getUrl(),
      isBinary: true, content: 'Archivo binario (' + file.getSize() + ' bytes). Abrelo en Google Drive.'
    });
  }
  return jsonOut({
    ok: true, id: file.getId(), name: file.getName(), mimeType: mime, url: file.getUrl(),
    isBinary: false, content: content.slice(0, 30000)
  });
}

function handleMoveFile(req) {
  var id = String(req.fileId || '').trim();
  var destName = cleanName(req.targetSection, '');
  if (!id || !destName) return jsonOut({ ok: false, error: 'fileId y targetSection requeridos.' });
  var root = getRoot();
  var file = DriveApp.getFileById(id);
  if (!isInsideRoot(file, root.getId())) return jsonOut({ ok: false, error: 'Archivo fuera de Enoc Workspace.' });
  var dest = getSection(root, destName);
  file.moveTo(dest);
  return jsonOut({ ok: true, id: file.getId(), name: file.getName(), section: dest.getName(), url: file.getUrl() });
}

function handleDeleteFile(req) {
  var id = String(req.fileId || '').trim();
  if (!id) return jsonOut({ ok: false, error: 'fileId requerido.' });
  var root = getRoot();
  var file = DriveApp.getFileById(id);
  if (!isInsideRoot(file, root.getId())) return jsonOut({ ok: false, error: 'Archivo fuera de Enoc Workspace.' });
  file.setTrashed(true);
  return jsonOut({ ok: true, id: id, trashed: true });
}
