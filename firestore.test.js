const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_enoc_123";
const BOB_UID = "bob_enoc_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("libraryDocs").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memories").doc("m1").set({
      userId: ALICE_UID,
      title: "Test",
      content: "Unauthorized",
      category: "PREFERENCE",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("User settings: owner create, partial update, counter update, and shadow-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const settingsRef = aliceDb.collection("users").doc(ALICE_UID).collection("profile").doc("settings");

  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      aboutMe: "Investigador de historia y tecnología.",
      responseStyle: "Natural, estructurado y preciso como ChatGPT.",
      epistemologicalMode: true,
      webSearchDefault: true,
      preferredLanguage: "ES",
      totalWebSearches: 0,
      totalLibraryQueries: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial personalization update succeeds
  await assertSucceeds(
    settingsRef.update({
      aboutMe: "Director de investigación.",
      preferredLanguage: "EN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Counter update succeeds
  await assertSucceeds(
    settingsRef.update({
      totalWebSearches: 3,
      totalLibraryQueries: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read & write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("profile").doc("settings").get());

  // Shadow/ghost field rejected
  await assertFails(
    settingsRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt rejected
  await assertFails(
    settingsRef.update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Conversations and Messages: Kotlin create, update, append-only messages, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");

  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "Investigación Muse y ChatGPT",
      preview: "¿Cómo estructurar Enoc?",
      pinned: false,
      messageCount: 1,
      effortLevel: "BALANCED",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    convRef.update({
      title: "Arquitectura de Enoc",
      pinned: true,
      effortLevel: "DEEP",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Message create (with optional commandUsed omitted)
  const msgRef = convRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      role: "ASSISTANT",
      content: "Respuesta natural de Enoc con fuentes verificables.",
      usedWebSearch: true,
      modelUsed: "gemini-4-hydrogen",
      latencyMs: 840,
      citedSources: ["Informe Muse y ChatGPT"],
      createdAt: created,
    })
  );

  // Messages are append-only (update denied)
  await assertFails(msgRef.update({ content: "Tampered" }));

  // Future timestamp rejected
  await assertFails(
    convRef.collection("messages").doc("msg_future").set({
      userId: ALICE_UID,
      role: "USER",
      content: "Future",
      usedWebSearch: false,
      modelUsed: "",
      latencyMs: 0,
      citedSources: [],
      createdAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get());
});

test("Biblioteca Viva: readOnly protects source content while allowing enabledForAi and queryCount updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const docRef = aliceDb.collection("users").doc(ALICE_UID).collection("libraryDocs").doc("doc_1");

  await assertSucceeds(
    docRef.set({
      userId: ALICE_UID,
      title: "Informe Técnico Muse y ChatGPT",
      fileName: "informe_muse.pdf",
      mimeType: "application/pdf",
      category: "RESEARCH",
      content: "Resumen técnico sobre entornos persistentes y Biblioteca Viva de solo lectura.",
      wordCount: 12,
      readOnly: true,
      enabledForAi: true,
      version: 1,
      queryCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Toggle enabledForAi allowed even on readOnly doc
  await assertSucceeds(
    docRef.update({
      enabledForAi: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Increment queryCount allowed
  await assertSucceeds(
    docRef.update({
      queryCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Mutating readOnly source content is rejected!
  await assertFails(
    docRef.update({
      content: "Altered source text",
      updatedAt: new Date(Date.now() - 300),
    })
  );
});

test("Persistent Tasks: execution updates, Sentinel approval, and terminal lock on completed ONE_TIME tasks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const taskRef = aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1");

  await assertSucceeds(
    taskRef.set({
      userId: ALICE_UID,
      title: "Vigilar informe semanal",
      instruction: "Resume novedades de IA y compara fuentes.",
      taskType: "ONE_TIME",
      recurrence: "NONE",
      priority: "HIGH",
      status: "AWAITING_APPROVAL",
      requiresApproval: true,
      scheduledAtMillis: Date.now() + 3600000,
      progressPercent: 0,
      lastResult: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Sentinel approval -> COMPLETED
  await assertSucceeds(
    taskRef.update({
      status: "COMPLETED",
      progressPercent: 100,
      lastResult: "Resumen completado con citas.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: ONE_TIME task already COMPLETED cannot be modified
  await assertFails(
    taskRef.update({
      status: "PENDING",
      progressPercent: 10,
      lastResult: "Reopened",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Memories, Custom Commands, Connectors, and Audit Logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").set({
      userId: ALICE_UID,
      title: "Preferencia de tono",
      content: "Prefiero respuestas claras en español con rigor documental.",
      category: "STYLE",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("commands").doc("cmd_1").set({
      userId: ALICE_UID,
      trigger: "/auditar",
      label: "Auditoría documental",
      instruction: "Identifica hechos verificados, inferencias y omisiones.",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("connectors").doc("conn_1").set({
      userId: ALICE_UID,
      name: "Webhook Diario",
      endpointUrl: "https://api.example.com/status",
      method: "GET",
      permissionMode: "READ_ONLY",
      lastStatus: "OK 200",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  const logRef = aliceDb.collection("users").doc(ALICE_UID).collection("auditLogs").doc("log_1");
  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      actionType: "SENTINEL_APPROVAL",
      summary: "Usuario aprobó tarea persistente.",
      status: "APPROVED",
      latencyMs: 120,
      createdAt: created,
    })
  );
  // Audit logs are immutable append-only
  await assertFails(logRef.update({ status: "DENIED" }));
});

test("ProjectPages: owner CRUD, subpages, attachments, PROJECT_ACTION audit, and cross-user/shadow-field denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 5000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projectPages").get());

  const rootRef = aliceDb.collection("users").doc(ALICE_UID).collection("projectPages").doc("proj_root_1");
  await assertSucceeds(
    rootRef.set({
      userId: ALICE_UID,
      parentId: "",
      title: "Investigación Histórica 2026",
      iconName: "BOOK",
      coverTheme: "OBSIDIAN_GOLD",
      coverImagePath: "",
      status: "IN_PROGRESS",
      progressPercent: 35,
      tags: ["historia", "fuentes"],
      content: "## Objetivo\nCompilar fuentes primarias y transcripciones.",
      pinned: true,
      attachmentsJson: "[]",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Subpage creation linked via parentId
  const subRef = aliceDb.collection("users").doc(ALICE_UID).collection("projectPages").doc("proj_sub_1");
  await assertSucceeds(
    subRef.set({
      userId: ALICE_UID,
      parentId: "proj_root_1",
      title: "Transcripción Sesión 1",
      iconName: "MIC",
      coverTheme: "ROYAL_SILVER",
      coverImagePath: "",
      status: "ACTIVE",
      progressPercent: 0,
      tags: ["transcripcion"],
      content: "Notas transcritas por Enoc tras aprobación del usuario.",
      pinned: false,
      attachmentsJson: "[{\"id\":\"a1\",\"fileName\":\"resumen.pdf\"}]",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update by owner succeeds
  await assertSucceeds(
    rootRef.update({
      progressPercent: 70,
      content: "## Objetivo\nActualizado con aprobación Sentinel.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow field rejected
  await assertFails(
    rootRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read & delete rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projectPages").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projectPages").doc("proj_root_1").delete());

  // Owner delete succeeds
  await assertSucceeds(subRef.delete());

  // PROJECT_ACTION audit log succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("auditLogs").doc("log_proj_1").set({
      userId: ALICE_UID,
      actionType: "PROJECT_ACTION",
      summary: "Usuario aceptó crear subpágina en Proyectos.",
      status: "APPROVED",
      latencyMs: 320,
      createdAt: created,
    })
  );
});

