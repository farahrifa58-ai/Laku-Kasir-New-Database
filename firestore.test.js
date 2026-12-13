const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_123";
const BOB_UID = "bob_other_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validStoreSettings(userId) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    storeName: "Kopi Rafline",
    ownerName: "Rafline",
    address: "Jl. Merdeka 10",
    phone: "08123456789",
    operatingHours: "08:00 - 22:00",
    receiptNotes: "Terima kasih!",
    storeIconKey: "default_logo",
    storeIconBgColor: 0xff16a34a,
    showStoreNameOnReceipt: true,
    showStoreLogoOnReceipt: true,
    showCashierNameOnReceipt: true,
    showStoreAddressOnReceipt: true,
    showStorePhoneOnReceipt: true,
    showCustomerNameOnReceipt: true,
    showOperatingHoursOnReceipt: true,
    receiptPrefix: "LK",
    ppnMode: "manual",
    defaultPpnRate: 11.0,
    discountMode: "manual",
    defaultDiscountValue: 0.0,
    paperSize: "58mm",
    themeMode: "light",
    language: "id",
    currencyCode: "IDR",
    ownerPinHash: "abcd1234hash",
    kasirShowDashboard: false,
    kasirShowExpenses: true,
    catalogSeeded: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validProduct(userId, syncId) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    syncId,
    name: "Es Kopi Susu Gula Aren",
    category: "Makanan & Minuman",
    unit: "pcs",
    barcode: "CAFE-01",
    costPrice: 7500,
    sellingPrice: 18000,
    stock: 45,
    unlimitedStock: false,
    minStockAlert: 8,
    supplierName: "PT Kopi Nusantara Roastery",
    supplierPhone: "081234567801",
    imageKey: "res:img_cafe_kopi_susu",
    displayOrder: 0,
    clientCreatedAt: Date.now() - 5000,
    createdAt: now,
    updatedAt: now,
  };
}

function validTransaction(userId, syncId) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    syncId,
    transactionCode: "LK-20261202-101",
    txTimestamp: Date.now() - 2000,
    subtotal: 36000,
    discount: 0,
    discountNote: "",
    ppnRate: 0,
    ppnAmount: 0,
    total: 36000,
    paymentMethod: "Kasbon",
    cashReceived: 36000,
    changeAmount: 0,
    customerName: "Budi",
    customerPhone: "081234567",
    paid: false,
    items: [
      {
        productId: 1,
        productName: "Es Kopi Susu Gula Aren",
        category: "Makanan & Minuman",
        unit: "pcs",
        costPrice: 7500,
        sellingPrice: 18000,
        quantity: 2,
        subtotal: 36000,
      },
    ],
    createdAt: now,
    updatedAt: now,
  };
}

function validExpense(userId, syncId) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    syncId,
    title: "Beli Es Batu",
    category: "Operasional",
    amount: 25000,
    expenseTimestamp: Date.now() - 2000,
    note: "Es kristal 2 karung",
    createdAt: now,
    updatedAt: now,
  };
}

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

test("Unauthenticated access is denied on all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("products").get()
  );
  await assertFails(
    unauth
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("store")
      .set(validStoreSettings(ALICE_UID))
  );
});

test("Same-account owner sync: settings create, partial update, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceSettingsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("store");

  await assertSucceeds(aliceSettingsRef.set(validStoreSettings(ALICE_UID)));
  await assertSucceeds(
    aliceSettingsRef.update({
      kasirShowDashboard: true,
      kasirShowExpenses: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt cannot be mutated
  await assertFails(
    aliceSettingsRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot read or write Alice's store settings
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("store")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("store")
      .update({
        kasirShowDashboard: false,
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("Products: create, stock update, full update, list, delete, and ghost-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const prodRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("products")
    .doc("cafe_01");

  await assertSucceeds(prodRef.set(validProduct(ALICE_UID, "cafe_01")));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").get()
  );
  await assertSucceeds(
    prodRef.update({
      stock: 43,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    prodRef.update({
      displayOrder: 3,
      updatedAt: new Date(Date.now() - 750),
    })
  );
  await assertSucceeds(
    prodRef.update({
      name: "Es Kopi Aren Spesial",
      sellingPrice: 19000,
      imageKey: "data:image/jpeg;base64," + "A".repeat(4096),
      displayOrder: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field `id` or negative stock
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("bad_01")
      .set({ ...validProduct(ALICE_UID, "bad_01"), id: "bad_01" })
  );
  await assertFails(
    prodRef.update({
      stock: -2,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Bob cannot delete Alice's product
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("cafe_01")
      .delete()
  );
});

test("Transactions & Expenses: create, Kasbon mark paid, and update guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const txRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions")
    .doc("tx_uuid_1");

  await assertSucceeds(txRef.set(validTransaction(ALICE_UID, "tx_uuid_1")));
  await assertSucceeds(
    txRef.update({
      paid: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Cannot alter total retroactively
  await assertFails(
    txRef.update({
      total: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  const expRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("expenses")
    .doc("exp_uuid_1");

  await assertSucceeds(expRef.set(validExpense(ALICE_UID, "exp_uuid_1")));
  await assertSucceeds(
    expRef.update({
      amount: 30000,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
