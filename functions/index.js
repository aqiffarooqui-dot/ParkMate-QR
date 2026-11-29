const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();
const db = getFirestore();

exports.sendParkMateHighLevelAlert = onDocumentCreated(
  "publicVehicles/{token}/reports/{reportId}",
  async (event) => {
    const report = event.data && event.data.data();
    if (!report || report.category !== "HIGH_LEVEL_ALERT") return;

    const token = event.params.token;
    const throttleRef = db.collection("highAlertThrottle").doc(token);
    const now = Date.now();
    const allowed = await db.runTransaction(async (tx) => {
      const snap = await tx.get(throttleRef);
      const lastSentAt = snap.exists ? (snap.get("lastSentAt") || 0) : 0;
      if (now - lastSentAt < 60000) return false;
      tx.set(throttleRef, { lastSentAt: now, updatedAt: FieldValue.serverTimestamp() });
      return true;
    });
    if (!allowed) return;

    const vehicleQuery = await db.collectionGroup("vehicles")
      .where("qrToken", "==", token).limit(1).get();
    if (vehicleQuery.empty) return;
    const vehicleDoc = vehicleQuery.docs[0];
    if (vehicleDoc.get("qrDisabled") === true) return;
    const ownerUid = vehicleDoc.ref.path.split("/")[1];
    const registration = vehicleDoc.get("registration") || "Your vehicle";
    const devices = await db.collection("users").doc(ownerUid).collection("devices").get();
    const tokens = devices.docs.map((doc) => doc.get("fcmToken")).filter(Boolean);
    if (!tokens.length) return;

    const response = await getMessaging().sendEachForMulticast({
      tokens,
      data: {
        kind: "HIGH_LEVEL_ALERT",
        title: "Urgent vehicle alert",
        body: "A visitor needs your immediate attention. Please check your vehicle.",
        registration: String(registration),
        token,
      },
      android: { priority: "high", ttl: 60000 },
    });

    const invalid = [];
    response.responses.forEach((result, index) => {
      const code = result.error && result.error.code;
      if (code === "messaging/registration-token-not-registered" ||
          code === "messaging/invalid-registration-token") {
        invalid.push(devices.docs.find((doc) => doc.get("fcmToken") === tokens[index]));
      }
    });
    await Promise.all(invalid.filter(Boolean).map((doc) => doc.ref.delete()));
  }
);
