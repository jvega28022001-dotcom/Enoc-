package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.io.File

data class OssuCourse(
    val id: String,
    val stage: String,
    val title: String,
    val provider: String,
    val durationLabel: String,
    val effortLabel: String,
    val officialUrl: String,
    val summaryEs: String,
    val studyPromptEs: String,
)

data class OssuProgressState(
    val completedCourseIds: Set<String> = emptySet(),
) {
    val completedCount: Int get() = completedCourseIds.size
    val totalCount: Int get() = OssuCurriculumCatalog.courses.size
    val completionFraction: Float
        get() = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount.toFloat()
}

/**
 * Offline-first tracker mirroring the Open Source Society University (OSSU)
 * Computer Science curriculum (`ossu/computer-science`, MIT License).
 * Persists completed course IDs strictly on-device in JSON.
 */
class OssuCurriculumStore(private val context: Context) {

    private val storageFile: File
        get() = File(context.filesDir, "enoc_ossu_progress_v1.json")

    private val _state = MutableStateFlow(OssuProgressState(completedCourseIds = loadCompleted()))
    val state: StateFlow<OssuProgressState> = _state.asStateFlow()

    fun toggleCompleted(courseId: String) {
        val current = _state.value.completedCourseIds.toMutableSet()
        if (!current.add(courseId)) {
            current.remove(courseId)
        }
        _state.value = OssuProgressState(completedCourseIds = current)
        persistCompleted(current)
    }

    fun resetProgress() {
        _state.value = OssuProgressState(completedCourseIds = emptySet())
        persistCompleted(emptySet())
    }

    private fun loadCompleted(): Set<String> {
        if (!storageFile.exists()) return emptySet()
        return runCatching {
            val arr = JSONArray(storageFile.readText())
            buildSet {
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (id.isNotBlank()) add(id)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun persistCompleted(ids: Set<String>) {
        runCatching {
            val arr = JSONArray()
            ids.sorted().forEach { arr.put(it) }
            storageFile.writeText(arr.toString())
        }
    }
}

object OssuCurriculumCatalog {
    const val REPO_URL = "https://github.com/ossu/computer-science"

    val stages: List<String> = listOf(
        "Todas",
        "Intro CS",
        "Programación",
        "Matemáticas",
        "Herramientas",
        "Sistemas",
        "Teoría",
        "Seguridad",
        "Aplicaciones",
        "Ética",
        "Avanzado",
        "Capstone",
    )

    val courses: List<OssuCourse> = listOf(
        // Intro CS
        OssuCourse(
            id = "ossu_cs50p",
            stage = "Intro CS",
            title = "CS50's Intro to Programming with Python",
            provider = "Harvard",
            durationLabel = "10 sem",
            effortLabel = "3–9 h/sem",
            officialUrl = "https://cs50.harvard.edu/python/",
            summaryEs = "Prerrequisito práctico: variables, funciones, bucles, excepciones, pruebas unitarias y POO en Python.",
            studyPromptEs = "/ossu Explícame los fundamentos de Python de CS50P con ejercicios progresivos y una mini-prueba al final.",
        ),
        OssuCourse(
            id = "ossu_cs50x",
            stage = "Intro CS",
            title = "CS50x: Introduction to Computer Science",
            provider = "Harvard",
            durationLabel = "12 sem",
            effortLabel = "6–18 h/sem",
            officialUrl = "https://cs50.harvard.edu/x/",
            summaryEs = "Panorama riguroso de Ciencias de la Computación: C, memoria, algoritmos, estructuras de datos, SQL, HTML/CSS/JS y Python.",
            studyPromptEs = "/ossu Guía de estudio semana a semana para CS50x (C, punteros, estructuras de datos y web).",
        ),
        OssuCourse(
            id = "ossu_mit_60001",
            stage = "Intro CS",
            title = "Intro to CS and Programming in Python (6.0001)",
            provider = "MIT",
            durationLabel = "9 sem",
            effortLabel = "15 h/sem",
            officialUrl = "https://ocw.mit.edu/courses/6-0001-introduction-to-computer-science-and-programming-in-python-fall-2016/",
            summaryEs = "Pensamiento computacional, recursión, complejidad algorítmica básica, depuración y programación orientada a objetos.",
            studyPromptEs = "/ossu Enséñame recursión, búsqueda binaria y complejidad Big-O usando ejemplos de MIT 6.0001.",
        ),

        // Core Programming
        OssuCourse(
            id = "ossu_spd",
            stage = "Programación",
            title = "Systematic Program Design",
            provider = "UBC",
            durationLabel = "13 sem",
            effortLabel = "8–10 h/sem",
            officialUrl = "https://online-learning.harvard.edu/course/systematic-program-design",
            summaryEs = "Método sistemático para diseñar programas limpios a partir de datos, abstracción y pruebas.",
            studyPromptEs = "/ossu Muéstrame la receta de diseño sistemático de funciones y datos con ejemplos claros.",
        ),
        OssuCourse(
            id = "ossu_pl_abc",
            stage = "Programación",
            title = "Programming Languages (Partes A, B y C)",
            provider = "Univ. of Washington",
            durationLabel = "11 sem",
            effortLabel = "4–8 h/sem",
            officialUrl = "https://www.coursera.org/learn/programming-languages",
            summaryEs = "Compara paradigmas funcional, dinámico y orientado a objetos usando ML, Racket y Ruby.",
            studyPromptEs = "/ossu Compara programación funcional (inmutabilidad, closures) frente a orientada a objetos con ejemplos.",
        ),
        OssuCourse(
            id = "ossu_ood",
            stage = "Programación",
            title = "Object-Oriented Design & Architecture",
            provider = "Univ. of Alberta",
            durationLabel = "8 sem",
            effortLabel = "4 h/sem",
            officialUrl = "https://www.coursera.org/learn/object-oriented-design",
            summaryEs = "Principios SOLID, patrones de diseño, UML y arquitectura limpia de software mantenible.",
            studyPromptEs = "/ossu Explícame los 5 principios SOLID y 3 patrones de diseño esenciales con código Kotlin/Java.",
        ),

        // Core Math
        OssuCourse(
            id = "ossu_calc_1",
            stage = "Matemáticas",
            title = "Calculus 1A / 1B / 1C (Differentiation & Integration)",
            provider = "MIT",
            durationLabel = "36 sem",
            effortLabel = "6–10 h/sem",
            officialUrl = "https://openlearninglibrary.mit.edu/courses/course-v1:MITx+18.01.1x+2T2019/about",
            summaryEs = "Derivadas, integrales, series de Taylor y su aplicación directa en modelado, física e IA.",
            studyPromptEs = "/ossu Repasemos derivadas, regla de la cadena y gradiente explicados de forma intuitiva para IA.",
        ),
        OssuCourse(
            id = "ossu_discrete_math",
            stage = "Matemáticas",
            title = "Mathematics for Computer Science (6.042J)",
            provider = "MIT",
            durationLabel = "13 sem",
            effortLabel = "5 h/sem",
            officialUrl = "https://openlearninglibrary.mit.edu/courses/course-v1:MITx+6.042J+2T2019/about",
            summaryEs = "Lógica, demostraciones, inducción, grafos, combinatoria, aritmética modular y probabilidad discreta.",
            studyPromptEs = "/ossu Explícame inducción matemática, grafos y probabilidad discreta con ejemplos prácticos de CS.",
        ),

        // CS Tools
        OssuCourse(
            id = "ossu_missing_sem",
            stage = "Herramientas",
            title = "The Missing Semester of Your CS Education",
            provider = "MIT",
            durationLabel = "2 sem",
            effortLabel = "12 h/sem",
            officialUrl = "https://missing.csail.mit.edu/",
            summaryEs = "Terminal Linux/shell, Git profundo, editores, depuración, profiling, seguridad básica y automatización.",
            studyPromptEs = "/ossu Dame un taller práctico de shell Unix, pipes, Git y depuración al estilo Missing Semester.",
        ),

        // Core Systems
        OssuCourse(
            id = "ossu_nand2tetris",
            stage = "Sistemas",
            title = "Nand to Tetris (Partes I y II)",
            provider = "Hebrew Univ.",
            durationLabel = "12 sem",
            effortLabel = "5–10 h/sem",
            officialUrl = "https://www.nand2tetris.org/",
            summaryEs = "Construye una computadora moderna desde compuertas NAND hasta CPU, ensamblador, VM, compilador y OS.",
            studyPromptEs = "/ossu Explícame cómo se pasa de compuertas lógicas NAND a una ALU, CPU y lenguaje ensamblador.",
        ),
        OssuCourse(
            id = "ossu_ostep",
            stage = "Sistemas",
            title = "Operating Systems: Three Easy Pieces",
            provider = "Univ. of Wisconsin",
            durationLabel = "12 sem",
            effortLabel = "6–10 h/sem",
            officialUrl = "https://pages.cs.wisc.edu/~remzi/OSTEP/",
            summaryEs = "Virtualización (procesos, memoria virtual), concurrencia (hilos, locks, semáforos) y persistencia (archivos).",
            studyPromptEs = "/ossu Explícame procesos vs hilos, condiciones de carrera, paginación y sistemas de archivos.",
        ),
        OssuCourse(
            id = "ossu_networking",
            stage = "Sistemas",
            title = "Computer Networking: A Top-Down Approach",
            provider = "Kurose & Ross",
            durationLabel = "8 sem",
            effortLabel = "4–12 h/sem",
            officialUrl = "https://gaia.cs.umass.edu/kurose_ross/index.php",
            summaryEs = "Capas HTTP, DNS, TCP/UDP, enrutamiento IP, TLS y cómo viaja realmente un paquete por Internet.",
            studyPromptEs = "/ossu Hazme un recorrido paso a paso de lo que ocurre desde que escribo una URL hasta recibir HTTP/TLS.",
        ),

        // Core Theory
        OssuCourse(
            id = "ossu_algo_stanford",
            stage = "Teoría",
            title = "Algorithms Specialization (Roughgarden)",
            provider = "Stanford",
            durationLabel = "16 sem",
            effortLabel = "4–8 h/sem",
            officialUrl = "https://www.coursera.org/specializations/algorithms",
            summaryEs = "Divide y vencerás, grafos (BFS/DFS/Dijkstra), greedy, programación dinámica y problemas NP-completos.",
            studyPromptEs = "/ossu Enséñame programación dinámica y Dijkstra con analogías claras y un problema resuelto paso a paso.",
        ),

        // Core Security
        OssuCourse(
            id = "ossu_security",
            stage = "Seguridad",
            title = "Cybersecurity Fundamentals & Secure Coding",
            provider = "RIT / UC Davis",
            durationLabel = "12 sem",
            effortLabel = "6–10 h/sem",
            officialUrl = "https://www.edx.org/learn/cybersecurity/rochester-institute-of-technology-cybersecurity-fundamentals",
            summaryEs = "Criptografía aplicada, autenticación, OWASP Top 10, prevención de inyecciones y defensa de redes.",
            studyPromptEs = "/ossu Repasemos OWASP Top 10 y cómo diseñar APIs y apps móviles seguras por defecto.",
        ),

        // Core Applications
        OssuCourse(
            id = "ossu_databases",
            stage = "Aplicaciones",
            title = "Databases: Relational, SQL & Modeling",
            provider = "Stanford",
            durationLabel = "6 sem",
            effortLabel = "8–12 h/sem",
            officialUrl = "https://www.edx.org/learn/relational-databases/stanford-university-databases-relational-databases-and-sql",
            summaryEs = "Álgebra relacional, SQL avanzado, normalización, índices, transacciones ACID y modelado de datos.",
            studyPromptEs = "/ossu Explícame índices B-Tree, normalización y transacciones ACID con ejemplos reales en SQL.",
        ),
        OssuCourse(
            id = "ossu_ml",
            stage = "Aplicaciones",
            title = "Machine Learning Specialization",
            provider = "DeepLearning.AI / Stanford",
            durationLabel = "9 sem",
            effortLabel = "4–6 h/sem",
            officialUrl = "https://www.coursera.org/specializations/machine-learning-introduction",
            summaryEs = "Regresión, clasificación, árboles, redes neuronales, aprendizaje no supervisado y buenas prácticas ML.",
            studyPromptEs = "/ossu Explícame descenso de gradiente, overfitting y cómo funciona una red neuronal desde cero.",
        ),
        OssuCourse(
            id = "ossu_se",
            stage = "Aplicaciones",
            title = "Software Engineering: Introduction",
            provider = "UBC",
            durationLabel = "6 sem",
            effortLabel = "8–10 h/sem",
            officialUrl = "https://www.edx.org/learn/software-engineering/university-of-british-columbia-software-engineering-introduction",
            summaryEs = "Metodologías ágiles, especificación, arquitectura, pruebas automatizadas y refactorización.",
            studyPromptEs = "/ossu Enséñame pirámide de pruebas, CI/CD y estrategias de refactorización segura en proyectos reales.",
        ),

        // Core Ethics
        OssuCourse(
            id = "ossu_ethics",
            stage = "Ética",
            title = "Ethics, Technology and Engineering & Privacy",
            provider = "TU Eindhoven",
            durationLabel = "9 sem",
            effortLabel = "2–4 h/sem",
            officialUrl = "https://www.coursera.org/learn/ethics-technology-engineering",
            summaryEs = "Privacidad, sesgos algorítmicos, responsabilidad profesional y evaluación ética en sistemas de IA.",
            studyPromptEs = "/ossu Analicemos un caso real de sesgo en IA y privacidad de datos usando marcos éticos de ingeniería.",
        ),

        // Advanced CS
        OssuCourse(
            id = "ossu_linear_alg",
            stage = "Avanzado",
            title = "Essence of Linear Algebra / MIT 18.06",
            provider = "MIT / 3Blue1Brown",
            durationLabel = "14 sem",
            effortLabel = "8–12 h/sem",
            officialUrl = "https://ocw.mit.edu/courses/18-06-linear-algebra-spring-2010/",
            summaryEs = "Vectores, matrices, transformaciones, eigenvectores y SVD: el idioma matemático de los LLMs.",
            studyPromptEs = "/ossu Explícame multiplicación de matrices, producto punto y embeddings de LLMs de forma visual.",
        ),
        OssuCourse(
            id = "ossu_compilers",
            stage = "Avanzado",
            title = "Compilers & Theory of Computation",
            provider = "Stanford / UC Davis",
            durationLabel = "9 sem",
            effortLabel = "6–8 h/sem",
            officialUrl = "https://www.edx.org/learn/computer-science/stanford-university-compilers",
            summaryEs = "Análisis léxico, parsing, AST, optimización, autómatas finitos y límites de computabilidad.",
            studyPromptEs = "/ossu Muéstrame cómo un compilador transforma código fuente en tokens, AST y bytecode.",
        ),
        OssuCourse(
            id = "ossu_distributed",
            stage = "Avanzado",
            title = "Distributed Systems (6.824)",
            provider = "MIT",
            durationLabel = "12 sem",
            effortLabel = "8–12 h/sem",
            officialUrl = "https://pdos.csail.mit.edu/6.824/",
            summaryEs = "MapReduce, Raft, tolerancia a fallos, replicación, consistencia eventual y sistemas a escala.",
            studyPromptEs = "/ossu Explícame el algoritmo de consenso Raft y el teorema CAP con ejemplos cotidianos.",
        ),

        // Final Project / Capstone
        OssuCourse(
            id = "ossu_capstone",
            stage = "Capstone",
            title = "Full Stack Open / Proyecto Final Integrador",
            provider = "Univ. of Helsinki / OSSU",
            durationLabel = "12 sem",
            effortLabel = "8–12 h/sem",
            officialUrl = "https://fullstackopen.com/en/",
            summaryEs = "Consolida todo el currículo construyendo y publicando un proyecto real completo de principio a fin.",
            studyPromptEs = "/ossu Ayúdame a diseñar un proyecto final integrador realista (arquitectura, hitos semanales y métricas).",
        ),
    )
}
