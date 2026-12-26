# Enoc · Integración Permanente y Gratuita con Google Drive (Apps Script)

Esta integración convierte tu **Google Drive personal gratuito (15 GB)** en la base operativa de archivos de Enoc (**carpetas/secciones, PDFs, documentos Markdown, ZIPs, imágenes y reportes de tareas 24/7**), sin caducidad de tokens cada 7 días y sin tocar tus archivos privados fuera de la carpeta `Enoc Workspace`.

## Pasos únicos de activación (3 minutos)

1. Abre [script.google.com](https://script.google.com) con tu cuenta Gmail y pulsa **Nuevo proyecto**.
2. Borra el texto inicial y **pega todo el contenido** de `cloud-worker/enoc_drive_bridge.gs`.
3. Pulsa **Configuración del proyecto** (ícono de engranaje) → **Propiedades de secuencia de comandos** → **Añadir propiedad**:
   - **Propiedad:** `ENOC_BRIDGE_TOKEN`
   - **Valor:** inventa una clave privada larga (ej. 24+ caracteres sin espacios) y guárdala.
4. Pulsa **Implementar → Nueva implementación → Tipo: Aplicación web**:
   - **Ejecutar como:** `Yo` (tu cuenta Gmail).
   - **Quién tiene acceso:** `Cualquier usuario` *(el acceso real queda bloqueado por `ENOC_BRIDGE_TOKEN` en cada petición)*.
5. Autoriza el acceso a tu propio Drive cuando Google te lo pida (si sale aviso *"Esta app no está verificada"*, pulsa **Configuración avanzada → Ir al proyecto** porque es tu propio script).
6. Copia la **URL de la aplicación web** (termina en `/exec`).
7. **Conecta la app Android:** abre **Enoc → Tareas → Drive → Configurar Drive**, pega la URL `/exec` y tu `ENOC_BRIDGE_TOKEN`, y pulsa **Conectar y crear secciones**.
8. *(Opcional, para la Opción B 24/7)*: en tu repositorio de GitHub ve a **Settings → Secrets and variables → Actions** y agrega:
   - `ENOC_DRIVE_BRIDGE_URL`: tu URL `/exec`.
   - `ENOC_DRIVE_BRIDGE_TOKEN`: la misma clave `ENOC_BRIDGE_TOKEN`.

## Secciones que Enoc crea automáticamente en tu Drive

- `Enoc Workspace/Proyectos`
- `Enoc Workspace/Biblioteca Viva`
- `Enoc Workspace/PDFs`
- `Enoc Workspace/Documentos`
- `Enoc Workspace/Imágenes`
- `Enoc Workspace/ZIPs`
- `Enoc Workspace/Tareas 24-7`
