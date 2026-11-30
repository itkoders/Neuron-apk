import { createHash, createHmac, randomBytes, timingSafeEqual } from "node:crypto";
import * as admin from "firebase-admin";
import { getFirestore, Timestamp, type DocumentData } from "firebase-admin/firestore";
import type { UserRecord } from "firebase-admin/auth";
import { defineSecret } from "firebase-functions/params";
import { onRequest } from "firebase-functions/v2/https";

admin.initializeApp();

const REGION = "us-central1";
const BOT_TOKEN = defineSecret("TELEGRAM_BOT_TOKEN");
const REQUESTS = "teacherTelegramLoginRequests";
const REQUEST_TTL_MS = 5 * 60 * 1000;
const db = getFirestore(admin.app(), "ai-studio-android-talimnaz-e4451e5e-afae-4d6a-9b6f-cd71e84e9505");

function jsonError(res: any, status: number, error: string) {
  res.set("Cache-Control", "no-store");
  res.status(status).json({ error });
}

function sha256(value: string): string {
  return createHash("sha256").update(value).digest("hex");
}

function safeHexEqual(left: string, right: string): boolean {
  if (!/^[a-f0-9]+$/i.test(left) || !/^[a-f0-9]+$/i.test(right)) return false;
  const a = Buffer.from(left, "hex");
  const b = Buffer.from(right, "hex");
  return a.length === b.length && timingSafeEqual(a, b);
}

function validRequestId(value: unknown): value is string {
  return typeof value === "string" && /^[a-f0-9]{32}$/.test(value);
}

function validPollSecret(value: unknown): value is string {
  return typeof value === "string" && /^[a-f0-9]{64}$/.test(value);
}

function validPollSecretFor(data: DocumentData, secret: string): boolean {
  return typeof data.pollSecretHash === "string" &&
    safeHexEqual(data.pollSecretHash, sha256(secret));
}

function telegramPayloadIsValid(payload: Record<string, unknown>, botToken: string): boolean {
  const receivedHash = String(payload.hash ?? "");
  if (!/^[a-f0-9]{64}$/i.test(receivedHash)) return false;

  const dataCheckString = Object.keys(payload)
    .filter((key) => key !== "hash" && payload[key] !== undefined && payload[key] !== null)
    .sort()
    .map((key) => key + "=" + String(payload[key]))
    .join("\n");

  const secretKey = createHash("sha256").update(botToken).digest();
  const expectedHash = createHmac("sha256", secretKey)
    .update(dataCheckString)
    .digest("hex");
  return safeHexEqual(receivedHash, expectedHash);
}

async function ensureTelegramFirebaseUser(
  telegramId: string,
  displayName: string
): Promise<string> {
  const uid = "tg_" + telegramId;
  let user: UserRecord;

  try {
    user = await admin.auth().getUser(uid);
    if (!user.displayName && displayName) {
      user = await admin.auth().updateUser(uid, { displayName });
    }
  } catch (error) {
    const code = (error as { code?: string }).code;
    if (code !== "auth/user-not-found") throw error;
    user = await admin.auth().createUser({ uid, displayName });
  }

  await admin.auth().setCustomUserClaims(uid, {
    ...(user.customClaims ?? {}),
    authProvider: "telegram",
    telegramId
  });
  return uid;
}

export const createTeacherTelegramLogin = onRequest(
  { region: REGION, maxInstances: 20 },
  async (req, res) => {
    if (req.method !== "POST") return jsonError(res, 405, "Faqat POST so‘rovi qabul qilinadi.");
    try {
      const requestId = randomBytes(16).toString("hex");
      const pollSecret = randomBytes(32).toString("hex");
      const now = Date.now();

      await db.collection(REQUESTS).doc(requestId).create({
        status: "pending",
        pollSecretHash: sha256(pollSecret),
        consumed: false,
        createdAt: Timestamp.fromMillis(now),
        expiresAt: Timestamp.fromMillis(now + REQUEST_TTL_MS)
      });

      const loginUrl =
        "https://neuron-talim-nazorati.web.app/telegram-login.html#requestId=" +
        requestId + "&pollSecret=" + pollSecret;

      res.set("Cache-Control", "no-store");
      res.status(200).json({ requestId, pollSecret, loginUrl });
    } catch (error) {
      console.error("createTeacherTelegramLogin failed", error);
      jsonError(res, 500, "Kirish so‘rovini yaratib bo‘lmadi.");
    }
  }
);

export const completeTeacherTelegramLogin = onRequest(
  {
    region: REGION,
    secrets: [BOT_TOKEN],
    maxInstances: 20,
    cors: ["https://neuron-talim-nazorati.web.app"]
  },
  async (req, res) => {
    if (req.method !== "POST") return jsonError(res, 405, "Faqat POST so‘rovi qabul qilinadi.");
    try {
      const body = req.body ?? {};
      const requestId = body.requestId;
      const pollSecret = body.pollSecret;
      const authData = body.authData as Record<string, unknown> | undefined;

      if (!validRequestId(requestId) || !validPollSecret(pollSecret) || !authData) {
        return jsonError(res, 400, "Kirish ma’lumotlari noto‘g‘ri.");
      }
      if (!telegramPayloadIsValid(authData, BOT_TOKEN.value())) {
        return jsonError(res, 401, "Telegram tasdiqlash imzosi noto‘g‘ri.");
      }

      const telegramId = String(authData.id ?? "");
      const authDate = Number(authData.auth_date);
      const nowSeconds = Math.floor(Date.now() / 1000);
      if (!/^\d{1,20}$/.test(telegramId) || !Number.isFinite(authDate) ||
          authDate > nowSeconds + 60 || nowSeconds - authDate > 5 * 60) {
        return jsonError(res, 401, "Telegram tasdiqlash muddati tugagan.");
      }

      const firstName = String(authData.first_name ?? "").trim();
      const lastName = String(authData.last_name ?? "").trim();
      const displayName = (firstName + " " + lastName).trim().slice(0, 120) || "Telegram ustoz";
      const username = String(authData.username ?? "").trim().slice(0, 64);
      const requestRef = db.collection(REQUESTS).doc(requestId);

      const claim = await db.runTransaction(async (transaction) => {
        const snapshot = await transaction.get(requestRef);
        if (!snapshot.exists) return "missing";
        const data = snapshot.data()!;
        if (!validPollSecretFor(data, pollSecret)) return "invalid";
        if (data.status === "confirmed" && data.telegramId === telegramId) return "confirmed";
        if (data.status === "processing" && data.telegramId === telegramId) return "claimed";
        if (data.status !== "pending") return "used";
        if (!(data.expiresAt instanceof Timestamp) || data.expiresAt.toMillis() < Date.now()) {
          transaction.update(requestRef, { status: "expired" });
          return "expired";
        }
        transaction.update(requestRef, {
          status: "processing",
          telegramId,
          updatedAt: Timestamp.now()
        });
        return "claimed";
      });

      if (claim === "missing" || claim === "invalid") {
        return jsonError(res, 404, "Kirish so‘rovi topilmadi yoki muddati tugagan.");
      }
      if (claim === "expired") return jsonError(res, 410, "Kirish so‘rovining muddati tugagan.");
      if (claim === "used") return jsonError(res, 409, "Bu kirish so‘rovi allaqachon ishlatilgan.");
      if (claim === "confirmed") {
        res.set("Cache-Control", "no-store");
        res.status(200).json({ ok: true });
        return;
      }

      try {
        const uid = await ensureTelegramFirebaseUser(telegramId, displayName);
        await requestRef.update({
          status: "confirmed",
          uid,
          telegramId,
          telegramUsername: username,
          displayName,
          confirmedAt: Timestamp.now(),
          updatedAt: Timestamp.now()
        });
      } catch (error) {
        await requestRef.update({ status: "failed", updatedAt: Timestamp.now() });
        throw error;
      }

      res.set("Cache-Control", "no-store");
      res.status(200).json({ ok: true });
    } catch (error) {
      console.error("completeTeacherTelegramLogin failed", error);
      jsonError(res, 500, "Telegram akkauntini tasdiqlashda xatolik yuz berdi.");
    }
  }
);

export const pollTeacherTelegramLogin = onRequest(
  { region: REGION, maxInstances: 20 },
  async (req, res) => {
    if (req.method !== "POST") return jsonError(res, 405, "Faqat POST so‘rovi qabul qilinadi.");
    try {
      const body = req.body ?? {};
      const requestId = body.requestId;
      const pollSecret = body.pollSecret;
      if (!validRequestId(requestId) || !validPollSecret(pollSecret)) {
        return jsonError(res, 400, "Kirish so‘rovi noto‘g‘ri.");
      }

      const requestRef = db.collection(REQUESTS).doc(requestId);
      const snapshot = await requestRef.get();
      if (!snapshot.exists) return jsonError(res, 404, "Kirish so‘rovi topilmadi.");

      const data = snapshot.data()!;
      if (!validPollSecretFor(data, pollSecret)) {
        return jsonError(res, 403, "Kirish so‘roviga ruxsat yo‘q.");
      }

      if (data.status === "pending" || data.status === "processing") {
        if (!(data.expiresAt instanceof Timestamp) || data.expiresAt.toMillis() < Date.now()) {
          await requestRef.update({ status: "expired" });
          res.set("Cache-Control", "no-store");
          res.status(200).json({ status: "expired" });
          return;
        }
        res.set("Cache-Control", "no-store");
        res.status(200).json({ status: data.status });
        return;
      }

      if (data.status !== "confirmed" || typeof data.uid !== "string") {
        return jsonError(res, 409, "Telegram tasdiqlash yakunlanmadi. Qayta urinib ko‘ring.");
      }
      if (data.consumed === true) {
        return jsonError(res, 409, "Bu kirish tokeni allaqachon ishlatilgan.");
      }

      const customToken = await admin.auth().createCustomToken(data.uid, {
        authProvider: "telegram",
        telegramId: String(data.telegramId)
      });

      const consumed = await db.runTransaction(async (transaction) => {
        const latest = await transaction.get(requestRef);
        if (!latest.exists) return false;
        const latestData = latest.data()!;
        if (!validPollSecretFor(latestData, pollSecret) ||
            latestData.status !== "confirmed" || latestData.consumed === true ||
            latestData.uid !== data.uid) return false;
        transaction.update(requestRef, {
          consumed: true,
          consumedAt: Timestamp.now(),
          updatedAt: Timestamp.now()
        });
        return true;
      });

      if (!consumed) return jsonError(res, 409, "Kirish tokeni allaqachon ishlatilgan.");
      res.set("Cache-Control", "no-store");
      res.status(200).json({ status: "confirmed", customToken });
    } catch (error) {
      console.error("pollTeacherTelegramLogin failed", error);
      jsonError(res, 500, "Kirish holatini tekshirishda xatolik yuz berdi.");
    }
  }
);
