const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

test("Unauthenticated users cannot read or write any MuseCart collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/products`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/searches`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/handoffs`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/settings`).doc("muse").get());
  await assertFails(
    db.collection(`users/${ALICE_UID}/products`).doc("prod_1").set({
      userId: ALICE_UID,
      title: "Sneaky Product",
      brand: "Acme",
      asin: "B000000000",
      url: "https://www.amazon.com/dp/B000000000",
      priceText: "$19.99",
      ratingText: "4.5 stars",
      category: "Tech",
      source: "WEB_CAPTURE",
      verdict: "Good",
      bestFor: "Everyone",
      pros: ["Fast"],
      cons: ["Small"],
      museBrief: "Summary",
      userNote: "",
      targetPrice: "",
      sharedWithMuse: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Owner can list empty user-scoped subcollections and create/update SavedSearch", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/searches`).get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/products`).get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/handoffs`).get());

  const created = pastDate(5000);
  const searchRef = aliceDb.collection(`users/${ALICE_UID}/searches`).doc("search_1");
  await assertSucceeds(
    searchRef.set({
      userId: ALICE_UID,
      query: "Quiet mechanical keyboard under $120",
      summary: "Focus on gasket-mount linear switches.",
      priceGuidance: "$85 - $119",
      recommendedQueries: ["gasket mechanical keyboard silent linear mac"],
      keySpecs: ["Hot-swappable", "Bluetooth 5.1"],
      redFlags: ["Non-detachable cable"],
      museBrief: "Target 75% Mac-compatible silent board under $120.",
      sharedWithMuse: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed keys
  await assertSucceeds(
    searchRef.update({
      sharedWithMuse: true,
      updatedAt: pastDate(1000),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    searchRef.update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

test("Owner can create, update, and delete SavedProduct; shadow/future/invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(5000);
  const productRef = aliceDb.collection(`users/${ALICE_UID}/products`).doc("prod_1");

  const validPayload = {
    userId: ALICE_UID,
    title: "Keychron V1 Max Wireless Mechanical Keyboard",
    brand: "Keychron",
    asin: "B0CR123456",
    url: "https://www.amazon.com/dp/B0CR123456",
    priceText: "$94.00",
    ratingText: "4.6 / 5 (1,240 reviews)",
    category: "Keyboards",
    source: "WEB_CAPTURE",
    verdict: "Top value wireless 75% board with quiet Jupiter Red switches.",
    bestFor: "Remote Mac & Windows developers",
    pros: ["Tri-mode wireless", "Gasket mount"],
    cons: ["Plastic frame"],
    museBrief: "Recommended pick under $120.",
    userNote: "",
    targetPrice: "$85",
    sharedWithMuse: false,
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(productRef.set(validPayload));

  // Partial update matching Kotlin repository
  await assertSucceeds(
    productRef.update({
      userNote: "Wait for holiday sale",
      targetPrice: "$79",
      sharedWithMuse: true,
      updatedAt: pastDate(1000),
    })
  );

  // Shadow extra field rejected on create
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/products`).doc("prod_shadow").set({
      ...validPayload,
      isAdmin: true,
    })
  );

  // DocumentId `id` key rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/products`).doc("prod_id_leak").set({
      ...validPayload,
      id: "prod_id_leak",
    })
  );

  // Invalid enum source rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/products`).doc("prod_bad_src").set({
      ...validPayload,
      source: "UNKNOWN_SCRAPER",
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/products`).doc("prod_future").set({
      ...validPayload,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(productRef.delete());
});

test("Cross-user access to products, handoffs, and settings is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(5000);
    await db.collection(`users/${BOB_UID}/handoffs`).doc("hof_bob").set({
      userId: BOB_UID,
      title: "Bob Private Handoff",
      format: "BRIEFING",
      channel: "SHARE_SHEET",
      summary: "Bob shopping notes",
      payload: "Full packet content",
      itemCount: 1,
      status: "SENT",
      createdAt: ts,
    });
    await db.collection(`users/${BOB_UID}/settings`).doc("muse").set({
      userId: BOB_UID,
      preferredFormat: "JSON",
      deepLinkTemplate: "",
      webhookUrl: "",
      marketplace: "amazon.com",
      autoCopyOnShare: true,
      includePriceWatch: true,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/handoffs`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/handoffs`).doc("hof_bob").get());
  await assertFails(
    aliceDb.collection(`users/${BOB_UID}/handoffs`).doc("hof_bob").update({ status: "FAILED" })
  );
  await assertFails(aliceDb.collection(`users/${BOB_UID}/settings`).doc("muse").get());
});

test("Owner can create and update MuseSettings and MuseHandoff status", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate(4000);
  const settingsRef = aliceDb.collection(`users/${ALICE_UID}/settings`).doc("muse");
  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      preferredFormat: "BRIEFING",
      deepLinkTemplate: "muse://import?data={payload}",
      webhookUrl: "https://example.com/muse/hook",
      marketplace: "amazon.com",
      autoCopyOnShare: true,
      includePriceWatch: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    settingsRef.update({
      preferredFormat: "JSON",
      marketplace: "amazon.ca",
      updatedAt: pastDate(1000),
    })
  );

  const handoffRef = aliceDb.collection(`users/${ALICE_UID}/handoffs`).doc("hof_1");
  await assertSucceeds(
    handoffRef.set({
      userId: ALICE_UID,
      title: "Keyboard Shortlist",
      format: "JSON",
      channel: "WEBHOOK",
      summary: "2 items sent to Muse",
      payload: "{\"items\":[]}",
      itemCount: 2,
      status: "DELIVERED",
      createdAt: ts,
    })
  );
  await assertSucceeds(handoffRef.update({ status: "SENT" }));
  await assertFails(handoffRef.update({ payload: "tampered" }));
});
