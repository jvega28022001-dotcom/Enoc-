# Enoc · Ejecución Híbrida 24/7 (Opción A + Opción B)

Enoc ahora coordina dos ejecutores automáticos sin duplicar respuestas:

- **Opción A (Teléfono · WorkManager)**: Se activa sola **cuando el teléfono tiene internet aunque la app esté cerrada**. Tiene prioridad.
- **Opción B (Nube · GitHub Actions Gratis)**: Revisa tus tareas cada ~30 minutos y espera **15 minutos de gracia** para dejar actuar primero al teléfono. Si tu teléfono estaba apagado o sin conexión, la nube ejecuta la tarea, guarda el resultado en Firestore y registra la auditoría Sentinel.

## Activación única de la Opción B (GitHub Actions)

1. Sube este proyecto a un repositorio **privado** de GitHub (el plan gratuito incluye 2,000 min/mes; este worker usa ~720 min/mes).
2. En **Firebase Console → Configuración del proyecto → Cuentas de servicio**, pulsa **Generar nueva clave privada** y copia todo el contenido JSON.
3. En tu repositorio de GitHub ve a **Settings → Secrets and variables → Actions → New repository secret** y crea:
   - `FIREBASE_SERVICE_ACCOUNT_JSON` *(obligatorio)*: el JSON completo de la cuenta de servicio de Firebase.
   - `ENOC_TARGET_USER_ID` *(obligatorio)*: tu UID de usuario (puedes copiarlo con un toque desde **Tareas → Ejecución Híbrida** dentro de Enoc).
4. **Opcionales** (si deseas síntesis prioritaria cuando Pollinations esté saturado):
   - `GEMINI_API_KEY`
   - `GROQ_API_KEY`
   - `OPENROUTER_API_KEY`
5. Abre la pestaña **Actions** en GitHub y habilita los workflows. Puedes probarlo al instante con **Run workflow**.

> **Seguridad Sentinel:** Ninguna tarea marcada con `Requerir aprobación Sentinel` se ejecuta automáticamente ni en Android ni en la nube; siempre espera tu aprobación manual.
