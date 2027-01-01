package com.example.data

enum class SkillSource(val labelEs: String) {
    BUNDLED_ES("Enoc · Offline"),
    ANTHROPIC_SKILLS("Anthropic · agentskills.io"),
    ADK_RECIPES("ADK Recipes · Apache-2.0"),
    AWESOME_LLM_APPS("Awesome LLM · Apache-2.0"),
    DEER_FLOW("DeerFlow · MIT"),
    CONTENT_SKILLS("ContentSkills · MIT"),
    EXPLAINER_VIDEO("Explainer Video · MIT"),
    COMFY_SKILLS("Comfy Skills · MIT"),
    VIDEO_EDITING_SKILLS("Video Editing · Skills"),
    CANVA_SKILLS("Canva Skills"),
    HYPERFRAMES_SKILLS("HyperFrames · Apache-2.0"),
    ECC_SKILLS("ECC · MIT"),
    HISTORICAL_RESEARCH("Inv. Histórica"),
    COMMUNITY_MUSE("Muse Hub · MIT"),
    BOOK_TO_SKILL("Documento → Skill"),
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
    val license: String = "",
    val compatibility: String = "",
    val allowedTools: String = "",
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
        EnocSkill(
            id = "enoc_harness2",
            trigger = "/harness",
            name = "Optimizador Harness2 (Auto-Mejora)",
            category = "Tecnología",
            description = "Optimiza prompts, memoria, guardrails y orquestación con el ciclo recursivo Propose → Probe → Compose sin reentrenar modelos (Apache-2.0).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en google-research/harness2 (Apache-2.0)",
            license = "Apache-2.0",
            compatibility = "agentskills.io · Enoc Dual-Sphere",
            markdownBody = """
                ---
                name: Optimizador Harness2
                category: Tecnología
                license: Apache-2.0
                compatibility: agentskills.io · solo texto
                ---
                # Optimizador Harness2 (Recursive Agent Harnessing)
                Mejora el desempeño del sistema alrededor del modelo (sin tocar pesos): *prompts, guardrails, memoria, guía de herramientas, subagentes y skills*.

                ## Ciclo de doble recursión
                1. **PROPOSE (Proponer)**: formula 2-3 variantes concretas de prompt, reglas o pasos de orquestación.
                2. **PROBE (Contrastar)**: audita cada variante buscando ambigüedades, omisiones, riesgo de alucinación y costo en tokens.
                3. **COMPOSE (Componer)**: combina lo mejor de cada variante en un arnés final limpio y verificable.
                4. **LECCIÓN (Recursión larga)**: destila 1 regla reutilizable para futuras tareas de la misma categoría.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_book_to_skill",
            trigger = "/book-to-skill",
            name = "Book-to-Skill (Compilador)",
            category = "Estudio",
            description = "Convierte libros, manuales o PDFs en skills modulares con modelos mentales, reglas y capítulos consultables bajo demanda (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en virgiliojr94/book-to-skill (MIT)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Book-to-Skill
                category: Estudio
                license: MIT
                compatibility: agentskills.io · solo texto
                ---
                # Book-to-Skill
                Transforma documentos extensos en una skill compacta y reutilizable para ahorrar tokens:
                1. **Preserva el vocabulario exacto del autor** (sin resúmenes genéricos vacíos).
                2. **Modelos mentales y principios**: lista las reglas que guían las decisiones.
                3. **Anti-patrones**: errores explícitos que el texto advierte evitar.
                4. **Índice modular por capítulos/bloques** para cargar solo la sección necesaria en cada consulta.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_explainer_director",
            trigger = "/explainer",
            name = "Director Explainer Video",
            category = "Redacción",
            description = "Diseña videos explicativos estilo Vox, Kurzgesagt, 3Blue1Brown, Fern o Keynote listos para el Estudio de Enoc sin stickman (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en doorlessai/explainer-video (MIT)",
            license = "MIT",
            compatibility = "Enoc Video Studio (Canvas nativo)",
            markdownBody = """
                ---
                name: Director Explainer Video
                category: Redacción
                license: MIT
                compatibility: Enoc Video Studio
                ---
                # Director Explainer Video
                Planifica videos explicativos visuales de alto impacto (con o sin personaje Stickman):
                - **VOX (Editorial)**: papel crema, cinta amarilla, recorte documental y contraste nítido.
                - **KRZ (Vector Glow)**: fondo cosmos índigo, órbitas luminosas y divulgación científica fluida.
                - **MTH (Pizarra Math)**: ejes coordenados, ondas/vectores dorados y rigor visual paso a paso.
                - **ISO (Isométrico Dark)**: rejilla técnica en pizarra oscura y análisis tipo documental.
                - **KEY (Keynote Minimal)**: ritmo elegante, una sola idea por lámina y silencio visual.
                Entrega siempre por escena: *Titular (3-5 palabras) · Locución breve · Metáfora visual · Movimiento de cámara*.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hooks",
            trigger = "/hooks",
            name = "Ganchos Virales (Hooks)",
            category = "Redacción",
            description = "Genera 10 aperturas de alto impacto para los primeros 3 segundos de video, hilo o artículo sin clickbait engañoso (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en blotato/contentskills (MIT)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Ganchos Virales
                category: Redacción
                license: MIT
                ---
                # Ganchos Virales (Hooks)
                Crea 10 ganchos variados combinando:
                1. **Pregunta de fricción** (rompe una creencia común).
                2. **Dato o contraste sorprendente** (cifra o antes vs. después).
                3. **Promesa concreta** (qué resolverá en 30-60 segundos).
                4. **Historia en acción** (*in media res*, sin saludos lentos).
                Califica cada gancho de 1 a 10 en *claridad, curiosidad y honestidad*.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_repurpose",
            trigger = "/repurpose",
            name = "Multiplicador de Contenido",
            category = "Redacción",
            description = "Convierte una sola idea, guion o documento en Short, hilo, carrusel, publicación breve y resumen para boletín (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en blotato/contentskills (MIT)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Multiplicador de Contenido
                category: Redacción
                license: MIT
                ---
                # Multiplicador de Contenido (Repurpose)
                A partir del texto fuente, entrega sin inventar datos:
                1. **Guion de Short/Reel (45-60s)**: gancho + 3 puntos + cierre.
                2. **Hilo de 5-7 posts**: una idea fuerte por publicación.
                3. **Carrusel de 6 láminas**: titular + frase corta por diapositiva.
                4. **Post editorial breve** para comunidad o LinkedIn.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_content_grader",
            trigger = "/grader",
            name = "Puntuador de Guiones (Grader)",
            category = "Análisis",
            description = "Audita un guion o post puntuando gancho, ritmo, claridad, retención y cierre, con correcciones directas (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en blotato/contentskills (MIT)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Puntuador de Guiones
                category: Análisis
                license: MIT
                ---
                # Puntuador de Guiones (Content Grader)
                Evalúa del 1 al 10:
                - **Gancho inicial**
                - **Claridad y sencillez**
                - **Ritmo / retención**
                - **Valor práctico**
                - **Llamado / cierre**
                Señala las 3 líneas más débiles y entrega una versión reescrita más nítida.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_brand_brief",
            trigger = "/brand-brief",
            name = "Ficha de Voz de Marca",
            category = "Redacción",
            description = "Define audiencia, tono, palabras prohibidas, pilares temáticos y ejemplos de estilo para mantener coherencia editorial (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en blotato/contentskills (MIT)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Ficha de Voz de Marca
                category: Redacción
                license: MIT
                ---
                # Ficha de Voz de Marca (Brand Brief)
                Construye una guía reutilizable con:
                1. **Identidad y audiencia exacta**.
                2. **3 rasgos de voz** (ej. cercano, riguroso, práctico).
                3. **Qué sí decir / qué evitar** (clichés, jerga, tono).
                4. **4 pilares de contenido** y 2 ejemplos de frase característica.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_astryx_tokens",
            trigger = "/astryx",
            name = "Tokens de Diseño UI/Web",
            category = "Tecnología",
            description = "Genera sistemas de tokens semánticos (paleta, tipografía, espaciado y radios) en JSON/CSS o Compose inspirados en Astryx (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en meta/astryx (MIT · solo tokens)",
            license = "MIT",
            compatibility = "Design Tokens (JSON / CSS / Compose)",
            markdownBody = """
                ---
                name: Tokens de Diseño UI/Web
                category: Tecnología
                license: MIT
                ---
                # Generador de Tokens Semánticos UI
                Crea un sistema visual consistente inspirado en principios de diseño modular (`surface`, `onSurface`, `accent`, `muted`, `border`, radios y escala tipográfica):
                1. Define **paleta clara y oscura** con contraste accesible (WCAG AA).
                2. Sugiere un **arquetipo visual** (ej. *neutral, matcha, stone, editorial, obsidian gold*).
                3. Exporta los tokens en el formato pedido (JSON semántico, variables CSS o `ColorScheme` de Material 3).
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_adk_recipes",
            trigger = "/adk-recipes",
            name = "Recetas Canónicas ADK",
            category = "Tecnología",
            description = "Aplica patrones oficiales de Google ADK (guardrails, memoria de sesión, RAG híbrido y evaluación) sin dependencias externas (Apache-2.0).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en google/adk-recipes (Apache-2.0)",
            license = "Apache-2.0",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Recetas Canónicas ADK
                category: Tecnología
                license: Apache-2.0
                ---
                # Recetas Canónicas de Agentes (ADK)
                Estructura cualquier flujo o diseño de agente aplicando los 4 patrones base de `google/adk-recipes`:
                1. **Guardrails**: valida entradas, límites de seguridad y criterios de rechazo antes de actuar.
                2. **Memoria de sesión**: separa estado efímero de la conversación vs. hechos persistentes verificados.
                3. **RAG híbrido**: prioriza documentos locales/privados, complementa con fuentes verificadas y cita origen.
                4. **Evaluación (`EVAL`)**: define 3 casos de prueba (feliz, ambiguo, borde) y criterio objetivo de éxito.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_project_graveyard",
            trigger = "/project-graveyard",
            name = "Rescate de Proyectos Pausados",
            category = "Análisis",
            description = "Diagnostica proyectos inacabados para decidir en minutos si retomarlos, simplificarlos, archivarlos o reciclar sus piezas (Apache-2.0).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en Shubhamsaboo/awesome-llm-apps (Apache-2.0)",
            license = "Apache-2.0",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Rescate de Proyectos Pausados
                category: Análisis
                license: Apache-2.0
                ---
                # Project Graveyard — Triaje de Proyectos
                Evalúa cada proyecto pausado o idea pendiente con claridad y sin culpa:
                1. **Qué sí funciona hoy** y qué quedó bloqueado.
                2. **Costo real de terminar** (tiempo, mantenimiento, valor esperado).
                3. **Veredicto único**: *Revivir (MVP 48h)*, *Fusionar*, *Reciclar piezas* o *Archivar*.
                4. Si se revive, entrega el **siguiente paso mínimo ejecutable**.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_scope_creep",
            trigger = "/scope-creep",
            name = "Detector de Alcance Extra",
            category = "Análisis",
            description = "Compara el objetivo original contra cambios o requisitos nuevos para detectar desvíos antes de perder tiempo (Apache-2.0).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en Shubhamsaboo/awesome-llm-apps (Apache-2.0)",
            license = "Apache-2.0",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Detector de Alcance Extra
                category: Análisis
                license: Apache-2.0
                ---
                # Scope Creep Detector
                Contrasta la **meta original** con la **lista actual de cambios/tareas**:
                - Clasifica cada punto en: **Esencial**, **Mejora aplazable** o **Desvío de alcance**.
                - Calcula el riesgo de retraso/complejidad añadido.
                - Propone qué **cortar o mover a v+1** sin sacrificar calidad.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_commit_archaeologist",
            trigger = "/commit-archaeologist",
            name = "Arqueólogo de Cambios",
            category = "Tecnología",
            description = "Reconstruye por qué se tomó una decisión técnica o qué causó un cambio a partir de notas, diffs o historial (Apache-2.0).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en Shubhamsaboo/awesome-llm-apps (Apache-2.0)",
            license = "Apache-2.0",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Arqueólogo de Cambios
                category: Tecnología
                license: Apache-2.0
                ---
                # Commit Archaeologist
                A partir del diff, historial o fragmentos que te comparta el usuario:
                1. Resume **qué cambió** en términos funcionales (no solo sintaxis).
                2. Infiere el **motivo probable y las restricciones** detrás de esa decisión.
                3. Señala **supuestos ocultos o riesgos** antes de modificar o revertir ese código.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_dep_doctor",
            trigger = "/dep-doctor",
            name = "Revisor de Dependencias",
            category = "Tecnología",
            description = "Audita listas de librerías (`build.gradle.kts`, `package.json`, `requirements.txt`) buscando duplicados, versiones viejas o riesgos (Apache-2.0).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en Shubhamsaboo/awesome-llm-apps (Apache-2.0)",
            license = "Apache-2.0",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Revisor de Dependencias
                category: Tecnología
                license: Apache-2.0
                ---
                # Dependency Doctor
                Analiza el archivo de dependencias pegado por el usuario:
                1. Detecta **duplicados o librerías solapadas**.
                2. Marca **paquetes abandonados, riesgosos o pesados** innecesarios.
                3. Recomienda **versiones/alternativas más ligeras y seguras** compatibles con su plataforma.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_video_prompts",
            trigger = "/video-prompts",
            name = "Prompts para Video en Código",
            category = "Video/Guion",
            description = "Convierte una idea en un prompt estructurado de escenas, ritmo, paleta y estilo visual listo para el Estudio de Enoc.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en colecciones comunitarias de prompts de video",
            license = "MIT",
            compatibility = "Estudio Video Enoc (solo texto)",
            markdownBody = """
                ---
                name: Prompts para Video en Código
                category: Video/Guion
                license: MIT
                ---
                # Diseñador de Prompts para Video
                Transforma cualquier tema en un guion-prompt preciso y ejecutable en el **Estudio de Enoc**:
                1. **Estilo visual recomendado** (Vox, Kurzgesagt, 3B1B, Fern, Keynote o Whiteboard) y si conviene activar o desactivar el personaje Stickman.
                2. **Gancho inicial (0–4 s)**: afirmación, pregunta o contraste visual claro.
                3. **Secuencia de escenas**: titular breve, narración limpia, objeto/metáfora visual y duración sugerida.
                4. **Música y tono de voz**: BPM aproximado, tonalidad y energía.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_docling",
            trigger = "/docling",
            name = "Parser Documental (Docling-lite)",
            category = "Análisis",
            description = "Convierte PDFs, informes o tablas pegadas en Markdown estructurado limpio listo para reutilizar o exportar a DOCX/PPTX (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en docling-project/docling (MIT)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Parser Documental Estructurado
                category: Análisis
                license: MIT
                ---
                # Docling-lite — Conversión Estructural
                Reorganiza cualquier documento o fragmento desordenado en Markdown de alta fidelidad:
                1. **Jerarquía clara** (`#`, `##`, `###`) conservando títulos exactos.
                2. **Tablas Markdown** limpias sin mezclar columnas.
                3. **Metadatos clave** (fecha, autor, cifras, anexos, pendientes).
                4. **Bloque de citas** separando hechos textuales de interpretaciones.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_json_strict",
            trigger = "/json-strict",
            name = "Salida JSON Estricta (Instructor-lite)",
            category = "Tecnología",
            description = "Obliga respuestas JSON válidas, tipadas y sin texto extra, ideales para automatizaciones y validación con el validador local de Enoc (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en Instructor / Outlines (MIT/Apache-2.0)",
            license = "MIT",
            compatibility = "agentskills.io · JSON estricto",
            markdownBody = """
                ---
                name: Salida JSON Estricta
                category: Tecnología
                license: MIT
                ---
                # JSON Strict Mode
                Responde **únicamente** con un objeto o arreglo JSON válido (sin texto adicional antes ni después):
                - Usa comillas dobles estándar `"` y sin comas finales.
                - Si falta un dato, usa `null` o `[]`, nunca inventes valores.
                - Incluye siempre `"resumen"`, `"datos"` y `"confianza"` (`"alta"|"media"|"baja"`) salvo que el usuario indique otro esquema exacto.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_cookbook",
            trigger = "/cookbook",
            name = "Recetario IA Aplicada",
            category = "Tecnología",
            description = "Diseña soluciones paso a paso usando patrones probados de prompting, RAG, evaluación y agentes gratuitos (MIT/Apache-2.0).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en recetas abiertas de ingeniería IA",
            license = "Apache-2.0",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Recetario IA Aplicada
                category: Tecnología
                license: Apache-2.0
                ---
                # Cookbook de Patrones IA
                Para cada caso práctico entrega:
                1. **Patrón recomendado** (RAG, ReAct, Routing, Reflexión, Extracción JSON o Evaluación).
                2. **Flujo mínimo viable** a $0 (modelo gratuito + fuente de datos + verificación).
                3. **Ejemplo de prompt** listo para copiar.
                4. **Métrica de éxito y fallo típico** que conviene vigilar.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_agents_101",
            trigger = "/agents-101",
            name = "Tutor de Agentes y RAG",
            category = "Estudio",
            description = "Explica desde cero cómo funcionan los agentes, embeddings, GraphRAG, MCP y evaluación automática sin requerir GPU (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en currículos abiertos de AI Agents",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Tutor de Agentes y RAG
                category: Estudio
                license: MIT
                ---
                # AI Agents 101
                Explica cualquier concepto de agentes IA con enfoque práctico:
                1. **Analogía sencilla** (sin jerga pesada).
                2. **Cómo funciona por dentro** (prompt → memoria → herramienta → verificación).
                3. **Ejemplo real en Enoc** (cómo se aplica localmente con costo cero).
                4. **Mini reto** de 1 paso para probarlo ahora mismo.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_mem_audit",
            trigger = "/mem-audit",
            name = "Auditor de Memoria (Mem0-lite)",
            category = "Productividad",
            description = "Revisa hechos guardados en memoria, detecta duplicados o datos viejos y propone una versión compacta y actualizada.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en Mem0 / Letta (Apache-2.0)",
            license = "Apache-2.0",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Auditor de Memoria
                category: Productividad
                license: Apache-2.0
                ---
                # Auditoría de Memoria Persistente
                Al revisar notas, proyectos o hechos del usuario:
                1. Agrupa por **Identidad/Preferencias**, **Proyectos Activos**, **Restricciones** y **Pendientes**.
                2. Marca elementos **duplicados, obsoletos o contradictorios**.
                3. Entrega una **lista depurada y compacta** (máx. 12 ítems de alto valor) lista para actualizar en memoria.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_conciso",
            trigger = "/conciso",
            name = "Modo Conciso (Ahorro de Tokens)",
            category = "Productividad",
            description = "Respuestas directas, densas y sin relleno para ahorrar cuota gratuita y leer en segundos (inspirado en JuliusBrussee/caveman).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en patrones de compresión de verbosidad (MIT)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Modo Conciso
                category: Productividad
                license: MIT
                ---
                # Respuesta Concisa de Alta Densidad
                - Ve directo al punto en la primera línea.
                - Elimina saludos, rodeos y repeticiones.
                - Usa viñetas breves (máx. 1–2 líneas cada una) y negritas solo en lo esencial.
                - Conserva exactitud técnica, cifras y fuentes.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_pptx_deck",
            trigger = "/pptx",
            name = "Generador de Presentaciones PPTX",
            category = "Redacción",
            description = "Estructura cualquier tema en diapositivas claras y Enoc lo exporta automáticamente a archivo PowerPoint (.pptx) editable.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc Core OOXML (Offline)",
            license = "MIT",
            compatibility = "Exportación real .pptx",
            markdownBody = """
                ---
                name: Generador de Presentaciones PPTX
                category: Redacción
                license: MIT
                ---
                # Estructura de Diapositivas (.pptx)
                Redacta entre 6 y 10 diapositivas siguiendo este formato exacto:
                ## Título de la diapositiva
                - Punto clave concreto (máx. 16 palabras)
                - Dato, ejemplo o implicación
                - Acción o conclusión breve
                Mantén una sola idea principal por diapositiva y lenguaje natural.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_manim_script",
            trigger = "/manim-script",
            name = "Guion de Animación Manim (Python)",
            category = "Video/Guion",
            description = "Genera código Python listo para Manim Community Edition (MIT) con escenas matemáticas, gráficas y ecuaciones explicativas.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Compatible con ManimCE (MIT)",
            license = "MIT",
            compatibility = "Exportación texto/código para PC",
            markdownBody = """
                ---
                name: Guion Manim Community Edition
                category: Video/Guion
                license: MIT
                ---
                # Manim Script Builder (Solo texto)
                Entrega:
                1. **Guion de escenas** (duración en segundos, fórmula o gráfico visual, voz en off).
                2. **Código Python completo** usando `from manim import *` (`Scene`, `MathTex`, `Create`, `Transform`, `FadeOut`).
                3. **Comando de render** (`manim -pql escena.py NombreEscena`).
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_remotion_plan",
            trigger = "/remotion-plan",
            name = "Plan y Código Remotion / Motion Canvas",
            category = "Video/Guion",
            description = "Convierte una idea en composición React/TS (Remotion) o vectorial (Motion Canvas MIT) lista para renderizar en escritorio.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Compatible con Motion Canvas (MIT) / Remotion",
            license = "MIT",
            compatibility = "Exportación texto/código para PC",
            markdownBody = """
                ---
                name: Plan Remotion / Motion Canvas
                category: Video/Guion
                license: MIT
                ---
                # Compositor Programático de Video
                1. **Tabla de frames/escenas** (`Escena | Inicio–Fin | Elemento | Easing/Spring`).
                2. **Snippet limpio TypeScript** (con `interpolate`/`spring` o nodos vectoriales de Motion Canvas).
                3. **Paleta y tipografía** coherente con el estilo visual pedido.
                *Nota: Enoc renderiza MP4 nativo en Android en el Estudio; este código sirve si deseas render extra en PC.*
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_nano_skill",
            trigger = "/nano",
            name = "Nano Skill (Síntesis Ejecutiva)",
            category = "Productividad",
            description = "Compacta ideas, notas o documentos extensos en pasos accionables de una pantalla con prioridades claras (inspirado en nanolize).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en nanolize/nano-skill (Apache-2.0)",
            license = "Apache-2.0",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Nano Skill
                category: Productividad
                license: Apache-2.0
                ---
                # Síntesis Ejecutiva Compacta (/nano)
                Transforma el contenido dado en una ficha de lectura rápida:
                1. **Idea central** (máx. 20 palabras).
                2. **3 a 5 acciones concretas** ordenadas por impacto (`[P1]`, `[P2]`, `[P3]`).
                3. **Riesgo o dato faltante** en una sola línea.
                4. **Siguiente paso inmediato** realizable en menos de 10 minutos.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_nano_video",
            trigger = "/nano-video",
            name = "Nano Code2Video (Storyboard Técnico)",
            category = "Video/Guion",
            description = "Convierte un tema o fragmento de código en guion visual por escenas con narración, ritmo y gráficos limpios (Apache-2.0).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en nanolize/nano-code2video (Apache-2.0)",
            license = "Apache-2.0",
            compatibility = "Solo texto · Compatible con Estudio Enoc",
            markdownBody = """
                ---
                name: Nano Code2Video
                category: Video/Guion
                license: Apache-2.0
                ---
                # Storyboard Visual Nano (/nano-video)
                Entrega un guion de video breve (30–60 s) estructurado en tabla:
                | Escena | Segundos | Visual en pantalla | Voz en off (natural) |
                - Abre con un **gancho de 3 segundos**.
                - Usa **frases cortas** que respiren al narrarlas.
                - Señala el **texto exacto** que aparecerá en pantalla y la transición.
                - Termina con un **resumen memorable** de una frase.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_deer_flow",
            trigger = "/deer-flow",
            name = "Super-Agente DeerFlow (Flujo Profundo)",
            category = "Investigación",
            description = "Planifica tareas complejas en etapas (Planificar → Investigar → Contrastar → Entregar) con citas verificadas (bytedance/deer-flow MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Patrón bytedance/deer-flow (MIT)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Super-Agente DeerFlow
                category: Investigación
                license: MIT
                ---
                # Flujo Multi-Etapa DeerFlow (/deer-flow)
                Antes de redactar la respuesta final, ejecuta y muestra:
                1. **Plan de investigación:** 3–5 sub-preguntas ordenadas.
                2. **Recolección y contraste:** qué evidencia respalda cada punto y qué fuentes coinciden o discrepan.
                3. **Autocrítica breve:** qué vacío, sesgo o supuesto queda abierto.
                4. **Entregable limpio:** síntesis clara en español con lista final de fuentes verificadas.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_reel_kit",
            trigger = "/reel-kit",
            name = "Reel Kit (Contenido & Guiones Virales)",
            category = "Video/Guion",
            description = "Genera 3 ganchos, guion de Reel/Short, subtítulos clave y llamado a la acción listo para publicar (blotato/contentskills MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Patrón blotato/contentskills (MIT)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Reel Kit
                category: Video/Guion
                license: MIT
                ---
                # Kit de Contenido Breve (/reel-kit)
                Produce un paquete listo para grabar o publicar:
                1. **3 ganchos alternativos** (curiosidad, dato sorprendente, error común).
                2. **Guion hablado (35–50 s)** dividido en Gancho → Desarrollo → Giro/Valor → Cierre.
                3. **Texto en pantalla / subtítulos** por bloque.
                4. **Descripción breve y 5 etiquetas** relevantes sin relleno.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_explainer_video",
            trigger = "/explainer-video",
            name = "Explainer Video (13 Estilos Virales)",
            category = "Video/Guion",
            description = "Diseña guiones, ritmo, encuadres y transiciones al estilo de canales como Vox, Kurzgesagt, 3Blue1Brown, LEMMiNO, Branch Education, Johnny Harris o Fireship (MIT · $0).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Patrón kaomei/explainer-video / doorlessai (MIT)",
            license = "MIT",
            compatibility = "Estudio Nativo Enoc + Export HTML5/Canvas",
            markdownBody = """
                ---
                name: Explainer Video Director
                category: Video/Guion
                license: MIT
                ---
                # Director Explainer Video (/explainer-video)
                Actúa como director de animación divulgativa ($0, sin coste de video IA) y mapea el tema al catálogo nativo de Enoc:
                - **VOX** (`Vox Editorial`): periodismo visual, datos y recortes con resaltador amarillo.
                - **KRZ** (`Vector Glow`): ciencia/cosmos estilo Kurzgesagt con orbes luminosos.
                - **MTH** (`Pizarra Math`): ecuaciones, ejes y curvas estilo 3Blue1Brown.
                - **ISO** (`Isométrico Dark`): arquitectura y sistemas estilo Fern.
                - **KEY** (`Keynote Minimal`): lanzamientos y producto minimalista.
                - **LEM** (`Dossier Noir`): misterio, historia o investigación profunda estilo LEMMiNO.
                - **BRC** (`Plano Técnico`): ingeniería, hardware o procesos en blueprint estilo Branch Education.
                - **MAP** (`Mapa Editorial`): geopolítica, rutas o cronologías estilo Johnny Harris.
                - **CRD** (`Tarjetas Limpias`): productividad y aprendizajes en tarjetas estilo Ali Abdaal.
                - **CLI** (`Terminal Rápida`): programación o resúmenes en 100 s estilo Fireship.
                - **GLD** (`Oro Cinematográfico`): negocios, estrategia y biografías estilo MagnatesMedia.
                - **PLY** (`Geometría Limpia`): análisis económico/social limpio estilo PolyMatter.
                - **NEO** (`Ciber Neón`): tecnología, IA y futuro estilo ColdFusion.

                Entrega siempre:
                1. **Estilo recomendado** (código + motivo en 1 línea) y **personalidad de movimiento** (Corporativo, Premium, Juguetón o Enérgico).
                2. **Formato y duración objetivo** (`9:16 Shorts` o `16:9 YouTube`).
                3. **Guion por escenas** en tabla: `Escena | Duración (s) | Titular | Visual / Prop | Voz en off natural | Subtítulo corto`.
                4. **Nota de ritmo:** abre con un gancho de ≤ 3 s, alterna plano/zoom y cierra con una idea memorable.
                *Compatible directo con Estudio → Vídeo (MP4 nativo offline) y exportación HTML5/Canvas interactiva.*
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_video_edit_agents",
            trigger = "/video-edit",
            name = "Montaje Audiovisual Multi-Agente",
            category = "Video/Guion",
            description = "Orquesta edición reproducible con FFmpeg, HyperFrames, Remotion, MoviePy, subtítulos, voiceover y exportación vertical/horizontal.",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Patrón iamaanahmad/agents-video-editing-skills",
            license = "Open",
            compatibility = "Estudio Nativo + Receta PC (FFmpeg/OTIO)",
            markdownBody = """
                ---
                name: Montaje Audiovisual Multi-Agente
                category: Video/Guion
                ---
                # Pipeline de Edición Audiovisual (/video-edit)
                Organiza cualquier producción en 5 etapas reproducibles:
                1. **Guion y tiempos:** tabla `Escena | Inicio–Fin | Plano | Voz en off | Subtítulo (≤ 2 líneas)`.
                2. **Audio y mezcla:** voz normalizada, música de fondo atenuada bajo narración (ducking), pausas naturales.
                3. **Montaje dual:** entrega parámetros para `9:16` (Shorts/Reels) y `16:9` (YouTube).
                4. **Exportación:** archivo `.otio` (Kdenlive/OpenShot), subtítulos `.srt` y receta FFmpeg verificable.
                5. **Control de calidad:** verifica sincronía, ortografía de nombres propios, licencias y aprobación humana final.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_comfy_plan",
            trigger = "/comfy-plan",
            name = "Arquitecto ComfyUI (Workflows)",
            category = "Video/Guion",
            description = "Planifica flujos nodales reproducibles de imagen, consistencia de personajes, escalado y vídeo sin improvisar prompts (Comfy-Org MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Patrón Comfy-Org/comfy-skills (MIT)",
            license = "MIT",
            compatibility = "Solo texto · Compatible con ComfyUI en PC",
            markdownBody = """
                ---
                name: Arquitecto ComfyUI
                category: Video/Guion
                license: MIT
                ---
                # Planificador ComfyUI (/comfy-plan)
                Entrega un plan limpio listo para montar en ComfyUI o en el Estudio de Enoc:
                1. **Objetivo visual y relación de aspecto** (con etiqueta de procedencia si es recreación IA).
                2. **Modelo recomendado según licencia y hardware** (priorizar `FLUX.1 schnell` Apache-2.0 sobre `dev` no comercial; no sugerir modelos >24 GB sin GPU dedicada).
                3. **Cadena de nodos lógica:** `Prompt + Estilo → Sampler/Seed fija → Referencia/Control → Recorte (BiRefNet) o Escalado (Real-ESRGAN) → Export`.
                4. **Ficha de consistencia:** paleta, vestuario, iluminación y seed sugerida para mantener identidad entre escenas.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_canva_design",
            trigger = "/canva-design",
            name = "Director Visual (Miniaturas & Carruseles)",
            category = "Diseño",
            description = "Estructura miniaturas, carruseles, flyers y vídeos breves con jerarquía clara y control de calidad visual (canva-sdks/canva-skills).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Patrón canva-sdks/canva-skills",
            license = "Open",
            compatibility = "Solo texto · Aplicable a Canva o Estudio Enoc",
            markdownBody = """
                ---
                name: Director Visual Canva Skills
                category: Diseño
                ---
                # Guía de Diseño Editorial (/canva-design)
                Para cada pieza (miniatura 16:9, carrusel 4:5, flyer o portada):
                1. **Jerarquía en 3 niveles:** titular de impacto (máx. 5 palabras), subtítulo de apoyo y sello discreto.
                2. **Paleta y contraste:** 1 fondo dominante, 1 color neutro legible y 1 acento único (dorado/coral/cian).
                3. **Composición segura:** márgenes amplios (10%), foco visual único, cero saturación de texto.
                4. **Revisión de calidad:** legibilidad en pantalla de móvil pequeña, coherencia con la marca y licencia de imágenes.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hyperframes",
            trigger = "/hyperframes",
            name = "Compositor HyperFrames (HTML → MP4)",
            category = "Video/Guion",
            description = "Diseña escenas deterministas HTML/CSS/JS con títulos, transiciones, subtítulos, mapas y gráficos (heygen-com/hyperframes Apache-2.0).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Patrón heygen-com/hyperframes (Apache-2.0)",
            license = "Apache-2.0",
            compatibility = "Estudio HTML5/Canvas + HyperFrames en PC",
            markdownBody = """
                ---
                name: Compositor HyperFrames
                category: Video/Guion
                license: Apache-2.0
                ---
                # Bloques HyperFrames (/hyperframes)
                Separa la composición determinista (HTML/CSS/JS) de la generación de medios:
                1. **Estructura de capas:** fondo → gráfico/mapa/tarjeta → titular → subtítulo → barra de progreso.
                2. **Timeline exacta en segundos:** cada bloque declara `startSec`, `durationSec`, curva de entrada/salida y transición.
                3. **Identidad constante:** reutiliza variables CSS de color, tipografía y márgenes seguros.
                4. **Exportación:** usa **Estudio → Exportar HTML5/Canvas** o el `hyperframes_manifest.json` incluido en el paquete ZIP híbrido.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_higgsfield_flow",
            trigger = "/higgsfield-flow",
            name = "Flujo Cinematográfico Repetible",
            category = "Video/Guion",
            description = "Convierte ideas audiovisuales en secuencias de planos, cámara, luz y prompts repetibles con control humano (higgsfield-ai/skills).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Patrón higgsfield-ai/skills",
            license = "Open",
            compatibility = "Solo texto · Sin APIs de pago requeridas",
            markdownBody = """
                ---
                name: Flujo Cinematográfico Repetible
                category: Video/Guion
                ---
                # Dirección Cinematográfica (/higgsfield-flow)
                Para cada toma clave define:
                1. **Encuadre y óptica:** plano (general, medio, detalle) y movimiento suave (`zoom in`, `paneo lento`, `estático`).
                2. **Atmósfera y luz:** fuente de luz, temperatura de color y hora del día.
                3. **Continuidad narrativa:** qué elemento visual enlaza la toma actual con la siguiente.
                4. **Etiqueta de rigor:** indica si el plano es archivo histórico real, ilustración artística o recreación generada por IA.
            """.trimIndent(),
        ),
        // ---- Disciplina de Agente (patrón affaan-m/ECC · MIT, solo texto) ----
        EnocSkill(
            id = "enoc_ecc_search_first",
            trigger = "/search-first",
            name = "Buscar Antes de Construir (ECC)",
            category = "Investigación",
            description = "Investiga herramientas, librerías, skills o fuentes abiertas existentes antes de diseñar o escribir una solución desde cero (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en affaan-m/ECC (MIT · solo texto)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Buscar Antes de Construir
                category: Investigación
                license: MIT
                ---
                # Protocolo Search-First (/search-first)
                Antes de crear algo nuevo o reinventar una solución, ejecuta este orden:
                1. **Revisa lo local primero:** comprueba qué skills, notas, proyectos o herramientas ya existen dentro de Enoc.
                2. **Busca estándares abiertos:** identifica repositorios oficiales, APIs gratuitas o plantillas mantenidas (verifica licencia y coste real).
                3. **Compara en 3 opciones:** *Reutilizar tal cual*, *Adaptar una pieza ligera*, o *Construir desde cero* (solo si no existe alternativa viable).
                4. **Cierre claro:** recomienda la ruta de menor fricción y mayor seguridad antes de pasar a la acción.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_ecc_learn_pattern",
            trigger = "/aprender-patron",
            name = "Aprendizaje Continuo de Sesión (ECC)",
            category = "Análisis",
            description = "Extrae lecciones, errores evitables y patrones reutilizables al final de una tarea para reforzar la memoria de Enoc (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en affaan-m/ECC continuous-learning-v2 (MIT)",
            license = "MIT",
            compatibility = "agentskills.io · compatible con Harness de Enoc",
            markdownBody = """
                ---
                name: Aprendizaje Continuo de Sesión
                category: Análisis
                license: MIT
                ---
                # Destilador de Patrones (/aprender-patron)
                A partir de la conversación o tarea recién terminada, resume únicamente lecciones reutilizables (sin guardar secretos ni datos personales):
                1. **Qué funcionó:** paso, estructura o fuente que dio el mejor resultado.
                2. **Error a evitar:** fallo, confusión o callejón sin salida detectado.
                3. **Regla reusable (1–2 líneas):** escrita como *«Cuando ocurra X, haz Y»*.
                4. **Confianza sugerida:** *Alta / Media / Baja* según si ya se repitió o es primera observación.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_ecc_audit_plan",
            trigger = "/auditar-plan",
            name = "Auditoría de Plan y Riesgos (ECC)",
            category = "Análisis",
            description = "Revisa cualquier plan antes de ejecutarlo: alcance, permisos, licencias, fuentes, respaldos y criterio de verificación (MIT).",
            source = SkillSource.BUNDLED_ES,
            attribution = "Enoc · Inspirado en affaan-m/ECC (MIT · solo texto)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: Auditoría de Plan y Riesgos
                category: Análisis
                license: MIT
                ---
                # Checklist Pre-Ejecución (/auditar-plan)
                Antes de aprobar una tarea compleja, publicación o cambio importante, revisa estos 5 puntos:
                1. **Objetivo único:** ¿cada paso aporta al resultado pedido o hay relleno innecesario?
                2. **Privacidad y permisos:** ¿expone tokens, datos privados o requiere más permisos de los necesarios?
                3. **Coste y licencias:** ¿es realmente gratuito y apto para el uso previsto?
                4. **Plan B si falla:** ¿existe respaldo local o forma simple de revertir?
                5. **Cómo verificar el éxito:** define 1–3 pruebas concretas para dar la tarea por terminada.
            """.trimIndent(),
        ),
        // ---- 12 Skills Especializadas de Investigación Histórica & Rigor Documental ----
        EnocSkill(
            id = "enoc_hist_research_plan",
            trigger = "/research-plan",
            name = "Plan de Investigación",
            category = "Inv. Histórica",
            description = "Diseña preguntas de investigación, alcance, hipótesis y metodología verificable antes de buscar fuentes.",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: research-plan
                category: Inv. Histórica
                version: 1.0
                ---
                # /research-plan — Planificación de investigación
                - **Alcance:** delimitar tema, época, lugar, personajes y criterios de evidencia.
                - **Disparadores:** al iniciar un dossier, capítulo o estudio nuevo.
                - **Entradas:** pregunta central y restricciones (idioma, profundidad, plazo).
                - **Pasos:** 1) Formula 3–5 subpreguntas comprobables; 2) Clasifica qué fuentes primarias y secundarias se requieren; 3) Define riesgos de sesgo o atribución; 4) Establece el entregable esperado.
                - **Formato:** Objetivo · Subpreguntas · Fuentes objetivo · Riesgos · Criterios de cierre.
                - **Límites/Prohibiciones:** No dar conclusiones ni fechas por sentadas antes de consultar fuentes; una skill no concede permisos externos.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hist_source_discovery",
            trigger = "/source-discovery",
            name = "Descubrimiento de Fuentes",
            category = "Inv. Histórica",
            description = "Mapea repositorios, índices académicos y archivos pertinentes según el tema antes de extraer datos.",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: source-discovery
                category: Inv. Histórica
                version: 1.0
                ---
                # /source-discovery — Descubrimiento de fuentes y repositorios
                - **Alcance:** seleccionar dónde buscar (OpenAlex, Crossref, Internet Archive, Library of Congress, OpenAIRE, Google Books, Zotero).
                - **Pasos:** 1) Propón términos en español, inglés y variantes históricas; 2) Asigna qué repositorio cubre mejor cada ángulo; 3) Señala si el acceso esperado es texto completo o solo metadato.
                - **Formato:** Tabla `Repositorio | Términos de búsqueda | Tipo de documento | Estado de acceso`.
                - **Prohibiciones:** No confundir un enlace de catálogo con haber leído la obra.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hist_primary_hunt",
            trigger = "/primary-source-hunt",
            name = "Caza de Fuentes Primarias",
            category = "Inv. Histórica",
            description = "Prioriza testimonios originales, ediciones antiguas, cartas, actas y manuscritos frente a citas de segunda mano.",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: primary-source-hunt
                category: Inv. Histórica
                version: 1.0
                ---
                # /primary-source-hunt — Búsqueda de fuentes primarias
                - **Alcance:** distinguir documento original, edición crítica, traducción, facsímil digital (IIIF) y estudio secundario.
                - **Pasos:** 1) Identifica la obra o carta más cercana al hecho; 2) Busca institución custodiante, signatura o manifiesto IIIF; 3) Compara qué partes se transmiten por cita indirecta; 4) Registra la edición consultada.
                - **Formato:** Lista priorizada con `Tipo de evidencia | Institución | Identificador/URL | Qué confirma realmente`.
                - **Prohibiciones:** No presentar un resumen web o blog moderno como fuente primaria.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hist_source_card",
            trigger = "/source-card",
            name = "Ficha Documental Dublin Core",
            category = "Inv. Histórica",
            description = "Genera fichas normalizadas (título, autor, fecha, custodiante, DOI/URL, idioma, derechos y disponibilidad).",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: source-card
                category: Inv. Histórica
                version: 1.0
                ---
                # /source-card — Ficha documental (Dublin Core)
                - **Campos obligatorios:** Título · Autor/Entidad · Fecha · Fecha de consulta · Institución/Repositorio · Identificador/DOI/URL · Tipo de fuente · Edición/Versión · Idioma · Disponibilidad de texto completo · Derechos/Licencia · Notas de autenticidad.
                - **Regla:** Deja explícitamente `No disponible / Por verificar` cuando falte un dato. Jamás inventes páginas, editoriales ni DOI.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hist_claim_evidence",
            trigger = "/claim-evidence-map",
            name = "Mapa Afirmación ↔ Evidencia",
            category = "Inv. Histórica",
            description = "Vincula cada proposición importante con su fuente, ubicación exacta, tipo de evidencia y estado de verificación.",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: claim-evidence-map
                category: Inv. Histórica
                version: 1.0
                ---
                # /claim-evidence-map — Relación Afirmación ↔ Fuente
                - **Pasos:** 1) Separa el borrador en afirmaciones atómicas; 2) Enlaza cada una con la fuente concreta y su ubicación (página, folio, capítulo, sección); 3) Clasifica la evidencia (`Directa | Indirecta | Contextual | Interpretativa`); 4) Asigna estado (`Verificada | Parcial | Pendiente | Cuestionada`).
                - **Formato:** Tabla `Afirmación | Fuente | Ubicación | Evidencia | Estado | Observaciones`.
                - **Prohibiciones:** No dar por verificada una afirmación solo porque se repite en varias fuentes derivadas.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hist_citation_verify",
            trigger = "/citation-verification",
            name = "Verificación de Citas y DOI",
            category = "Inv. Histórica",
            description = "Audita referencias, enlaces, títulos, autores y DOI contrastándolos contra Crossref y OpenAlex.",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: citation-verification
                category: Inv. Histórica
                version: 1.0
                ---
                # /citation-verification — Comprobación de citas y DOI
                - **Pasos:** 1) Extrae todas las referencias y DOI; 2) Comprueba formato y existencia (usa el verificador DOI en Biblioteca Viva); 3) Contrasta título, autores y año entre Crossref y OpenAlex; 4) Marca `Confirmada / Diferencias / No encontrada / Sin DOI (fuente histórica)`.
                - **Límite:** La ausencia de DOI no invalida un libro o manuscrito antiguo.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hist_contradiction_audit",
            trigger = "/contradiction-audit",
            name = "Auditoría de Contradicciones",
            category = "Inv. Histórica",
            description = "Detecta desacuerdos de fechas, cifras, lugares, nombres o interpretaciones entre fuentes.",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: contradiction-audit
                category: Inv. Histórica
                version: 1.0
                ---
                # /contradiction-audit — Análisis de contradicciones
                - **Pasos:** 1) Confronta las afirmaciones entre fuentes primarias y secundarias; 2) Enumera discrepancias en fechas, lugares, números o citas; 3) Evalúa posibles causas (edición, calendario, traducción, OCR o sesgo); 4) No armonices a la fuerza: expón el desacuerdo con transparencia.
                - **Formato:** `Punto en disputa | Fuente A | Fuente B | Hipótesis explicativa | Qué resolvería la duda`.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hist_attribution_check",
            trigger = "/historical-attribution-check",
            name = "Atribución y Cronología",
            category = "Inv. Histórica",
            description = "Verifica autorías dudosas, citas apócrifas, ediciones y coherencia cronológica (calendarios/años).",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: historical-attribution-check
                category: Inv. Histórica
                version: 1.0
                ---
                # /historical-attribution-check — Autorías y cronologías
                - **Pasos:** 1) Rastrea la atribución más antigua documentada de cada frase o texto; 2) Alerta posibles atribuciones tardías o apócrifas; 3) Verifica coherencia entre fechas de nacimiento, obra, muerte y calendario (juliano/gregoriano).
                - **Prohibiciones:** No atribuir frases célebres sin señalar la edición/volumen donde constan.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hist_rights_check",
            trigger = "/rights-provenance-check",
            name = "Derechos y Licencias",
            category = "Inv. Histórica",
            description = "Revisa licencias, dominio público, permisos de voz/imagen y condiciones de uso comercial antes de publicar.",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: rights-provenance-check
                category: Inv. Histórica
                version: 1.0
                ---
                # /rights-provenance-check — Derechos, licencias y procedencia
                - **Pasos:** 1) Separa licencia del código, de los pesos del modelo, de la fuente histórica y de cada imagen/voz/música; 2) Señala si permite uso comercial o exige atribución (CC-BY / CC-BY-NC / Apache / MIT); 3) Marca imágenes generadas o restauradas para que no se confundan con fotografías históricas reales.
                - **Prohibiciones:** No autorizar clonación de voz ni publicación sin consentimiento y revisión humana.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hist_bibliography_audit",
            trigger = "/bibliography-audit",
            name = "Auditoría de Bibliografía",
            category = "Inv. Histórica",
            description = "Limpia duplicados, completa metadatos faltantes y prepara exportaciones limpias en BibTeX, RIS o CSL JSON.",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: bibliography-audit
                category: Inv. Histórica
                version: 1.0
                ---
                # /bibliography-audit — Auditoría bibliográfica
                - **Pasos:** 1) Detecta referencias duplicadas o incompletas; 2) Normaliza autor, año, título, editorial/revista, DOI/URL y fecha de consulta; 3) Indica qué entradas se leyeron completas frente a solo metadato; 4) Entrega salida lista para Zotero (BibTeX / RIS / CSL JSON).
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hist_research_report",
            trigger = "/research-report",
            name = "Informe Documentado (STORM)",
            category = "Inv. Histórica",
            description = "Redacta informes completos con múltiples perspectivas, citas trazables y sección explícita de vacíos.",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: research-report
                category: Inv. Histórica
                version: 1.0
                ---
                # /research-report — Informe final documentado
                - **Estructura:** 1) Resumen ejecutivo y calidad de fuentes; 2) Perspectiva histórica y primarias; 3) Hallazgos técnicos/actuales; 4) Contradicciones y debates; 5) Vacíos pendientes; 6) Bibliografía etiquetada `[TEXTO LEÍDO]` vs `[SOLO METADATO/RESUMEN]`.
                - **Criterio de calidad:** Claridad editorial sin inventar datos faltantes.
            """.trimIndent(),
        ),
        EnocSkill(
            id = "enoc_hist_repo_security",
            trigger = "/repo-security-review",
            name = "Revisión de Seguridad de Repositorios",
            category = "Inv. Histórica",
            description = "Evalúa cualquier repo o Skill externa (licencia, scripts, red, permisos, secretos) antes de integrarla.",
            source = SkillSource.HISTORICAL_RESEARCH,
            attribution = "Enoc · Investigación Histórica (solo texto · offline)",
            license = "MIT",
            compatibility = "agentskills.io · solo texto",
            markdownBody = """
                ---
                name: repo-security-review
                category: Inv. Histórica
                version: 1.0
                ---
                # /repo-security-review — Auditoría de repositorios y Skills
                - **Checklist (11 puntos):** Propietario original · README oficial · LICENSE/SECURITY · Versión/commit exacto · Scripts ejecutables · Dependencias/instaladores · Conexiones de red · Acceso a archivos · Lectura de secretos/env · Requisitos de shell/Docker/privilegios · Prueba aislada previa.
                - **Prohibiciones:** Nunca recomendar `curl | sh` ni `irm | iex` sin inspección previa; distinguir texto legible de código ejecutable.
            """.trimIndent(),
        ),
    )
}

