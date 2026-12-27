const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getAuth } = require("firebase-admin/auth");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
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

// Admin-only QR owner resolution. Admin SDK bypasses client collectionGroup
// rule/index edge cases while keeping owner identity private from public QR pages.
async function requireParkMateAdmin(request) {
  if (!request.auth || !request.auth.uid) throw new HttpsError("unauthenticated", "Sign in with your ParkMate admin account.");
  const admin = await db.collection("adminUsers").doc(request.auth.uid).get();
  if (!admin.exists || admin.get("active") !== true) throw new HttpsError("permission-denied", "Administrator access is required.");
  return request.auth.uid;
}

async function findQROwner(token) {
  if (typeof token !== "string" || !/^[a-f0-9]{32}$/i.test(token)) {
    throw new HttpsError("invalid-argument", "The report QR ID is invalid.");
  }
  const matches = await db.collectionGroup("vehicles").where("qrToken", "==", token).limit(2).get();
  if (matches.empty) throw new HttpsError("not-found", "No registered vehicle currently matches this QR ID.");
  if (matches.size > 1) throw new HttpsError("failed-precondition", "This QR ID matches more than one vehicle. Alert blocked for safety.");
  const vehicleDoc = matches.docs[0];
  const parts = vehicleDoc.ref.path.split("/");
  if (parts.length !== 4 || parts[0] !== "users" || parts[2] !== "vehicles") {
    throw new HttpsError("failed-precondition", "The QR owner record has an unexpected path.");
  }
  const uid = parts[1];
  const vehicle = vehicleDoc.data();
  const publicSnapshot = await db.collection("publicVehicles").doc(token).get();
  if (publicSnapshot.exists && publicSnapshot.get("vehicleId") !== vehicleDoc.id) {
    throw new HttpsError("failed-precondition", "The public QR record does not match the private vehicle record.");
  }
  const profileSnapshot = await db.collection("userProfiles").doc(uid).get();
  let authUser = null;
  try { authUser = await getAuth().getUser(uid); } catch (error) {
    if (error.code !== "auth/user-not-found") throw error;
  }
  const profile = profileSnapshot.exists ? profileSnapshot.data() : {};
  const email = (typeof profile.email === "string" && profile.email.trim()) || authUser?.email || "";
  const displayName = (typeof profile.displayName === "string" && profile.displayName.trim()) || authUser?.displayName || "";
  const publicVehicle = publicSnapshot.exists ? publicSnapshot.data() : {};
  return {
    uid,
    email,
    displayName: displayName || "Name not provided",
    vehicleDisplayName: String(vehicle.displayName || ""),
    registration: String(vehicle.registration || publicVehicle.registration || "Unknown vehicle"),
    makeModel: String(vehicle.makeModel || publicVehicle.makeModel || ""),
    type: String(vehicle.type || publicVehicle.type || "Unknown"),
    color: String(vehicle.color || publicVehicle.color || ""),
    vehicleId: vehicleDoc.id,
  };
}

exports.resolveParkMateQROwner = onCall(async (request) => {
  await requireParkMateAdmin(request);
  const owner = await findQROwner(request.data?.token);
  return { owner };
});

exports.resolveParkMateQROwners = onCall(async (request) => {
  await requireParkMateAdmin(request);
  const tokens = Array.isArray(request.data?.tokens) ? [...new Set(request.data.tokens)] : [];
  if (!tokens.length || tokens.length > 100) throw new HttpsError("invalid-argument", "Provide between 1 and 100 QR IDs.");
  const owners = {};
  const errors = {};
  await Promise.all(tokens.map(async (token) => {
    try { owners[token] = await findQROwner(token); }
    catch (error) { errors[token] = error instanceof Error ? error.message : "QR owner lookup failed."; }
  }));
  return { owners, errors };
});

exports.sendParkMateQROwnerAdminAlert = onCall(async (request) => {
  await requireParkMateAdmin(request);
  const token = request.data?.token;
  const reportId = typeof request.data?.reportId === "string" ? request.data.reportId : "";
  if (!reportId) throw new HttpsError("invalid-argument", "The report reference is missing.");
  const owner = await findQROwner(token);
  const alertRef = await db.collection("adminAlerts").add({
    uid: owner.uid,
    token,
    registration: owner.registration,
    title: "ParkMate QR: Admin alert",
    body: `An administrator has reviewed a report for ${owner.registration}. Please open ParkMate to view the update.`,
    reportId,
    createdAt: Date.now(),
  });

  // Resend is optional until a verified sender and API key are configured.
  // The in-app/FCM alert is still dispatched independently by the trigger above.
  let emailStatus = "not_configured";
  if (owner.email && process.env.RESEND_API_KEY && process.env.RESEND_FROM_EMAIL) {
    try {
      const response = await fetch("https://api.resend.com/emails", {
        method: "POST",
        headers: { Authorization: `Bearer ${process.env.RESEND_API_KEY}`, "Content-Type": "application/json" },
        body: JSON.stringify({
          from: process.env.RESEND_FROM_EMAIL,
          to: [owner.email],
          subject: "ParkMate QR: An administrator has contacted you",
          text: `An administrator has reviewed a report associated with your vehicle ${owner.registration}. Please open ParkMate to view the update.`,
        }),
      });
      if (!response.ok) throw new Error(`Resend returned HTTP ${response.status}`);
      emailStatus = "sent";
    } catch (error) {
      emailStatus = "failed";
      console.error("PARKMATE_OWNER_EMAIL_FAILED", { reportId, uid: owner.uid, message: String(error.message || error) });
    }
  } else if (!owner.email) {
    emailStatus = "no_owner_email";
  }
  await alertRef.set({ emailStatus, emailAttemptedAt: Date.now() }, { merge: true });
  return { owner, emailStatus, alertId: alertRef.id };
});
