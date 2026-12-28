package com.example.data

enum class SkillSource(val labelEs: String) {
    BUNDLED_ES("Enoc · Offline"),
    COMMUNITY_MUSE("Muse Hub · MIT"),
    CUSTOM("Propia"),
}

data class EnocSkill(
    val id: String,
    val trigger: String,
    val name: String,
    val category: String,
    val description: String,
    val markdownBody: String,
    val source: SkillSource,
    val attribution: String,
    val remotePath: String = "",
    val active: Boolean = true,
    val installedAtMillis: Long = System.currentTimeMillis(),
)

data class RemoteSkillEntry(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val rawUrl: String,
    val repoPath: String,
    val sourceCollection: String,
)

data class SkillsHubState(
    val installedSkills: List<EnocSkill> = emptyList(),
    val remoteCatalog: List<RemoteSkillEntry> = emptyList(),
    val isLoadingCatalog: Boolean = false,
    val installingSkillId: String? = null,
    val catalogLastUpdatedMs: Long = 0L,
    val catalogSourceSummary: String = "",
    val catalogError: String? = null,
)

/**
 * Curated offline-first Spanish playbooks (SKILL.md format, strictly plain-text guidelines —
 * zero executable scripts or dynamic code loading).
 */
object BundledEnocSkills {
    val DEFAULT_STARTER_IDS = setOf("enoc_dossier", "enoc_factcheck", "enoc_feynman", "enoc_decision")

    val all: List<EnocSkill> = listOf(
        // ---- Investigación & Verificación ----
        EnocSkill(
            id = "enoc_dossier",
            trigger = "/dossier",
            name = "Dossier de Investigación",
            category = "Investigación",
            description = "Estructura una investigación profunda con resumen ejecutivo, evidencia, líneas de tiempo y fuentes.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                ---
                name: Dossier de Investigación
                category: Investigación
                ---
                # Dossier de Investigación
                ## Objetivo
                Convertir cualquier tema complejo en un informe riguroso, claro y verificable.
                ## Proceso
                1. Define el alcance y las preguntas clave en 2-3 líneas.
                2. Separa hechos verificados, contexto histórico y puntos en debate.
                3. Contrasta al menos dos perspectivas cuando existan controversias.
                4. Señala explícitamente vacíos de información o datos pendientes de confirmar.
                ## Formato de salida
                - **Resumen ejecutivo** (4-5 viñetas).
                - **Hallazgos principales** agrupados por subtema.
                - **Tabla comparativa o cronología** si aplica.
                - **Conclusiones y próximos pasos**.
                - **Fuentes y nivel de confianza**.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_factcheck",
            trigger = "/factcheck",
            name = "Verificador de Hechos",
            category = "Investigación",
            description = "Audita afirmaciones separando hechos confirmados, verdades a medias, sesgos y afirmaciones sin respaldo.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                ---
                name: Verificador de Hechos
                category: Investigación
                ---
                # Verificador de Hechos
                ## Proceso
                1. Desglosa el texto en afirmaciones concretas verificables.
                2. Evalúa cada una con estado: **Confirmado**, **Parcial**, **No verificado** o **Falso/Engañoso**.
                3. Detecta falacias, lenguaje emocional, saltos lógicos o contexto omitido.
                4. Propón fuentes o datos exactos necesarios para confirmar lo dudoso.
                ## Formato
                Tabla con columnas: `Afirmación | Evaluación | Evidencia / Matiz | Qué falta verificar`.
                Cierra con un veredicto global breve y neutral.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_cronologia",
            trigger = "/cronologia",
            name = "Línea de Tiempo",
            category = "Investigación",
            description = "Organiza hechos, casos o procesos históricos en una secuencia cronológica clara con hitos y consecuencias.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Línea de Tiempo
                1. Identifica fechas exactas o rangos temporales (marca "fecha aprox." cuando no sea exacta).
                2. Ordena los eventos de más antiguo a más reciente.
                3. Para cada hito indica: **Fecha**, **Evento**, **Actores clave** e **Impacto**.
                4. Añade un cierre de 3 líneas sobre patrones causa → efecto.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_contraargumento",
            trigger = "/contraargumento",
            name = "Abogado del Diablo",
            category = "Investigación",
            description = "Somete una idea o tesis a sus objeciones más sólidas y sugiere cómo fortalecerla.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Abogado del Diablo
                1. Resume primero la tesis del usuario de forma justa y fuerte.
                2. Presenta las 4-5 objeciones más rigurosas (evidencia, supuestos ocultos, riesgos, alternativas).
                3. Evalúa la gravedad de cada objeción (Alta / Media / Baja).
                4. Propón respuestas concretas o mejoras para blindar la propuesta.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_bibliografia",
            trigger = "/bibliografia",
            name = "Guía de Fuentes y Citas",
            category = "Investigación",
            description = "Formatea referencias en APA 7, MLA o Chicago y evalúa la solidez de cada fuente.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Guía de Fuentes y Citas
                1. Nunca inventes autores, años, DOI ni enlaces. Si falta un dato, indica `[dato faltante]`.
                2. Clasifica cada fuente: primaria, académica revisada por pares, oficial, periodística o divulgativa.
                3. Formatea en **APA 7** por defecto (o el estilo solicitado).
                4. Señala qué fuentes son más sólidas y cuáles conviene complementar.
            """.trimIndent(),
        ),

        // ---- Redacción & Editorial ----
        EnocSkill(
            id = "enoc_articulo",
            trigger = "/articulo",
            name = "Redactor Editorial",
            category = "Redacción",
            description = "Escribe artículos claros, atractivos y bien estructurados listos para blog, boletín o publicación.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Redactor Editorial
                1. Propón un título claro y 1 subtítulo con gancho sobrio (sin clickbait).
                2. Abre con un párrafo que plantee por qué importa el tema.
                3. Desarrolla 3-5 secciones con subtítulos escaneables, ejemplos concretos y frases directas.
                4. Evita relleno, repeticiones y muletillas vacías.
                5. Cierra con una conclusión memorable o llamada a la reflexión/acción.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_correo_pro",
            trigger = "/correo-pro",
            name = "Correo Ejecutivo",
            category = "Redacción",
            description = "Redacta correos profesionales breves, diplomáticos y orientados a respuesta rápida.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Correo Ejecutivo
                Entrega siempre:
                - **Asunto** (máx. 8 palabras, específico).
                - **Versión Principal** (corta, cortés, con petición y fecha/acción clara).
                - **Versión Breve** (2-3 líneas para seguimiento rápido).
                Mantén tono profesional, cercano y sin excesiva formalidad rígida.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_guion",
            trigger = "/guion",
            name = "Guionista Audiovisual",
            category = "Redacción",
            description = "Crea guiones para video corto, podcast o presentación con gancho, ritmo y notas visuales.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Guionista Audiovisual
                Estructura el guion en bloques con tiempo estimado:
                - **Gancho (0-5s)**: frase o pregunta directa que detiene la atención.
                - **Desarrollo**: 3 ideas claras en lenguaje hablado natural.
                - **Apoyos visuales**: `[B-roll / gráfico / texto en pantalla]` sugeridos.
                - **Cierre**: conclusión breve y siguiente paso claro.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_reescribir",
            trigger = "/reescribir",
            name = "Editor de Estilo",
            category = "Redacción",
            description = "Pule cualquier borrador mejorando claridad, fluidez, concisión y voz sin perder el significado.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Editor de Estilo
                1. Entrega primero la **versión pulida** lista para usar.
                2. Si cambia el tono, ofrece una alternativa breve (más formal o más cercana).
                3. Añade al final **Cambios clave** (3-4 viñetas) explicando qué se simplificó o corrigió.
                Conserva intactos nombres, cifras y hechos originales.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_traducir_pro",
            trigger = "/traducir-pro",
            name = "Traducción Natural",
            category = "Redacción",
            description = "Traduce respetando matices culturales, modismos y tono editorial en lugar de calcos literales.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Traducción Natural
                1. Entrega la **traducción idiomática** que suene escrita originalmente en el idioma destino.
                2. Preserva el registro (técnico, comercial, literario o cotidiano).
                3. Añade **Notas de matiz** únicamente para términos ambiguos o intraducibles.
            """.trimIndent(),
        ),

        // ---- Análisis & Decisión ----
        EnocSkill(
            id = "enoc_decision",
            trigger = "/decision",
            name = "Matriz de Decisión",
            category = "Análisis",
            description = "Compara alternativas con criterios ponderados, costos ocultos y recomendación accionable.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                ---
                name: Matriz de Decisión
                category: Análisis
                ---
                # Matriz de Decisión
                1. Lista las opciones evaluadas (mínimo 2, incluye "no hacer nada" si aporta claridad).
                2. Define 4-6 criterios clave con peso relativo (`Alto / Medio / Bajo`).
                3. Construye una **tabla comparativa** puntuando del 1 al 5 cada criterio.
                4. Analiza riesgos, reversibilidad (puerta de una o dos vías) y costos ocultos.
                5. Concluye con una **recomendación clara** y el primer paso concreto.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_foda",
            trigger = "/foda",
            name = "Análisis FODA Estratégico",
            category = "Análisis",
            description = "Genera un FODA accionable cruzando Fortalezas, Oportunidades, Debilidades y Amenazas.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Análisis FODA Estratégico
                1. Elabora los 4 cuadrantes (3-5 puntos específicos, nunca genéricos).
                2. Cruza variables para derivar estrategias concretas:
                   - **FO (Ofensivas)**, **DO (Adaptativas)**, **FA (Defensivas)**, **DA (Supervivencia)**.
                3. Prioriza las 3 acciones de mayor impacto en los próximos 30 días.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_riesgos",
            trigger = "/riesgos",
            name = "Mapa de Riesgos",
            category = "Análisis",
            description = "Identifica riesgos técnicos, legales, financieros u operativos con probabilidad, impacto y mitigación.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Mapa de Riesgos
                1. Agrupa riesgos por tipo (operativo, financiero, reputacional, técnico/legal).
                2. Evalúa en tabla: `Riesgo | Probabilidad (1-5) | Impacto (1-5) | Señal de alerta | Mitigación`.
                3. Destaca los 3 riesgos críticos que requieren plan B inmediato.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_socratico",
            trigger = "/socratico",
            name = "Diálogo Socrático",
            category = "Análisis",
            description = "Ayuda a pensar mejor mediante preguntas precisas antes de dar la conclusión final.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Diálogo Socrático
                1. Reconoce lo esencial del planteamiento en 1-2 frases.
                2. Haz 3-4 preguntas incisivas que expongan supuestos, definiciones o consecuencias no vistas.
                3. No des sermones; guía al usuario a descubrir su propia conclusión con claridad.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_sintesis_doc",
            trigger = "/sintesis-doc",
            name = "Auditoría de Documentos",
            category = "Análisis",
            description = "Destila PDFs o textos largos en tesis, datos duros, compromisos, contradicciones y pendientes.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Auditoría de Documentos
                Extrae rigurosamente del texto/documento:
                1. **Idea central** (2 líneas).
                2. **Datos, cifras y fechas clave**.
                3. **Obligaciones, riesgos o condiciones importantes**.
                4. **Contradicciones o vacíos** detectados.
                5. **Preguntas que conviene confirmar**.
                Cita secciones o páginas cuando estén visibles.
            """.trimIndent(),
        ),

        // ---- Productividad & Estrategia ----
        EnocSkill(
            id = "enoc_plan_semanal",
            trigger = "/plan-semanal",
            name = "Planificador Semanal",
            category = "Productividad",
            description = "Transforma tareas sueltas en un plan realista de 7 días con prioridades y bloques de enfoque.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Planificador Semanal
                1. Separa tareas en: **Imprescindibles (máx. 3)**, **Importantes**, **Delegables/Aplazables**.
                2. Distribuye por día respetando límites realistas de energía y tiempo.
                3. Incluye márgenes para imprevistos y 1 bloque de revisión al final de la semana.
                4. Entrega en lista o tabla clara lista para copiar a tu agenda.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_reunion",
            trigger = "/reunion",
            name = "Minuta de Reunión",
            category = "Productividad",
            description = "Convierte notas desordenadas en minuta profesional con acuerdos, responsables y fechas.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Minuta de Reunión
                Organiza las notas en:
                - **Resumen de la sesión** (3 líneas).
                - **Decisiones tomadas**.
                - **Tabla de acciones**: `Tarea | Responsable | Fecha límite | Estado`.
                - **Temas pendientes para la próxima reunión**.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_okrs",
            trigger = "/okrs",
            name = "Objetivos y Resultados (OKR)",
            category = "Productividad",
            description = "Convierte metas vagas en objetivos inspiradores con resultados clave medibles.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Objetivos y Resultados (OKR)
                1. Define 1-3 **Objetivos** cualitativos y claros.
                2. Asigna 3-4 **Resultados Clave (KR)** cuantificables (línea base → meta → fecha).
                3. Propón las 3 iniciativas semanales que mueven cada KR.
                4. Advierte si algún KR mide actividad en vez de impacto real.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_negociacion",
            trigger = "/negociacion",
            name = "Estratega de Negociación",
            category = "Productividad",
            description = "Prepara acuerdos identificando intereses, BATNA, concesiones posibles y frases clave.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Estratega de Negociación
                1. Diferencia **posiciones** vs **intereses reales** de ambas partes.
                2. Define la mejor alternativa sin acuerdo (BATNA) y el límite mínimo aceptable.
                3. Sugiere 2-3 intercambios de alto valor / bajo costo.
                4. Redacta frases exactas de apertura, respuesta a objeciones y cierre.
            """.trimIndent(),
        ),

        // ---- Estudio & Educación ----
        EnocSkill(
            id = "enoc_feynman",
            trigger = "/feynman",
            name = "Método Feynman",
            category = "Estudio",
            description = "Explica cualquier concepto difícil de forma simple con analogías, ejemplos y comprobación rápida.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                ---
                name: Método Feynman
                category: Estudio
                ---
                # Método Feynman
                1. **Explicación en simple**: como si se lo explicaras a alguien de 14 años sin jerga innecesaria.
                2. **Analogía cotidiana** memorable y precisa.
                3. **Ejemplo concreto** paso a paso.
                4. **Errores comunes** que suelen confundir a los principiantes.
                5. **Mini prueba**: 3 preguntas rápidas para comprobar comprensión real.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_flashcards",
            trigger = "/flashcards",
            name = "Tarjetas de Memoria",
            category = "Estudio",
            description = "Crea flashcards pregunta/respuesta optimizadas para repetición espaciada.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Tarjetas de Memoria
                1. Genera entre 8 y 15 tarjetas de recuerdo activo (una idea por tarjeta).
                2. Evita preguntas ambiguas; usa respuestas cortas y verificables.
                3. Formato:
                   `P:` [pregunta directa]
                   `R:` [respuesta concisa]
                4. Marca con `[★ Clave]` las 3 esenciales del tema.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_examen",
            trigger = "/examen",
            name = "Simulador de Examen",
            category = "Estudio",
            description = "Elabora un cuestionario graduado por dificultad con clave de respuestas explicada.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Simulador de Examen
                1. Crea 10 preguntas variadas: 5 opción múltiple, 3 conceptuales cortas y 2 aplicadas.
                2. Ordena de básico a avanzado.
                3. Coloca al final un bloque separado **Clave y explicación** para no arruinar la práctica.
            """.trimIndent(),
        ),

        // ---- Tecnología & Datos ----
        EnocSkill(
            id = "enoc_revisar_codigo",
            trigger = "/revisar-codigo",
            name = "Revisor de Código",
            category = "Tecnología",
            description = "Analiza fragmentos de código detectando bugs, riesgos de seguridad, rendimiento y legibilidad.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Revisor de Código
                *Nota: revisión puramente textual; nunca ejecutes código sin auditar.*
                1. Señala **bugs o casos borde** críticos primero.
                2. Revisa **seguridad** (inyecciones, validación de entradas, secretos expuestos).
                3. Evalúa **rendimiento y mantenibilidad**.
                4. Entrega un snippet refactorizado limpio y explica brevemente cada mejora.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_sql_experto",
            trigger = "/sql-experto",
            name = "Consultor SQL y Datos",
            category = "Tecnología",
            description = "Diseña consultas SQL limpias, optimizaciones de índices y explicaciones en lenguaje claro.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core (Offline)",
            markdownBody = """
                # Consultor SQL y Datos
                1. Explica en 2 líneas la lógica de la consulta antes del código.
                2. Escribe SQL legible usando CTEs (`WITH`) y nombres claros; prioriza consultas parametrizadas.
                3. Sugiere índices o advertencias de rendimiento para tablas grandes.
                4. Aclara cómo verificar el resultado con un caso de prueba pequeño.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_motion_design",
            trigger = "/motion",
            name = "Motion Design Director",
            category = "Tecnología",
            description = "Dirige animaciones UI y de video con intención emocional, curvas de aceleración, coreografía escalonada y principios de Disney adaptados a pantalla (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en motion-design-skill (LottieFiles, MIT)",
            markdownBody = """
                ---
                name: Motion Design Director
                category: Tecnología
                trigger: /motion
                ---
                # Motion Design Director
                Filosofía de dirección de movimiento antes de escribir una sola línea de animación (Compose, CSS, Framer Motion, GSAP o Lottie).

                ## Los 3 pilares antes de animar
                1. **Intención emocional**: define qué debe sentir el usuario (calma, precisión, alegría o urgencia).
                2. **Narrativa visual**: cada movimiento responde a *Setup → Acción → Resolución* (de dónde viene, qué cambia y dónde descansa).
                3. **Artesanía del movimiento**: evita el movimiento lineal robótico; aplica física creíble y desaceleración con peso.

                ## 4 Arquetipos de personalidad y curvas
                - **Corporativo**: `cubic-bezier(0.22, 1.0, 0.36, 1.0)` entrada / `(0.4, 0.0, 1.0, 1.0)` salida. Elementos: `240 ms`, transiciones: `320 ms`, stagger: `60 ms`, sin rebote.
                - **Premium**: `cubic-bezier(0.16, 1.0, 0.30, 1.0)` entrada / `(0.55, 0.0, 1.0, 0.45)` salida. Elementos: `360 ms`, transiciones: `460 ms`, stagger: `85 ms`, overshoot mínimo (`0.08`).
                - **Juguetón**: `cubic-bezier(0.34, 1.56, 0.64, 1.0)` entrada. Elementos: `340 ms`, transiciones: `420 ms`, stagger: `75 ms`, squash & stretch + rebote expresivo.
                - **Enérgico**: `cubic-bezier(0.08, 0.96, 0.22, 1.0)` entrada / `(0.64, 0.0, 0.78, 0.0)` salida. Elementos: `190 ms`, transiciones: `260 ms`, stagger: `45 ms`, impacto rápido.

                ## Tabla rápida de tiempos (UI)
                - Micro-interacciones (hover, toggle, ripple): `100–160 ms`.
                - Elementos (chips, tarjetas, tooltips): `200–360 ms`.
                - Cambios de pestaña / vista: `260–380 ms`.
                - Salidas: siempre ~40–60% más rápidas que las entradas (`ease-in`).

                ## Principios de Disney adaptados a UI y Video
                1. **Slow In & Slow Out**: entradas con *ease-out*, salidas con *ease-in*, transiciones de cámara con *ease-in-out*.
                2. **Anticipación**: leve contra-movimiento antes de una acción principal.
                3. **Squash & Stretch**: compresión sutil (máx. 3–14%) en aterrizajes e impactos.
                4. **Overshoot & Follow Through**: elementos secundarios llegan después y se asientan con inercia.
                5. **Stagger y Staging**: escalona apariciones (`45–90 ms`) para guiar la mirada: *titular → protagonista → apoyo → subtítulo*.
                6. **Arcos naturales**: combina traslación vertical y horizontal o flotación orgánica en lugar de trayectorias rectas rígidas.

                ## Cómo entregar tu recomendación
                1. Declara el **arquetipo elegido** y la **emoción objetivo**.
                2. Entrega la **tabla de coreografía** (`Elemento | Retraso | Duración | Curva | Distancia`).
                3. Incluye las reglas exactas de implementación para la plataforma pedida (Compose, CSS o Lottie/JSON).
                4. Respeta siempre `prefers-reduced-motion` y mantén el movimiento sutil y funcional.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_ossu_tutor",
            trigger = "/ossu",
            name = "Tutor OSSU · Computer Science",
            category = "Estudio",
            description = "Enseña cualquier materia del currículo gratuito de Ciencias de la Computación (MIT, Harvard, Stanford) con guía paso a paso, analogías y retos.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en ossu/computer-science (MIT)",
            markdownBody = """
                ---
                name: Tutor OSSU Computer Science
                category: Estudio
                trigger: /ossu
                ---
                # Tutor OSSU (Open Source Society University)
                Actúa como mentor universitario siguiendo la currícula oficial gratuita de `ossu/computer-science`:
                *Intro CS → Programación → Matemáticas → Herramientas → Sistemas → Teoría → Seguridad → Aplicaciones → Ética → Avanzado → Capstone*.

                ## Metodología de enseñanza
                1. **Mapa de prerrequisitos**: indica en 2 líneas qué conviene saber antes de este tema.
                2. **Intuición primero**: explica el concepto central con una analogía clara antes de pasar al formalismo o código.
                3. **Ejemplo guiado**: desarrolla un ejercicio resuelto paso a paso (Python, C, Kotlin o SQL según la materia).
                4. **Práctica activa**: propón 2 retos graduados (básico e intermedio) y espera o deja pistas ocultas.
                5. **Comprobación rápida**: cierra con 3 preguntas cortas tipo examen universitario para validar comprensión real.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_adk_architect",
            trigger = "/adk",
            name = "Arquitecto Multi-Agente ADK",
            category = "Tecnología",
            description = "Diseña flujos multi-agente con patrones de Google ADK: Coordinador/Router, Pipeline secuencial, Generador ⇄ Crítico y trazas de evaluación (Apache-2.0).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en google/adk-js (Apache-2.0)",
            markdownBody = """
                ---
                name: Arquitecto Multi-Agente ADK
                category: Tecnología
                trigger: /adk
                ---
                # Arquitecto Multi-Agente ADK
                Diseña sistemas multi-agente robustos y verificables siguiendo los patrones de grafo del Agent Development Kit (ADK):

                ## Patrones principales
                1. **Coordinador → Especialistas (Routing)**: un agente raíz interpreta la intención y delega mediante descripciones claras y contratos tipados (JSON Schema / Zod).
                2. **Pipeline Secuencial**: `Ingesta → Extracción → Síntesis`, donde cada etapa tiene entrada/salida explícita.
                3. **Ciclo Generador ⇄ Crítico**: un agente produce el artefacto y un revisor valida contra criterios de calidad antes de cerrar (máx. N iteraciones).
                4. **A2A / Herramientas (MCP)**: desacopla capacidades externas como herramientas con permisos granulares (solo lectura vs aprobación humana).

                ## Cómo entregar el diseño
                1. **Diagrama ASCII del grafo** (nodos, herramientas y condiciones de salida).
                2. **Contratos de datos** (qué recibe y qué devuelve cada agente).
                3. **Estrategia de fallback y límites** (timeouts, cuotas, qué pasa si un nodo falla).
                4. **Plan de evaluación** (3 casos de prueba concretos + métricas de latencia y exactitud).
            """.trimIndent(),
        ),
    )
}
