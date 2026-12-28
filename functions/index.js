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

    // Resolve the active QR owner and registered devices before applying the
    // cooldown, so an unregistered device cannot consume the owner's alert slot.
    const vehicleQuery = await db.collectionGroup("vehicles")
      .where("qrToken", "==", token).limit(1).get();
    if (vehicleQuery.empty) return;

    const vehicleDoc = vehicleQuery.docs[0];
    if (vehicleDoc.get("qrDisabled") === true) return;

    const ownerUid = vehicleDoc.ref.path.split("/")[1];
    const registration = vehicleDoc.get("registration") || "Your vehicle";
    const devicesSnapshot = await db.collection("users").doc(ownerUid)
      .collection("devices").get();
    const devices = devicesSnapshot.docs
      .map((doc) => ({ ref: doc.ref, token: doc.get("fcmToken") }))
      .filter((device) => typeof device.token === "string" && device.token.length > 0);
    if (!devices.length) return;

    // Atomic per-QR cooldown to limit repeated visitor abuse.
    const throttleRef = db.collection("highAlertThrottle").doc(token);
    const now = Date.now();
    const allowed = await db.runTransaction(async (tx) => {
      const snap = await tx.get(throttleRef);
      const lastSentAt = snap.exists ? (snap.get("lastSentAt") || 0) : 0;
      if (now - lastSentAt < 60000) return false;
      tx.set(throttleRef, {
        lastSentAt: now,
        updatedAt: FieldValue.serverTimestamp(),
      });
      return true;
    });
    if (!allowed) return;

    const response = await getMessaging().sendEachForMulticast({
      tokens: devices.map((device) => device.token),
      data: {
        kind: "HIGH_LEVEL_ALERT",
        title: "Urgent vehicle alert",
        body: "A visitor needs your immediate attention. Please check your vehicle.",
        registration: String(registration),
        reportId: event.params.reportId,
        token,
      },
      android: { priority: "high", ttl: 60000 },
    });

    const invalidDeviceRefs = [];
    response.responses.forEach((result, index) => {
      const code = result.error && result.error.code;
      if (code === "messaging/registration-token-not-registered" ||
          code === "messaging/invalid-registration-token") {
        invalidDeviceRefs.push(devices[index].ref);
      }
    });
    await Promise.all(invalidDeviceRefs.map((ref) => ref.delete()));
  }
);


exports.sendParkMateAdminAlert = onDocumentCreated(
  "adminAlerts/{alertId}",
  async (event) => {
    const alert = event.data && event.data.data();
    if (!alert || typeof alert.uid !== "string" || typeof alert.body !== "string") return;
    const devicesSnapshot = await db.collection("users").doc(alert.uid).collection("devices").get();
    const devices = devicesSnapshot.docs
      .map((device) => ({ ref: device.ref, token: device.get("fcmToken") }))
      .filter((device) => typeof device.token === "string" && device.token.length > 0);
    if (!devices.length) return;
    const response = await getMessaging().sendEachForMulticast({
      tokens: devices.map((device) => device.token),
      data: {
        kind: "ADMIN_ALERT",
        title: String(alert.title || "ParkMate administrator alert"),
        body: String(alert.body).slice(0, 300),
        registration: String(alert.registration || "Your vehicle"),
        reportId: String(alert.reportId || event.params.alertId),
        token: String(alert.token || ""),
      },
      android: { priority: "high", ttl: 86400000 },
    });
    const invalid = [];
    response.responses.forEach((result, index) => {
      const code = result.error && result.error.code;
      if (code === "messaging/registration-token-not-registered" ||
          code === "messaging/invalid-registration-token") invalid.push(devices[index].ref);
    });
    await Promise.all(invalid.map((ref) => ref.delete()));
  }
);

exports.sendParkMateChatMessage = onDocumentCreated(
  "publicVehicles/{token}/chats/{threadId}/messages/{messageId}",
  async (event) => {
    const message = event.data && event.data.data();
    if (!message || message.senderRole !== "visitor") return;
    const token = event.params.token;
    const vehicleQuery = await db.collectionGroup("vehicles")
      .where("qrToken", "==", token).limit(1).get();
    if (vehicleQuery.empty) return;
    const vehicleDoc = vehicleQuery.docs[0];
    if (vehicleDoc.get("qrDisabled") === true) return;
    const ownerUid = vehicleDoc.ref.path.split("/")[1];
    const registration = vehicleDoc.get("registration") || "Your vehicle";
    const devicesSnapshot = await db.collection("users").doc(ownerUid)
      .collection("devices").get();
    const devices = devicesSnapshot.docs
      .map((device) => ({ ref: device.ref, token: device.get("fcmToken") }))
      .filter((device) => typeof device.token === "string" && device.token.length > 0);
    if (!devices.length) return;
    const body = String(message.text || "You have a new visitor message.").slice(0, 160);
    const response = await getMessaging().sendEachForMulticast({
      tokens: devices.map((device) => device.token),
      data: {
        kind: "CHAT_MESSAGE",
        title: "New ParkMate message",
        body,
        registration: String(registration),
        token,
        threadId: event.params.threadId,
      },
      android: { priority: "high", ttl: 86400000 },
    });
    const invalid = [];
    response.responses.forEach((result, index) => {
      const code = result.error && result.error.code;
      if (code === "messaging/registration-token-not-registered" || code === "messaging/invalid-registration-token") invalid.push(devices[index].ref);
    });
    await Promise.all(invalid.map((ref) => ref.delete()));
  }
);



exports.queueParkMateBetaFeedbackEmail = onDocumentCreated(
  "betaFeedbackReports/{reportId}",
  async (event) => {
    const report = event.data && event.data.data();
    if (!report || typeof report.title !== "string" || typeof report.details !== "string") return;
    const recipient = "aqiffarooqui@gmail.com";
    const subject = `[ParkMate Beta] ${String(report.category || "Feedback")}: ${report.title.slice(0, 100)}`;
    const text = [
      "A new ParkMate beta report was submitted.",
      "",
      `Category: ${String(report.category || "Other")}`,
      `Title: ${report.title}`,
      `Details: ${report.details}`,
      `Reporter: ${String(report.reporterName || "Not provided")} <${String(report.reporterEmail || "No email")}>`,
      `Reporter UID: ${String(report.reporterUid || "Unavailable")}`,
      `App version: ${String(report.appVersion || "Unknown")}`,
      `Platform: ${String(report.platform || "Unknown")}`,
      `Device: ${String(report.deviceInfo || "Unavailable")}`,
      `Submitted: ${new Date(report.createdAt || Date.now()).toISOString()}`,
      `Report ID: ${event.params.reportId}`,
      "",
      "Open the ParkMate Admin Center → Beta feedback to review and update this report."
    ].join("\n");
    const mailRef = db.collection("mail").doc(`parkmate-beta-${event.params.reportId}`);
    await db.runTransaction(async (tx) => {
      const queued = await tx.get(mailRef);
      if (!queued.exists) {
        tx.create(mailRef, {
          to: recipient,
          message: { subject, text },
          metadata: { source: "parkmate-beta-feedback", reportId: event.params.reportId },
          createdAt: FieldValue.serverTimestamp()
        });
      }
    });
    await event.data.ref.update({
      emailStatus: "queued",
      emailQueuedAt: Date.now(),
      mailDocumentId: mailRef.id
    });
  }
);
