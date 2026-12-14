import express from "express";
import {createTranslationApp} from './translationApi';
import {firebaseTranslationServices} from './translationFirebase';
import compression from "compression";
import * as admin from "firebase-admin";
import { getFirestore } from "firebase-admin/firestore";
import * as functions from "firebase-functions/v1";
import { createHmac, randomUUID } from "crypto";
import Stripe from "stripe";
import { GoogleGenAI, Type } from "@google/genai";
import { distanceBetween, geohashForLocation } from "geofire-common";
import { changesAdminFaceBypass, hasAdminFaceBypassClaim, faceProfileWriteError } from "./verificationWriteGuard";
import { createFeedApp } from "./feedApi";
import { firebaseDailyQuota, registerDailyQuotaRoutes } from "./dailyQuotaFirebase";
import { firebaseFeedServices, cleanupFeedUploads, deleteFeedAccount } from "./feedFirebase";

const REGION = "europe-west1";
const PROJECT = process.env.GCLOUD_PROJECT || process.env.GOOGLE_CLOUD_PROJECT || process.env.TIOME_FIREBASE_PROJECT_ID || process.env.FIREBASE_PROJECT_ID || "demo-tiome";
const FIRESTORE_DATABASE_ID = process.env.FIRESTORE_DATABASE_ID || "(default)";
const REALTIME_DATABASE_URL = process.env.TIOME_FIREBASE_DATABASE_URL || process.env.FIREBASE_DATABASE_URL || "https://" + PROJECT + "-default-rtdb.firebaseio.com";
const STORAGE_BUCKET = process.env.TIOME_FIREBASE_STORAGE_BUCKET || process.env.FIREBASE_STORAGE_BUCKET || PROJECT + ".firebasestorage.app";
const MAX_QUERY_LIMIT = 300;
const MAX_USERNAME_SEARCH_RESULTS = 3;
const MAX_ADMIN_DELETE_SCAN_LIMIT = 5000;
const FIRESTORE_OPERATION_TIMEOUT_MS = 4500;
const STORE_COLLECTIONS = [
  "users",
  "messages",
  "reports",
  "banned_users",
  "swipes",
  "stories",
  "blocks",
  "media",
  "deleted_chats",
  "calls",
  "typing",
  "location_samples",
  "encounters",
  "shadow_messages",
  "premium_likes"
];
const STORE_COLLECTION_SET = new Set(STORE_COLLECTIONS);

admin.initializeApp({
  databaseURL: REALTIME_DATABASE_URL,
  storageBucket: STORAGE_BUCKET,
});

const db = getFirestore(FIRESTORE_DATABASE_ID);
const rtdb = admin.database();
const bucket = admin.storage().bucket();
export const tiomeTranslationApi = functions.region(REGION).runWith({memory:"256MB",timeoutSeconds:30,maxInstances:2})
  .https.onRequest(createTranslationApp(firebaseTranslationServices(db,rtdb,admin.auth())));
// Isolated endpoint: existing discovery, chat, story and call handlers are unchanged.
export const tiomeFeedApi = functions.region(REGION).runWith({memory:"512MB",timeoutSeconds:60})
  .https.onRequest(createFeedApp(firebaseFeedServices(db,rtdb,bucket,admin.auth(),async message=>{
    await mirrorRealtimeRecord("messages",message.id,message);
    await db.collection("messages").doc(message.id).set(message,{merge:true});
    const pushMarker=rtdb.ref(`store/messages/${message.id}/sharePushSentAt`),pushTime=Date.now();
    const claim=await pushMarker.transaction(previous=>previous?undefined:pushTime,undefined,false);
    if(claim.committed){
      try {
        const recipient=(await db.collection("users").doc(message.receiverId).get()).data()||{};
        const body=message.sharedContentKind!=="post"?"Paylaşılan hikaye":"Paylaşılan gönderi";
        const actionToken=randomUUID();
        await db.collection("notification_actions").doc(message.id).set({notificationActionToken:actionToken,sourceMessageId:message.id,
          chatId:message.chatId,senderId:message.senderId,receiverId:message.receiverId,issuedAt:pushTime,expiresAt:pushTime+7*24*60*60*1000});
        await sendPushToTokens({tokens:collectPushTokensForUser(message.receiverId,recipient),title:message.senderName||"Tiome",body,
          ttlMs:7*24*60*60*1000,imageUrl:message.senderPhoto,channelId:"tiome-events-v2",systemNotification:true,
          data:{kind:"incoming_message",messageId:message.id,chatId:message.chatId,senderId:message.senderId,receiverId:message.receiverId,
            recipientUid:message.receiverId,senderName:message.senderName,senderPhoto:message.senderPhoto,messageType:message.type,text:body,notificationActionToken:actionToken}});
      }catch(error){await pushMarker.transaction(previous=>previous===pushTime?null:undefined,undefined,false);console.warn("Shared content notification deferred",message.id);}
    }
  })));
export const tiomeFeedCleanup = functions.region(REGION).pubsub.schedule("every 60 minutes")
  .onRun(async()=>{await cleanupFeedUploads(db,bucket);});
export const tiomeFeedAccountDeleted = functions.region(REGION).runWith({timeoutSeconds:540})
  .auth.user().onDelete(async user=>{await deleteFeedAccount(db,bucket,user.uid);});
const app = express();

app.set("trust proxy", true);
app.use(compression());
app.use(express.json({ limit: "24mb" }));
app.use((req, res, next) => {
  const allowedOrigin = process.env.CORS_ORIGIN || "*";
  res.header("Access-Control-Allow-Origin", allowedOrigin);
  res.header("Vary", "Origin");
  res.header("Access-Control-Allow-Methods", "GET,POST,PUT,DELETE,OPTIONS,HEAD");
  res.header("Access-Control-Allow-Headers", "Content-Type,Authorization");
  if (req.method === "OPTIONS") return res.sendStatus(204);
  next();
});

function safeCollectionName(collectionName: string) {
  const safeName = String(collectionName || "").replace(/[^a-zA-Z0-9_]/g, "");
  if (!safeName || !STORE_COLLECTION_SET.has(safeName)) {
    throw new Error("Gecersiz veri koleksiyonu.");
  }
  return safeName;
}

function expandDotPathPayload(data: any) {
  const output: Record<string, any> = {};
  Object.entries(data || {}).forEach(([key, value]) => {
    if (!key.includes(".")) {
      output[key] = value;
      return;
    }

    const parts = key.split(".").filter(Boolean);
    if (!parts.length) return;
    let cursor = output;
    parts.forEach((part, index) => {
      if (index === parts.length - 1) {
        cursor[part] = value;
        return;
      }
      if (!cursor[part] || typeof cursor[part] !== "object" || Array.isArray(cursor[part])) {
        cursor[part] = {};
      }
      cursor = cursor[part];
    });
  });
  return output;
}

function deepMergeRecord(previous: any, next: any): any {
  if (!previous || typeof previous !== "object" || Array.isArray(previous)) return next;
  if (!next || typeof next !== "object" || Array.isArray(next)) return next;
  const merged = { ...previous };
  Object.entries(next).forEach(([key, value]) => {
    merged[key] = deepMergeRecord(merged[key], value);
  });
  return merged;
}

function stripLargePayload(data: any) {
  return JSON.parse(JSON.stringify(data || {}));
}

function publicStoreRecord(collectionName: string, record: any) {
  if (collectionName !== "stories" || !record || typeof record !== "object") return record;
  const { views: _views, viewedBy: _viewedBy, viewCount: _viewCount, ...safeStory } = record;
  return safeStory;
}

function documentToRecord(snapshot: admin.firestore.DocumentSnapshot): any | null {
  if (!snapshot.exists) return null;
  const data = snapshot.data() || {};
  return { ...data, id: (data as any).id || snapshot.id };
}

async function withFirestoreTimeout<T>(operation: Promise<T>, label: string): Promise<T> {
  let timer: ReturnType<typeof setTimeout> | null = null;
  try {
    return await Promise.race([
      operation,
      new Promise<T>((_resolve, reject) => {
        timer = setTimeout(() => reject(new Error(`${label} zaman asimina ugradi.`)), FIRESTORE_OPERATION_TIMEOUT_MS);
      })
    ]);
  } finally {
    if (timer) clearTimeout(timer);
  }
}

const REALTIME_COLLECTIONS = new Set(["messages", "calls", "typing", "location_samples", "encounters"]);
const STORY_VIEW_RETENTION_MS = 24 * 60 * 60 * 1000;
const STORY_VIEWER_PAGE_LIMIT = 100;
const STORY_VIEW_CLEANUP_BATCH_SIZE = 250;

function safeRealtimeKey(value: string) {
  return String(value || "")
    .trim()
    .replace(/[.#$/[\]]/g, "_")
    .replace(/\s+/g, "_")
    .slice(0, 180);
}

function errorMessage(error: any, fallback = "Bilinmeyen hata") {
  return error?.message || error?.details || String(error || fallback);
}

async function authenticatedToken(req: express.Request) {
  const authorization = String(req.header("authorization") || "");
  const match = authorization.match(/^Bearer\s+(.+)$/i);
  if (!match?.[1]) throw new Error("AUTH_REQUIRED");
  return admin.auth().verifyIdToken(match[1]);
}

async function authenticatedUid(req: express.Request) {
  const decoded = await authenticatedToken(req);
  return String(decoded.uid || "").trim();
}

function storyExpiryTimestamp(story: any) {
  const createdAt = Math.max(0, Number(story?.createdAt || 0));
  const declaredExpiry = Math.max(0, Number(story?.expiresAt || 0));
  if (!createdAt) return 0;
  const maximumExpiry = createdAt + STORY_VIEW_RETENTION_MS;
  return declaredExpiry > 0 ? Math.min(declaredExpiry, maximumExpiry) : maximumExpiry;
}

function storyViewMetaPath(storyId: string) {
  return `storyViewMeta/${safeRealtimeKey(storyId)}`;
}

function storyViewsPath(storyId: string) {
  return `storyViews/${safeRealtimeKey(storyId)}`;
}

function storyViewerCountKey(viewerUid: string) {
  return safeRealtimeKey(viewerUid);
}

async function loadStoryForViewAccess(storyId: string) {
  // Viewer identity must never trust the mutable public live-story mirror.
  // Firestore is the authoritative owner record for protected viewer data.
  try {
    const firestoreStory = documentToRecord(await withFirestoreTimeout(
      db.collection("stories").doc(storyId).get(),
      `Hikaye ${storyId} yetkili okuma`
    ));
    if (firestoreStory) return firestoreStory;
  } catch (cause: any) {
    // The live story mirror is written before the background Firestore write
    // finishes. Use it as a short-lived read fallback so viewer lists do not
    // fail during that hand-off window.
    const realtimeStory = await readRealtimeStoreRecord("stories", storyId).catch(() => null);
    if (realtimeStory) return realtimeStory;
    const error: any = new Error("Hikaye sahibi doğrulanamadı. Lütfen tekrar dene.");
    error.statusCode = 503;
    error.cause = cause;
    throw error;
  }

  return readRealtimeStoreRecord("stories", storyId).catch(() => null);
}

async function removeStoryViewData(storyId: string) {
  const safeId = safeRealtimeKey(storyId);
  await rtdb.ref().update({
    [storyViewMetaPath(safeId)]: null,
    [storyViewsPath(safeId)]: null,
  });
}

async function ensureStoryViewMeta(storyId: string, story: any) {
  const ownerUid = String(story?.userId || "").trim();
  const expiresAt = storyExpiryTimestamp(story);
  if (!ownerUid || !expiresAt) {
    const error: any = new Error("Hikaye görüntüleme verisi hazırlanamadı.");
    error.statusCode = 400;
    throw error;
  }

  const metaRef = rtdb.ref(storyViewMetaPath(storyId));
  const transaction = await metaRef.transaction((current: any) => {
    if (current?.ownerUid && current.ownerUid !== ownerUid) return;
    return {
      ...(current && typeof current === "object" ? current : {}),
      storyId,
      ownerUid,
      expiresAt,
      viewCount: Math.max(0, Number(current?.viewCount || 0)),
      countedViewerIds: current?.countedViewerIds && typeof current.countedViewerIds === "object"
        ? current.countedViewerIds
        : {},
      updatedAt: Date.now(),
    };
  }, undefined, false);
  if (!transaction.committed) {
    const error: any = new Error("Hikaye görüntüleme sahibi doğrulanamadı.");
    error.statusCode = 403;
    throw error;
  }
  return transaction.snapshot.val() || {};
}

async function countStoryViewOnce(storyId: string, ownerUid: string, expiresAt: number, viewerUid: string) {
  const viewerKey = storyViewerCountKey(viewerUid);
  let counted = false;
  const transaction = await rtdb.ref(storyViewMetaPath(storyId)).transaction((current: any) => {
    const meta = current && typeof current === "object" ? current : {};
    if (meta.ownerUid && meta.ownerUid !== ownerUid) return;
    const countedViewerIds = meta.countedViewerIds && typeof meta.countedViewerIds === "object"
      ? { ...meta.countedViewerIds }
      : {};
    if (countedViewerIds[viewerKey]) {
      return {
        ...meta,
        storyId,
        ownerUid,
        expiresAt,
        viewCount: Math.max(0, Number(meta.viewCount || 0)),
        countedViewerIds,
        updatedAt: Date.now(),
      };
    }
    countedViewerIds[viewerKey] = true;
    counted = true;
    return {
      ...meta,
      storyId,
      ownerUid,
      expiresAt,
      viewCount: Math.max(0, Number(meta.viewCount || 0)) + 1,
      countedViewerIds,
      updatedAt: Date.now(),
    };
  }, undefined, false);
  if (!transaction.committed) {
    const error: any = new Error("Hikaye görüntüleme sayısı güncellenemedi.");
    error.statusCode = 403;
    throw error;
  }
  return counted;
}

async function loadStoryViewerSnapshot(uid: string) {
  const [firestoreResult, realtimeResult] = await Promise.allSettled([
    withFirestoreTimeout(db.collection("users").doc(uid).get(), `Görüntüleyen ${uid} profil okuma`),
    rtdb.ref(realtimeStoreRecordPath("users", uid)).get(),
  ]);
  const firestoreProfile = firestoreResult.status === "fulfilled"
    ? documentToRecord(firestoreResult.value)
    : null;
  const realtimeProfile = realtimeResult.status === "fulfilled" && realtimeResult.value.exists()
    ? realtimeResult.value.val()
    : null;
  const profile = firestoreProfile || realtimeProfile || {};
  const photos = Array.isArray(profile?.photos)
    ? profile.photos
    : (Array.isArray(profile?.images) ? profile.images : []);
  return {
    viewerId: uid,
    viewerName: String(profile?.displayName || profile?.name || "Tiome kullanıcısı").slice(0, 80),
    viewerPhoto: String(photos[0] || profile?.photoURL || "").slice(0, 2_000),
  };
}

async function resolveStoryOwner(req: express.Request, storyId: string) {
  const decoded = await authenticatedToken(req);
  const uid = String(decoded.uid || "").trim();
  const story = await loadStoryForViewAccess(storyId);
  if (!story) {
    const error: any = new Error("Hikaye bulunamadı.");
    error.statusCode = 404;
    throw error;
  }
  const expiresAt = storyExpiryTimestamp(story);
  if (!expiresAt || expiresAt <= Date.now()) {
    await removeStoryViewData(storyId).catch(() => undefined);
    const error: any = new Error("Hikayenin süresi doldu.");
    error.statusCode = 410;
    throw error;
  }
  if (String(story.userId || "") !== uid) {
    const error: any = new Error("Bu hikayenin görüntüleyenleri yalnızca sahibi tarafından görülebilir.");
    error.statusCode = 403;
    throw error;
  }
  return { uid, story, expiresAt };
}

async function purgeExpiredStoryViews(now = Date.now()) {
  const snapshot = await rtdb.ref("storyViewMeta")
    .orderByChild("expiresAt")
    .endAt(now)
    .limitToFirst(STORY_VIEW_CLEANUP_BATCH_SIZE)
    .get();
  const updates: Record<string, null> = {};
  snapshot.forEach(child => {
    const storyId = String(child.key || "");
    if (!storyId) return;
    updates[`storyViewMeta/${storyId}`] = null;
    updates[`storyViews/${storyId}`] = null;
  });
  if (Object.keys(updates).length) await rtdb.ref().update(updates);
  return Object.keys(updates).length / 2;
}

function storyOwnerFromRecord(record: any) {
  return String(record?.userId || "").trim();
}

async function assertStoryWriteAllowed(req: express.Request, id: string, payload: any, existing: any) {
  const actorUid = await authenticatedUid(req);
  const existingOwner = storyOwnerFromRecord(existing);
  const requestedOwner = String(payload?.userId || existingOwner || "").trim();
  if (!requestedOwner || requestedOwner !== actorUid || (existingOwner && existingOwner !== actorUid)) {
    const error: any = new Error("Bu hikaye yalnızca sahibi tarafından değiştirilebilir.");
    error.statusCode = 403;
    throw error;
  }
  if (existing?.id && String(existing.id) !== String(id)) {
    const error: any = new Error("Hikaye kimliği doğrulanamadı.");
    error.statusCode = 403;
    throw error;
  }
  return actorUid;
}

function applyStoryRetention(record: any, existing: any = {}) {
  const now = Date.now();
  const existingCreatedAt = Math.max(0, Number(existing?.createdAt || 0));
  const requestedCreatedAt = Math.max(0, Number(record?.createdAt || 0));
  const createdAt = existingCreatedAt || (requestedCreatedAt > 0 && requestedCreatedAt <= now ? requestedCreatedAt : now);
  return {
    ...record,
    createdAt,
    expiresAt: createdAt + STORY_VIEW_RETENTION_MS,
  };
}

async function assertAdminFaceBypassWriteAllowed(req: express.Request, recordId: string, payload: any, previous: any = {}) {
  if (!changesAdminFaceBypass(previous, payload)) return;
  let decoded: admin.auth.DecodedIdToken | null = null;
  try {
    decoded = await authenticatedToken(req);
  } catch {
    // Missing, expired and malformed credentials all fail closed for bypass metadata.
  }
  if (hasAdminFaceBypassClaim(decoded, recordId)) return;
  const error: any = new Error("Yüz doğrulama atlama alanları yalnızca yetkili admin oluşturma akışı tarafından yazılabilir.");
  error.statusCode = 403;
  throw error;
}

async function assertFaceProfileWriteAllowed(req: express.Request, recordId: string, payload: any, previous: any) {
  const decoded = await authenticatedToken(req);
  const reason = faceProfileWriteError(previous, payload, decoded, recordId);
  if (!reason) return;
  const error: any = new Error(reason);
  error.statusCode = 403;
  throw error;
}

const TURN_CREDENTIAL_TTL_SECONDS = Math.max(
  120,
  Math.min(3600, Number(process.env.TURN_CREDENTIAL_TTL_SECONDS || 600) || 600)
);

function configuredTurnUrls() {
  return String(process.env.TURN_URLS || "")
    .split(",")
    .map(url => url.trim())
    .filter(Boolean);
}

function createTurnIceConfiguration(uid: string) {
  const urls = configuredTurnUrls();
  const sharedSecret = String(process.env.TURN_SHARED_SECRET || "").trim();
  const expiresAt = Date.now() + TURN_CREDENTIAL_TTL_SECONDS * 1000;
  if (!urls.length || !sharedSecret || !uid) {
    return { relayConfigured: false, iceServers: [], expiresAt };
  }

  // coturn's REST API authenticates a short lived username with this HMAC.
  const username = `${Math.floor(expiresAt / 1000)}:${uid}`;
  const credential = createHmac("sha1", sharedSecret).update(username).digest("base64");
  return {
    relayConfigured: true,
    iceServers: [{ urls, username, credential }],
    expiresAt,
  };
}

app.get("/api/call/ice-config", async (req, res) => {
  try {
    const uid = await authenticatedUid(req);
    res.set("Cache-Control", "private, no-store");
    return res.json(createTurnIceConfiguration(uid));
  } catch (error: any) {
    const message = String(error?.message || "");
    return res.status(message === "AUTH_REQUIRED" ? 401 : 500).json({
      error: message === "AUTH_REQUIRED" ? "Kimlik dogrulamasi gerekli." : "Arama medya roresi hazirlanamadi.",
    });
  }
});

const QUICK_VIDEO_QUEUE_TTL_MS = 35_000;
const QUICK_VIDEO_SESSION_TTL_MS = 5 * 60_000;
const QUICK_VIDEO_MATCH_DURATION_MS = 2 * 60_000;
const QUICK_VIDEO_FREE_DAILY_LIMIT = 1;

function quickVideoDayKey(timestamp = Date.now()) {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Europe/Istanbul",
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).formatToParts(new Date(timestamp));
  const values = Object.fromEntries(parts.map(part => [part.type, part.value]));
  return `${values.year}-${values.month}-${values.day}`;
}

function timestampMillis(value: any) {
  if (typeof value === "number") return value;
  if (typeof value?.toMillis === "function") return Number(value.toMillis());
  if (Number.isFinite(Number(value?._seconds))) return Number(value._seconds) * 1000;
  if (Number.isFinite(Number(value?.seconds))) return Number(value.seconds) * 1000;
  const parsed = Date.parse(String(value || ""));
  return Number.isFinite(parsed) ? parsed : 0;
}

function hasActivePremium(record: any, now = Date.now()) {
  if (!record?.isPremium) return false;
  const expiresAt = timestampMillis(record?.premiumExpiresAt);
  return !expiresAt || expiresAt > now;
}

function normalizedMatchValue(value: unknown) {
  return String(value || "")
    .trim()
    .toLocaleLowerCase("tr-TR")
    .replace(/ı/g, "i")
    .replace(/ş/g, "s")
    .replace(/ğ/g, "g")
    .replace(/ü/g, "u")
    .replace(/ö/g, "o")
    .replace(/ç/g, "c");
}

function preferenceAcceptsGender(preference: unknown, gender: unknown) {
  const normalizedPreference = normalizedMatchValue(preference);
  const normalizedGender = normalizedMatchValue(gender);
  if (!normalizedPreference || ["her ikisi", "herkes", "tumu", "both", "everyone", "all"].includes(normalizedPreference)) return true;
  if (["kadin", "female", "woman", "women"].includes(normalizedPreference)) {
    return ["kadin", "female", "woman"].includes(normalizedGender);
  }
  if (["erkek", "male", "man", "men"].includes(normalizedPreference)) {
    return ["erkek", "male", "man"].includes(normalizedGender);
  }
  return normalizedPreference === normalizedGender;
}

function sanitizeQuickVideoProfile(uid: string, profile: any) {
  const photos = Array.isArray(profile?.photos) ? profile.photos : Array.isArray(profile?.images) ? profile.images : [];
  return {
    id: uid,
    uid,
    name: String(profile?.displayName || profile?.name || "Tiome kullanıcısı").slice(0, 60),
    displayName: String(profile?.displayName || profile?.name || "Tiome kullanıcısı").slice(0, 60),
    username: String(profile?.username || "").slice(0, 10),
    age: Math.max(18, Math.min(99, Number(profile?.age || 18))),
    bio: String(profile?.bio || "").slice(0, 240),
    images: photos.filter((value: unknown) => typeof value === "string").slice(0, 4),
    photos: photos.filter((value: unknown) => typeof value === "string").slice(0, 4),
    interests: Array.isArray(profile?.interests) ? profile.interests.map((value: unknown) => String(value).slice(0, 40)).slice(0, 8) : [],
    isPremium: Boolean(profile?.isPremium),
    gender: String(profile?.gender || ""),
    interestedIn: String(profile?.interestedIn || "Her İkisi"),
    maxDistance: Math.max(1, Math.min(100, Number(profile?.maxDistance || 100)))
  };
}

function quickVideoDistanceKm(first: any, second: any) {
  return distanceBetween(
    [Number(first?.lat || 0), Number(first?.lng || 0)],
    [Number(second?.lat || 0), Number(second?.lng || 0)]
  );
}

function quickVideoUsersAreCompatible(first: any, second: any) {
  if (!first?.uid || !second?.uid || first.uid === second.uid) return false;
  if (first.status !== "waiting" || second.status !== "waiting") return false;
  const firstBlocked = Array.isArray(first.blockedUserIds) ? first.blockedUserIds : [];
  const secondBlocked = Array.isArray(second.blockedUserIds) ? second.blockedUserIds : [];
  const firstExcluded = Array.isArray(first.excludedUserIds) ? first.excludedUserIds : [];
  const secondExcluded = Array.isArray(second.excludedUserIds) ? second.excludedUserIds : [];
  if (firstBlocked.includes(second.uid) || secondBlocked.includes(first.uid)) return false;
  if (firstExcluded.includes(second.uid) || secondExcluded.includes(first.uid)) return false;
  if (!preferenceAcceptsGender(first.profile?.interestedIn, second.profile?.gender)) return false;
  if (!preferenceAcceptsGender(second.profile?.interestedIn, first.profile?.gender)) return false;
  return Number.isFinite(quickVideoDistanceKm(first.location, second.location));
}

async function joinQuickVideoQueue(req: express.Request, res: express.Response) {
  try {
    const uid = await authenticatedUid(req);
    const requestedUid = String(req.body?.uid || uid).trim();
    if (requestedUid !== uid) return res.status(403).json({ error: "Başka bir kullanıcı adına eşleşme başlatılamaz." });

    const lat = Number(req.body?.location?.lat);
    const lng = Number(req.body?.location?.lng);
    if (!Number.isFinite(lat) || !Number.isFinite(lng) || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
      return res.status(400).json({ error: "Hızlı görüntülü eşleşme için geçerli canlı konum gerekli." });
    }

    const now = Date.now();
    const dayKey = quickVideoDayKey(now);
    const userRecord = await readRealtimeStoreRecord("users", uid).catch(() => null)
      || documentToRecord(await db.collection("users").doc(uid).get())
      || {};
    const isPremium = hasActivePremium(userRecord, now);
    const profile = {
      ...sanitizeQuickVideoProfile(uid, req.body?.profile || {}),
      isPremium
    };
    const blockedUserIds = Array.isArray(req.body?.blockedUserIds)
      ? req.body.blockedUserIds.map((value: unknown) => String(value)).filter(Boolean).slice(0, 200)
      : [];
    const requestedExcludedUserIds = Array.isArray(req.body?.excludedUserIds)
      ? req.body.excludedUserIds.map((value: unknown) => String(value)).filter(Boolean).slice(0, 500)
      : [];
    const historySnapshot = await rtdb.ref(`quickVideoHistory/${safeRealtimeKey(uid)}`).get();
    const historyUserIds = Object.keys(historySnapshot.val() || {});
    const excludedUserIds = Array.from(new Set([...requestedExcludedUserIds, ...historyUserIds])).slice(-5000);
    const transactionResult = await rtdb.ref("quickVideoMatch").transaction((currentValue: any) => {
      const root = currentValue && typeof currentValue === "object" ? { ...currentValue } : {};
      const queue = root.queue && typeof root.queue === "object" ? { ...root.queue } : {};
      const assignments = root.assignments && typeof root.assignments === "object" ? { ...root.assignments } : {};
      const sessions = root.sessions && typeof root.sessions === "object" ? { ...root.sessions } : {};
      const dailyUsage = root.dailyUsage && typeof root.dailyUsage === "object" ? { ...root.dailyUsage } : {};
      Object.keys(dailyUsage).forEach(key => {
        if (key !== dayKey) delete dailyUsage[key];
      });
      const todayUsage = dailyUsage[dayKey] && typeof dailyUsage[dayKey] === "object"
        ? { ...dailyUsage[dayKey] }
        : {};

      Object.entries(queue).forEach(([queuedUid, rawValue]) => {
        const value = rawValue as any;
        if (!value || now - Number(value.heartbeatAt || value.enqueuedAt || 0) > QUICK_VIDEO_QUEUE_TTL_MS) delete queue[queuedUid];
      });
      Object.entries(sessions).forEach(([sessionId, rawValue]) => {
        const value = rawValue as any;
        const expiredWithoutMatch = Number(value?.expiresAt || 0) > 0
          && now >= Number(value.expiresAt)
          && !value?.mutualMatch;
        if (!value || expiredWithoutMatch || now - Number(value.updatedAt || value.createdAt || 0) > QUICK_VIDEO_SESSION_TTL_MS) {
          delete sessions[sessionId];
        }
      });
      Object.entries(assignments).forEach(([assignedUid, rawValue]) => {
        const value = rawValue as any;
        if (!value?.sessionId || !sessions[value.sessionId] || sessions[value.sessionId]?.status === "ended") {
          delete assignments[assignedUid];
        }
      });

      const existingAssignment = assignments[uid];
      if (existingAssignment?.sessionId && sessions[existingAssignment.sessionId]?.status !== "ended") {
        root.queue = queue;
        root.assignments = assignments;
        root.sessions = sessions;
        root.dailyUsage = { ...dailyUsage, [dayKey]: todayUsage };
        return root;
      }

      const ownUsageCount = Math.max(0, Number(todayUsage[uid]?.count || 0));
      if (!isPremium && ownUsageCount >= QUICK_VIDEO_FREE_DAILY_LIMIT) {
        delete queue[uid];
        root.queue = queue;
        root.assignments = assignments;
        root.sessions = sessions;
        root.dailyUsage = { ...dailyUsage, [dayKey]: todayUsage };
        return root;
      }

      const ownEntry = {
        uid,
        status: "waiting",
        profile,
        location: { lat, lng, geohash: geohashForLocation([lat, lng], 8) },
        blockedUserIds,
        excludedUserIds,
        isPremium,
        enqueuedAt: Number(queue[uid]?.enqueuedAt || now),
        heartbeatAt: now
      };
      queue[uid] = ownEntry;

      const candidate = Object.values(queue)
        .filter((value: any) => {
          if (value?.uid === uid || !quickVideoUsersAreCompatible(ownEntry, value)) return false;
          const usageCount = Math.max(0, Number(todayUsage[value.uid]?.count || 0));
          return Boolean(value.isPremium) || usageCount < QUICK_VIDEO_FREE_DAILY_LIMIT;
        })
        .sort((a: any, b: any) => quickVideoDistanceKm(ownEntry.location, a.location) - quickVideoDistanceKm(ownEntry.location, b.location))[0] as any;

      if (!candidate) {
        root.queue = queue;
        root.assignments = assignments;
        root.sessions = sessions;
        root.dailyUsage = { ...dailyUsage, [dayKey]: todayUsage };
        return root;
      }

      const sessionId = randomUUID();
      const distanceKm = quickVideoDistanceKm(ownEntry.location, candidate.location);
      const expiresAt = now + QUICK_VIDEO_MATCH_DURATION_MS;
      const session = {
        id: sessionId,
        callerUid: uid,
        calleeUid: candidate.uid,
        status: "matched",
        distanceKm,
        likes: {},
        mutualMatch: false,
        expiresAt,
        createdAt: now,
        updatedAt: now
      };
      sessions[sessionId] = session;
      assignments[uid] = {
        sessionId,
        role: "caller",
        peerUid: candidate.uid,
        peerProfile: candidate.profile,
        distanceKm,
        status: "matched",
        likedByMe: false,
        likedByPeer: false,
        mutualMatch: false,
        expiresAt,
        createdAt: now
      };
      assignments[candidate.uid] = {
        sessionId,
        role: "callee",
        peerUid: uid,
        peerProfile: profile,
        distanceKm,
        status: "matched",
        likedByMe: false,
        likedByPeer: false,
        mutualMatch: false,
        expiresAt,
        createdAt: now
      };
      [uid, candidate.uid].forEach(matchedUid => {
        const previousCount = Math.max(0, Number(todayUsage[matchedUid]?.count || 0));
        todayUsage[matchedUid] = {
          count: previousCount + 1,
          updatedAt: now
        };
      });
      delete queue[uid];
      delete queue[candidate.uid];
      root.queue = queue;
      root.assignments = assignments;
      root.sessions = sessions;
      root.dailyUsage = { ...dailyUsage, [dayKey]: todayUsage };
      return root;
    }, undefined, false);

    const committedRoot = transactionResult.snapshot.val() || {};
    const resultAssignment = committedRoot.assignments?.[uid] || null;
    if (resultAssignment?.sessionId && Number(resultAssignment.createdAt || 0) === now) {
      const historyRecord = {
        sessionId: resultAssignment.sessionId,
        distanceKm: Number(resultAssignment.distanceKm || 0),
        metAt: now
      };
      await rtdb.ref().update({
        [`quickVideoHistory/${safeRealtimeKey(uid)}/${safeRealtimeKey(resultAssignment.peerUid)}`]: historyRecord,
        [`quickVideoHistory/${safeRealtimeKey(resultAssignment.peerUid)}/${safeRealtimeKey(uid)}`]: historyRecord
      });
    }
    const usageCount = Math.max(0, Number(committedRoot.dailyUsage?.[dayKey]?.[uid]?.count || 0));
    if (!resultAssignment && !isPremium && usageCount >= QUICK_VIDEO_FREE_DAILY_LIMIT) {
      return res.status(429).json({
        error: "Daily video matching limit reached", code: "daily_limit", feature: "quickVideo",
        limitReached: true,
        dailyLimit: QUICK_VIDEO_FREE_DAILY_LIMIT,
        usedToday: usageCount
      });
    }
    return res.json({
      ok: true,
      waiting: !resultAssignment,
      assignment: resultAssignment,
      dailyLimit: isPremium ? null : QUICK_VIDEO_FREE_DAILY_LIMIT,
      usedToday: usageCount,
      remainingToday: isPremium ? null : Math.max(0, QUICK_VIDEO_FREE_DAILY_LIMIT - usageCount)
    });
  } catch (error: any) {
    if (error?.message === "AUTH_REQUIRED" || error?.code === "auth/argument-error") {
      return res.status(401).json({ error: "Hızlı eşleşme için yeniden giriş yapmalısın." });
    }
    return res.status(500).json({ error: error.message || "Hızlı görüntülü eşleşme başlatılamadı." });
  }
}

function realtimeStoreBasePath(collectionName: string) {
  return `store/${safeRealtimeKey(safeCollectionName(collectionName))}`;
}

function realtimeStoreRecordPath(collectionName: string, id: string) {
  return `${realtimeStoreBasePath(collectionName)}/${safeRealtimeKey(id)}`;
}

function normalizeRealtimeUserRecord(collectionName: string, record: any) {
  const normalized = stripLargePayload(record || {});
  if (collectionName === "users") {
    const email = String(normalized.email || "").trim().toLowerCase();
    const username = String(normalized.username || normalized.usernameLower || "")
      .trim()
      .toLowerCase()
      .replace(/^@+/, "")
      .replace(/[^a-z0-9._]/g, "")
      .slice(0, 10);
    if (email) {
      normalized.email = email;
      normalized.emailLower = normalized.emailLower || email;
    }
    if (username) {
      normalized.username = username;
      normalized.usernameLower = username;
    }
  }
  return normalized;
}

function realtimeValueToRecord(id: string, value: any) {
  if (!value || typeof value !== "object" || Array.isArray(value)) return null;
  return { ...value, id: value.id || id };
}

async function readRealtimeStoreRecord(collectionName: string, id: string) {
  const snapshot = await rtdb.ref(realtimeStoreRecordPath(collectionName, id)).get();
  return realtimeValueToRecord(id, snapshot.val());
}

async function queryRealtimeStoreRecords(
  collectionName: string,
  field = "",
  eq = "",
  limitValue = 100,
  ascending = false,
  since = 0,
  cursor = 0
) {
  const maxItems = Math.min(Math.max(Number(limitValue || 100), 1), MAX_QUERY_LIMIT);
  const sinceValue = Math.max(0, Number(since || 0));
  const cursorValue = Math.max(0, Number(cursor || 0));
  let query = rtdb.ref(realtimeStoreBasePath(collectionName));
  let snapshot: admin.database.DataSnapshot;
  if (field) {
    snapshot = await query.orderByChild(field).equalTo(eq).limitToFirst(maxItems).get();
  } else {
    const orderedQuery = query.orderByChild("serverUpdatedAt");
    snapshot = await (cursorValue > 0
      ? orderedQuery.endAt(Math.max(0, cursorValue - 1))
      : orderedQuery
    ).limitToLast(maxItems).get();
  }

  const raw = snapshot.val() || {};
  const records = Object.entries(raw)
    .map(([id, value]) => realtimeValueToRecord(id, value))
    .filter(Boolean)
    .filter((record: any) => !sinceValue || recordTimestamp(record) > sinceValue)
    .sort((a: any, b: any) => recordTimestamp(b) - recordTimestamp(a));
  if (ascending) records.reverse();
  return records.slice(0, maxItems);
}

async function searchRealtimeUsersByUsername(usernamePrefix: string, limitValue = MAX_USERNAME_SEARCH_RESULTS) {
  const normalizedPrefix = String(usernamePrefix || "")
    .trim()
    .toLowerCase()
    .replace(/^@+/, "")
    .replace(/[^a-z0-9._]/g, "")
    .slice(0, 10);
  if (normalizedPrefix.length < 2) return [];
  const maxItems = Math.min(Math.max(Number(limitValue || MAX_USERNAME_SEARCH_RESULTS), 1), MAX_USERNAME_SEARCH_RESULTS);
  const snapshot = await rtdb.ref(realtimeStoreBasePath("users"))
    .orderByChild("usernameLower")
    .startAt(normalizedPrefix)
    .endAt(`${normalizedPrefix}\uf8ff`)
    .limitToFirst(maxItems)
    .get();
  const raw = snapshot.val() || {};
  return Object.entries(raw)
    .map(([id, value]) => realtimeValueToRecord(id, value))
    .filter(Boolean)
    .slice(0, maxItems);
}

async function writeRealtimeStoreRecord(collectionName: string, id: string, record: any) {
  if (!id || !record) return;
  const safeName = safeCollectionName(collectionName);
  const cleanRecord = normalizeRealtimeUserRecord(safeName, {
    ...record,
    id,
    serverUpdatedAt: Number(record?.serverUpdatedAt || Date.now()),
    realtimeBackedUpAt: Date.now()
  });
  await rtdb.ref(realtimeStoreRecordPath(safeName, id)).set(cleanRecord);
}

async function deleteRealtimeStoreRecord(collectionName: string, id: string) {
  if (!id) return;
  await rtdb.ref(realtimeStoreRecordPath(collectionName, id)).remove();
}

function realtimeCoordinates(record: any) {
  const lat = Number(record?.lat ?? record?.latitude ?? record?.location?.lat ?? record?.location?.latitude);
  const lng = Number(record?.lng ?? record?.lon ?? record?.longitude ?? record?.location?.lng ?? record?.location?.longitude);
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
  if (Math.abs(lat) > 90 || Math.abs(lng) > 180) return null;
  return { lat, lng };
}

function isTerminalCallStatus(status: any) {
  return ["ended", "rejected", "no_answer", "connected"].includes(String(status || ""));
}

function isFinalCallStatus(status: any) {
  return ["ended", "rejected", "no_answer"].includes(String(status || ""));
}

function callStatusStage(status: any) {
  if (["ended", "rejected", "no_answer"].includes(String(status || ""))) return 4;
  if (String(status || "") === "connected") return 3;
  if (String(status || "") === "accepted") return 2;
  if (String(status || "") === "ringing") return 1;
  return 0;
}

function mergeCallRecord(current: any, patch: any, id: string) {
  const currentRecord = current && typeof current === "object" ? current : {};
  const nextPatch = patch && typeof patch === "object" ? { ...patch } : {};
  if (isFinalCallStatus(currentRecord.status)) {
    return stripLargePayload({ ...currentRecord, id });
  }
  if (callStatusStage(currentRecord.status) > callStatusStage(nextPatch.status)) {
    delete nextPatch.status;
  }
  return stripLargePayload({
    ...currentRecord,
    ...nextPatch,
    id,
    by: nextPatch.by || currentRecord.by,
    to: nextPatch.to || currentRecord.to,
    serverUpdatedAt: Date.now(),
    liveUpdatedAt: Date.now()
  });
}

async function mirrorRealtimeRecord(collectionName: string, id: string, record: any, livePatch?: any) {
  if (!id || !record) return;
  const safeId = safeRealtimeKey(id);
  const cleanRecord = stripLargePayload({ ...record, id, liveUpdatedAt: Date.now() });

  if (collectionName === "calls") {
    const requestedPatch = stripLargePayload({
      ...(livePatch && typeof livePatch === "object" ? livePatch : cleanRecord),
      id,
      by: livePatch?.by || cleanRecord.by,
      to: livePatch?.to || cleanRecord.to,
      liveUpdatedAt: Date.now()
    });
    const callRef = rtdb.ref(`liveCalls/${safeId}`);
    const transaction = await callRef.transaction((current: any) => {
      return mergeCallRecord(current, requestedPatch, id);
    });
    const mergedCall = transaction.snapshot.val() || cleanRecord;
    await writeRealtimeStoreRecord(collectionName, id, mergedCall);

    const to = String(mergedCall.to || "").trim();
    if (to) {
      const incomingRef = rtdb.ref(`incomingCalls/${safeRealtimeKey(to)}/${safeId}`);
      if (isTerminalCallStatus(mergedCall.status)) {
        await incomingRef.remove();
      } else {
        await incomingRef.update(mergedCall);
      }
    }
    return;
  }

  await writeRealtimeStoreRecord(collectionName, id, cleanRecord);

  if (!REALTIME_COLLECTIONS.has(collectionName)) return;

  if (collectionName === "messages") {
    const chatId = String(cleanRecord.chatId || "").trim();
    const senderId = String(cleanRecord.senderId || cleanRecord.from || "").trim();
    const receiverId = String(cleanRecord.receiverId || cleanRecord.to || "").trim();
    if (!chatId || !senderId || !receiverId) return;
    const now = Date.now();
    const messageRecord = {
      ...cleanRecord,
      chatId,
      senderId,
      receiverId,
      from: cleanRecord.from || senderId,
      to: cleanRecord.to || receiverId,
      serverUpdatedAt: Number(cleanRecord.serverUpdatedAt || now),
    };
    const signalRecord = {
      ...messageRecord,
      liveSignalAt: now,
      liveSignalNonce: `${safeId}_${now}_${Math.random().toString(36).slice(2, 8)}`,
    };
    await rtdb.ref().update({
      [`liveChatMessages/${safeRealtimeKey(chatId)}/${safeId}`]: messageRecord,
      [`liveChatMessageSignals/${safeRealtimeKey(chatId)}/${safeId}`]: signalRecord,
      [`liveUserMessages/${safeRealtimeKey(senderId)}/${safeId}`]: messageRecord,
      [`liveUserMessageSignals/${safeRealtimeKey(senderId)}/${safeId}`]: signalRecord,
      [`liveUserMessages/${safeRealtimeKey(receiverId)}/${safeId}`]: messageRecord,
      [`liveUserMessageSignals/${safeRealtimeKey(receiverId)}/${safeId}`]: signalRecord,
    });
    return;
  }

  if (collectionName === "location_samples") {
    const uid = String(cleanRecord.uid || "").trim();
    const point = realtimeCoordinates(cleanRecord);
    if (!uid || !point) return;
    cleanRecord.lat = point.lat;
    cleanRecord.lng = point.lng;
    cleanRecord.geohash = cleanRecord.geohash || geohashForLocation([point.lat, point.lng]);
    cleanRecord.timestamp = Number(cleanRecord.timestamp || cleanRecord.updatedAt || Date.now());
    cleanRecord.updatedAt = Number(cleanRecord.updatedAt || cleanRecord.timestamp);
    await rtdb.ref(`liveLocations/${safeRealtimeKey(uid)}`).set(cleanRecord);
    return;
  }

  if (collectionName === "encounters") {
    const ownerUid = String(cleanRecord.ownerUid || "").trim();
    if (!ownerUid) return;
    await rtdb.ref(`liveEncounters/${safeRealtimeKey(ownerUid)}/${safeId}`).set(cleanRecord);
    return;
  }

  if (collectionName === "typing") {
    const chatId = String(cleanRecord.chatId || "").trim();
    const userId = String(cleanRecord.userId || "").trim();
    if (!chatId || !userId) return;
    await rtdb.ref(`liveTyping/${safeRealtimeKey(chatId)}/${safeRealtimeKey(userId)}`).set(cleanRecord);
    return;
  }

}

function callHistoryText(call: any) {
  const video = String(call?.type || "voice") === "video";
  const label = video ? "Görüntülü arama" : "Sesli arama";
  const status = String(call?.status || "ringing");
  if (status === "ringing") return `${label} • Arıyor`;
  if (status === "accepted") return `${label} • Açıldı`;
  if (status === "connected") return `${label} • Görüşme devam ediyor`;
  if (status === "rejected") return `Cevapsız ${label.toLocaleLowerCase("tr-TR")} • Kullanıcı meşgul`;
  if (status === "no_answer") return `Cevapsız ${label.toLocaleLowerCase("tr-TR")} • Aramayı kaçırdın`;
  if (status === "ended") {
    const durationSeconds = Math.max(0, Math.floor((Number(call?.endedAt || 0) - Number(call?.connectedAt || 0)) / 1000));
    const duration = durationSeconds > 0
      ? ` • ${Math.floor(durationSeconds / 60)}:${String(durationSeconds % 60).padStart(2, "0")}`
      : "";
    return `${label} • Arama sonlandı${duration}`;
  }
  return `${label} • ${status}`;
}

async function upsertCallHistoryMessage(call: any) {
  const callId = String(call?.id || "").trim();
  const by = String(call?.by || "").trim();
  const to = String(call?.to || "").trim();
  const status = String(call?.status || "").trim();
  if (!callId || !by || !to || !status || call?.quickMatchSessionId) return;

  const now = Date.now();
  const messageId = `call_event_${safeRealtimeKey(callId)}`;
  const message = {
    id: messageId,
    chatId: [by, to].sort().join("_"),
    senderId: by,
    receiverId: to,
    senderName: String(call?.byName || "Kullanıcı"),
    senderPhoto: String(call?.byPhoto || ""),
    text: callHistoryText(call),
    type: "system",
    systemEvent: "call_history",
    callId,
    callType: String(call?.type || "voice"),
    callStatus: status,
    timestamp: Number(call?.timestamp || now),
    delivered: true,
    read: !["rejected", "no_answer"].includes(status),
    serverUpdatedAt: now,
  };
  const historyTransaction = await rtdb.ref(realtimeStoreRecordPath("messages", messageId)).transaction((current: any) => {
    const currentStatus = String(current?.callStatus || "");
    if (isFinalCallStatus(currentStatus)) return current;
    if (callStatusStage(currentStatus) > callStatusStage(status)) return current;
    return message;
  });
  const finalMessage = historyTransaction.snapshot.val() || message;
  await mirrorRealtimeRecord("messages", messageId, finalMessage);
  void db.collection("messages").doc(messageId).set(finalMessage, { merge: true }).catch(error => {
    console.warn(`Call history Firestore backup skipped for ${callId}:`, error);
  });
}

async function deleteRealtimeRecord(collectionName: string, id: string, record?: any) {
  if (!id) return;
  await deleteRealtimeStoreRecord(collectionName, id);
  if (!REALTIME_COLLECTIONS.has(collectionName)) return;
  const safeId = safeRealtimeKey(id);
  if (collectionName === "messages") {
    const chatId = String(record?.chatId || "").trim();
    const senderId = String(record?.senderId || record?.from || "").trim();
    const receiverId = String(record?.receiverId || record?.to || "").trim();
    const updates: Record<string, null> = {};
    if (chatId) {
      updates[`liveChatMessages/${safeRealtimeKey(chatId)}/${safeId}`] = null;
      updates[`liveChatMessageSignals/${safeRealtimeKey(chatId)}/${safeId}`] = null;
    }
    [senderId, receiverId].filter(Boolean).forEach(uid => {
      updates[`liveUserMessages/${safeRealtimeKey(uid)}/${safeId}`] = null;
      updates[`liveUserMessageSignals/${safeRealtimeKey(uid)}/${safeId}`] = null;
    });
    if (Object.keys(updates).length) await rtdb.ref().update(updates);
    return;
  }
  if (collectionName === "calls") {
    const updates: Record<string, any> = { [`liveCalls/${safeId}`]: null };
    const to = String(record?.to || "").trim();
    if (to) updates[`incomingCalls/${safeRealtimeKey(to)}/${safeId}`] = null;
    await rtdb.ref().update(updates);
    return;
  }
  if (collectionName === "typing") {
    const chatId = String(record?.chatId || "").trim();
    const userId = String(record?.userId || "").trim();
    if (chatId && userId) await rtdb.ref(`liveTyping/${safeRealtimeKey(chatId)}/${safeRealtimeKey(userId)}`).remove();
    return;
  }
  if (collectionName === "encounters") {
    const ownerUid = String(record?.ownerUid || "").trim();
    if (ownerUid) await rtdb.ref(`liveEncounters/${safeRealtimeKey(ownerUid)}/${safeId}`).remove();
    return;
  }
  if (collectionName === "location_samples") {
    const uid = String(record?.uid || "").trim();
    if (!uid) return;
    const liveRef = rtdb.ref(`liveLocations/${safeRealtimeKey(uid)}`);
    const liveSnapshot = await liveRef.get();
    const liveTimestamp = Number(liveSnapshot.val()?.timestamp || liveSnapshot.val()?.updatedAt || 0);
    const deletedTimestamp = Number(record?.timestamp || record?.updatedAt || 0);
    if (!liveTimestamp || !deletedTimestamp || liveTimestamp <= deletedTimestamp) await liveRef.remove();
  }
}

function recordTimestamp(record: any) {
  return Number(record?.serverUpdatedAt || record?.timestamp || record?.createdAt || record?.updatedAt || 0);
}

function recordReferencesUid(value: any, uid: string): boolean {
  if (!uid || value === null || value === undefined) return false;
  if (typeof value === "string") return value === uid || value.includes(uid);
  if (typeof value !== "object") return false;
  if (Array.isArray(value)) return value.some(item => recordReferencesUid(item, uid));
  return Object.values(value).some(item => recordReferencesUid(item, uid));
}

function firstProfilePhoto(...sources: any[]) {
  for (const source of sources) {
    if (!source) continue;
    if (typeof source === "string" && source.trim()) return source.trim();
    const photos = Array.isArray(source.photos) ? source.photos : [];
    for (const photo of photos) {
      if (typeof photo === "string" && photo.trim()) return photo.trim();
      if (photo?.url) return String(photo.url);
    }
    if (source.photoUrl) return String(source.photoUrl);
    if (source.photoURL) return String(source.photoURL);
    if (source.avatar) return String(source.avatar);
  }
  return "";
}

function pushTokenRecordKey(token: string) {
  let hash = 0;
  for (let i = 0; i < token.length; i += 1) {
    hash = ((hash << 5) - hash) + token.charCodeAt(i);
    hash |= 0;
  }
  return `device_${Math.abs(hash).toString(36)}`;
}

function withoutPushToken(record: any, token: string) {
  const previous = record && typeof record === "object" ? record : {};
  const pushTokens = previous.pushTokens && typeof previous.pushTokens === "object"
    ? { ...previous.pushTokens }
    : {};
  let changed = false;

  Object.entries(pushTokens).forEach(([key, item]: [string, any]) => {
    const storedToken = typeof item === "string" ? item : item?.token;
    if (storedToken === token) {
      delete pushTokens[key];
      changed = true;
    }
  });

  const nextPrimaryToken = previous.pushToken === token ? "" : String(previous.pushToken || "");
  if (nextPrimaryToken !== previous.pushToken) changed = true;

  return {
    changed,
    record: {
      ...previous,
      pushToken: nextPrimaryToken,
      pushTokens,
      pushEnabled: Boolean(nextPrimaryToken || Object.keys(pushTokens).length),
      pushTokenUpdatedAt: Date.now(),
      serverUpdatedAt: Date.now()
    }
  };
}

function collectPushTokensForUser(uid: string, userRecord: any) {
  const tokens = new Set<string>();
  const addToken = (token: any, ownerUid?: any, active = true) => {
    const normalized = String(token || "").trim();
    if (!normalized || active === false) return;
    if (ownerUid && String(ownerUid) !== uid) return;
    tokens.add(normalized);
  };

  addToken(userRecord?.pushToken, userRecord?.uid || uid, userRecord?.pushEnabled !== false);
  Object.values(userRecord?.pushTokens || {}).forEach((item: any) => {
    if (typeof item === "string") addToken(item, uid, true);
    else addToken(item?.token, item?.ownerUid || uid, item?.active !== false);
  });
  return Array.from(tokens);
}

async function sendPushToTokens(params: {
  tokens: string[];
  title: string;
  body: string;
  data: Record<string, string>;
  ttlMs: number;
  imageUrl?: string;
  channelId?: string;
  systemNotification?: boolean;
}) {
  const tokens = Array.from(new Set(params.tokens.filter(Boolean)));
  if (tokens.length === 0) {
    return { ok: false, reason: "no_push_tokens", sent: 0, failed: 0, tokenCount: 0 };
  }

  const data = Object.fromEntries(
    Object.entries({
      ...params.data,
      imageUrl: params.imageUrl || params.data.imageUrl || "",
      title: params.title,
      body: params.body
    }).map(([key, value]) => [key, String(value ?? "")])
  );
  const notificationImageUrl = /^https?:\/\//i.test(String(params.imageUrl || "").trim())
    ? String(params.imageUrl).trim()
    : "";

  const response = await admin.messaging().sendEachForMulticast({
    tokens,
    data,
    ...(params.systemNotification ? {
      notification: {
        title: params.title,
        body: params.body,
        ...(notificationImageUrl ? { imageUrl: notificationImageUrl } : {})
      }
    } : {}),
    android: {
      priority: "high",
      ttl: params.ttlMs,
      ...(params.systemNotification ? {
        notification: {
          channelId: params.channelId || "tiome-events-v2",
          icon: "ic_launcher",
          sound: "default",
          priority: "high",
          visibility: "private"
        }
      } : {})
    }
  });

  return {
    ok: response.successCount > 0,
    sent: response.successCount,
    failed: response.failureCount,
    tokenCount: tokens.length
  };
}

function parseDataUrl(dataUrl: string) {
  const marker = /;base64,/i.exec(dataUrl);
  if (!dataUrl.startsWith("data:") || !marker || marker.index <= 5) {
    throw new Error("Gecersiz medya verisi.");
  }
  const metadata = dataUrl.slice(5, marker.index);
  const contentType = metadata.split(";", 1)[0].trim().toLowerCase();
  const base64Data = dataUrl.slice(marker.index + marker[0].length).replace(/\s/g, "");
  if (!/^[a-z0-9][a-z0-9.+-]*\/[a-z0-9][a-z0-9.+-]*$/i.test(contentType) || !base64Data) {
    throw new Error("Gecersiz medya tipi.");
  }
  return { contentType, base64Data };
}

function mediaKind(contentType: string) {
  if (contentType.startsWith("image/")) return "image";
  if (contentType.startsWith("audio/")) return "audio";
  if (contentType.startsWith("video/")) return "video";
  return "";
}

function maxBytesForMedia(kind: string) {
  if (kind === "video") return 16 * 1024 * 1024;
  if (kind === "audio") return 12 * 1024 * 1024;
  return 8 * 1024 * 1024;
}

function extensionForContentType(contentType: string) {
  const map: Record<string, string> = {
    "image/jpeg": "jpg",
    "image/jpg": "jpg",
    "image/png": "png",
    "image/webp": "webp",
    "image/gif": "gif",
    "audio/mpeg": "mp3",
    "audio/mp3": "mp3",
    "audio/mp4": "m4a",
    "audio/aac": "aac",
    "audio/webm": "webm",
    "audio/ogg": "ogg",
    "video/mp4": "mp4",
    "video/webm": "webm",
    "video/quicktime": "mov"
  };
  return map[contentType] || contentType.split("/")[1]?.replace(/[^a-z0-9]/gi, "") || "bin";
}

function sanitizeMediaPath(value: string) {
  return String(value || "media")
    .trim()
    .replace(/^\/+/, "")
    .replace(/[^a-zA-Z0-9/_-]/g, "_")
    .replace(/\/+/g, "/")
    .slice(0, 220) || "media";
}

function firebaseStorageDownloadUrl(storagePath: string, token: string) {
  return `https://firebasestorage.googleapis.com/v0/b/${bucket.name}/o/${encodeURIComponent(storagePath)}?alt=media&token=${encodeURIComponent(token)}`;
}

function buildReportFallback(payload: any) {
  const messages = Array.isArray(payload?.messages) ? payload.messages : [];
  const text = [
    ...messages.map((message: any) => String(message?.text || "")),
    String(payload?.storyContext?.text || "")
  ].join("\n").toLowerCase();
  const hasVisualEvidence = Boolean(parseReportEvidenceImage(payload)?.data);
  const severePatterns = [
    /tecavuz|rape|child abuse|csae|çocuk istismar|cocuk istismar|ter[oö]r|terror/,
    /öldür|oldur|kill you|threat|tehdit/,
    /nude|çıplak|ciplak|sexual assault|taciz|harass/
  ];
  const severe = severePatterns.some(pattern => pattern.test(text));
  return {
    valid: severe,
    bannedUserId: severe ? String(payload?.reportedId || "") : "",
    banDurationDays: severe ? 30 : 0,
    reason: severe ? "Doğrulanabilir ağır ihlal sinyali" : "Yetersiz kanıt",
    aiAnalysis: severe
      ? "Mesaj geçmişinde ciddi güvenlik ihlali olabilecek içerik bulundu. Kullanıcı güvenliği için yaptırım önerildi."
      : "Kesin ve doğrulanabilir kanıt bulunamadığı için ban uygulanmadı.",
    reporterPenaltyMinutes: severe || hasVisualEvidence ? 0 : 1,
    reporterPenaltyReason: severe || hasVisualEvidence ? "" : "Kanıt yetersiz rapor için kısa güvenlik molası."
  };
}

function parseReportEvidenceImage(payload: any) {
  const dataUrl = String(payload?.storyEvidence?.dataUrl || payload?.liveCallEvidence?.dataUrl || "");
  const match = dataUrl.match(/^data:(image\/(?:jpeg|png|webp));base64,([a-z0-9+/=]+)$/i);
  if (!match) return null;
  const bytes = Buffer.from(match[2], "base64");
  if (!bytes.length || bytes.length > 900_000) return null;
  return {
    mimeType: match[1].toLowerCase(),
    data: bytes.toString("base64")
  };
}

async function analyzeReportWithGemini(payload: any) {
  const apiKey = process.env.GEMINI_API_KEY || process.env.VITE_GEMINI_API_KEY || process.env.VITE_GEMINI_API_KEY_SAFE || "";
  const projectId = process.env.GOOGLE_CLOUD_PROJECT
    || process.env.GCLOUD_PROJECT
    || String(admin.app().options.projectId || "");
  if (!apiKey && !projectId) return null;

  const clients: GoogleGenAI[] = [];
  if (apiKey) clients.push(new GoogleGenAI({ apiKey }));
  if (projectId) {
    clients.push(new GoogleGenAI({
      vertexai: true,
      project: projectId,
      location: process.env.GEMINI_VERTEX_LOCATION || "global"
    }));
  }
  const messages = Array.isArray(payload?.messages) ? payload.messages.slice(-80) : [];
  const reportEvidenceImage = parseReportEvidenceImage(payload);
  const prompt = [
    "You are a cautious dating-app safety judge.",
    "If an image is attached, it is either a frame captured from the reported user's live video at the exact report moment or a compressed still/current-video frame from the reported story.",
    "When reportContext is story, judge the attached image and storyContext text as the primary evidence. Do not treat the reporter's claim as proof.",
    "Judge visual evidence together with the report reason and messages. Do not infer violations that are not visually evident.",
    "Ban only with concrete evidence of threats, sexual harassment, terrorism, CSAE, or clearly illegal abuse.",
    "Do not ban for insults, profanity, rejection, or ambiguous evidence.",
    "Write the reason and analysis fields in clear Turkish.",
    "Return strict JSON.",
    JSON.stringify({
      reportReason: payload?.reportReason || "",
      reporterId: payload?.reporterId || "",
      reportedId: payload?.reportedId || "",
      reportContext: payload?.reportContext || "chat",
      quickMatchSessionId: payload?.quickMatchSessionId || "",
      storyContext: payload?.storyContext || null,
      storyEvidence: payload?.storyEvidence
        ? {
            kind: payload.storyEvidence.kind || "story_frame",
            sourceType: payload.storyEvidence.sourceType || "",
            mimeType: payload.storyEvidence.mimeType || "image/jpeg",
            hash: payload.storyEvidence.hash || "",
            size: Number(payload.storyEvidence.size || 0),
            hasDataUrl: Boolean(payload.storyEvidence.dataUrl)
          }
        : null,
      liveCallEvidence: payload?.liveCallEvidence
        ? {
            kind: payload.liveCallEvidence.kind || "video_frame",
            mimeType: payload.liveCallEvidence.mimeType || "image/jpeg",
            hash: payload.liveCallEvidence.hash || "",
            size: Number(payload.liveCallEvidence.size || 0),
            hasDataUrl: Boolean(payload.liveCallEvidence.dataUrl)
          }
        : null,
      messages
    })
  ].join("\n");

  let lastError: unknown = null;
  for (const ai of clients) {
    try {
      const result = await ai.models.generateContent({
        model: process.env.GEMINI_MODEL || "gemini-3.5-flash-lite",
        contents: reportEvidenceImage
          ? [
              {
                inlineData: {
                  mimeType: reportEvidenceImage.mimeType,
                  data: reportEvidenceImage.data
                }
              },
              prompt
            ]
          : prompt,
        config: {
          responseMimeType: "application/json",
          responseSchema: {
            type: Type.OBJECT,
            properties: {
              valid: { type: Type.BOOLEAN },
              bannedUserId: { type: Type.STRING },
              banDurationDays: { type: Type.NUMBER },
              reason: { type: Type.STRING },
              aiAnalysis: { type: Type.STRING },
              reporterPenaltyMinutes: { type: Type.NUMBER },
              reporterPenaltyReason: { type: Type.STRING }
            },
            required: ["valid", "bannedUserId", "banDurationDays", "reason", "aiAnalysis"]
          }
        }
      });
      return JSON.parse(result.text || "{}");
    } catch (error) {
      lastError = error;
    }
  }
  if (lastError) throw lastError;
  return null;
}

let stripeClient: Stripe | null = null;
function getStripe() {
  const secretKey = process.env.STRIPE_SECRET_KEY;
  if (!secretKey) return null;
  if (!stripeClient) {
    stripeClient = new Stripe(secretKey, { apiVersion: "2026-06-24.dahlia" as any });
  }
  return stripeClient;
}

function getStripeObjectId(value: string | { id?: string } | null | undefined) {
  if (!value) return "";
  return typeof value === "string" ? value : value.id || "";
}

app.get("/api/store/health", async (_req, res) => {
  const probes: Record<string, any> = {
    usersReadable: false,
    usersHasData: false,
    realtimeReadable: false
  };
  try {
    await rtdb.ref("__health").limitToFirst(1).get();
    probes.realtimeReadable = true;
  } catch (error: any) {
    probes.realtimeError = error.message || "Realtime Database health error";
  }

  try {
    const snapshot = await db.collection("users").limit(1).get();
    probes.usersReadable = true;
    probes.usersHasData = !snapshot.empty;
  } catch (error: any) {
    probes.firestoreError = error.message || "Firestore health error";
  }

  const ok = Boolean(probes.realtimeReadable || probes.usersReadable);
  return res.status(ok ? 200 : 500).json({
    ok,
    storeType: "firebase-firestore",
    mediaStore: `firebase-storage:${bucket.name}`,
    pushConfigured: true,
    realtimeStore: `firebase-rtdb:${REALTIME_DATABASE_URL}`,
    updatedAt: Date.now(),
    databaseId: FIRESTORE_DATABASE_ID,
    probes
  });
});

app.get("/api/users/username-available", async (req, res) => {
  try {
    const uid = await authenticatedUid(req);
    const username = String(req.query.username || "")
      .trim()
      .toLowerCase()
      .replace(/^@+/, "")
      .replace(/[^a-z0-9._]/g, "")
      .slice(0, 10);
    const valid = /^[a-z][a-z0-9._]{1,9}$/.test(username);
    if (!valid) {
      return res.json({ username, valid: false, available: false });
    }

    const checks = await Promise.allSettled([
      rtdb.ref(realtimeStoreBasePath("users")).orderByChild("usernameLower").equalTo(username).limitToFirst(5).get(),
      rtdb.ref(realtimeStoreBasePath("users")).orderByChild("username").equalTo(username).limitToFirst(5).get(),
      withFirestoreTimeout(
        db.collection("users").where("usernameLower", "==", username).limit(5).get(),
        "Firestore kullanıcı adı uygunluk kontrolü"
      ),
      withFirestoreTimeout(
        db.collection("users").where("username", "==", username).limit(5).get(),
        "Firestore eski kullanıcı adı uygunluk kontrolü"
      )
    ]);

    const matchedUids = new Set<string>();
    checks.slice(0, 2).forEach(result => {
      if (result.status !== "fulfilled") return;
      Object.entries((result.value as any).val() || {}).forEach(([id, value]: [string, any]) => {
        matchedUids.add(String(value?.uid || value?.id || id));
      });
    });
    checks.slice(2).forEach(result => {
      if (result.status !== "fulfilled") return;
      (result.value as any).docs.forEach((document: any) => matchedUids.add(String(document.id)));
    });
    if (checks.every(result => result.status === "rejected")) {
      return res.status(503).json({ error: "Kullanıcı adı şu anda kontrol edilemedi." });
    }

    const takenByAnotherUser = [...matchedUids].some(matchedUid => matchedUid && matchedUid !== uid);
    res.set("Cache-Control", "private, no-store");
    return res.json({
      username,
      valid: true,
      available: !takenByAnotherUser
    });
  } catch (error: any) {
    const message = String(error?.message || "");
    return res.status(message === "AUTH_REQUIRED" ? 401 : 500).json({
      error: message === "AUTH_REQUIRED" ? "Kimlik doğrulaması gerekli." : (message || "Kullanıcı adı kontrol edilemedi.")
    });
  }
});

app.get("/api/users/search", async (req, res) => {
  let firestoreError: any = null;
  try {
    const username = String(req.query.username || "")
      .trim()
      .toLowerCase()
      .replace(/^@+/, "")
      .replace(/[^a-z0-9._]/g, "")
      .slice(0, 10);
    if (username.length < 2) return res.json([]);
    const limitValue = Math.min(Math.max(Number(req.query.limit || MAX_USERNAME_SEARCH_RESULTS), 1), MAX_USERNAME_SEARCH_RESULTS);
    const snapshot = await withFirestoreTimeout(db.collection("users")
      .orderBy("usernameLower")
      .startAt(username)
      .endAt(`${username}\uf8ff`)
      .limit(limitValue)
      .get(), "Firestore kullanıcı adı araması");
    return res.json(snapshot.docs.map(documentToRecord).filter(Boolean));
  } catch (error: any) {
    firestoreError = error;
  }

  try {
    const username = String(req.query.username || "");
    const limitValue = Math.min(Math.max(Number(req.query.limit || MAX_USERNAME_SEARCH_RESULTS), 1), MAX_USERNAME_SEARCH_RESULTS);
    const records = await searchRealtimeUsersByUsername(username, limitValue);
    return res.json(records.map((record: any) => ({ ...record, fallbackStore: "firebase-rtdb" })));
  } catch (realtimeError: any) {
    return res.status(500).json({
      error: `Kullanıcı adı araması tamamlanamadı. Firestore: ${errorMessage(firestoreError)} | RTDB: ${errorMessage(realtimeError)}`
    });
  }
});

// Story viewer data lives outside the public story record. Only the story owner
// may read it, while each signed-in viewer can create one deterministic entry.
app.post("/api/stories/:storyId/views", async (req, res) => {
  try {
    const decoded = await authenticatedToken(req);
    const viewerUid = String(decoded.uid || "").trim();
    const storyId = String(req.params.storyId || "").trim();
    if (!viewerUid || !storyId) return res.status(400).json({ error: "Hikaye görüntüleme bilgisi eksik." });

    const story = await loadStoryForViewAccess(storyId);
    if (!story) return res.status(404).json({ error: "Hikaye bulunamadı." });
    const expiresAt = storyExpiryTimestamp(story);
    if (!expiresAt || expiresAt <= Date.now()) {
      await removeStoryViewData(storyId).catch(() => undefined);
      return res.status(410).json({ error: "Hikayenin süresi doldu." });
    }
    const ownerUid = String(story.userId || "").trim();
    if (!ownerUid) return res.status(400).json({ error: "Hikaye sahibi bulunamadı." });

    if (ownerUid === viewerUid) {
      return res.json({ ok: true, recorded: false, ignored: "owner" });
    }

    await ensureStoryViewMeta(storyId, story);

    const viewedAt = Date.now();
    const viewer = await loadStoryViewerSnapshot(viewerUid);
    const viewRef = rtdb.ref(`${storyViewsPath(storyId)}/${safeRealtimeKey(viewerUid)}`);
    const result = await viewRef.transaction((current: any) => {
      if (current && typeof current === "object") return;
      return {
        ...viewer,
        storyId,
        viewedAt,
        expiresAt,
      };
    }, undefined, false);

    // The deterministic ledger makes a retry finish an interrupted count exactly once.
    await countStoryViewOnce(storyId, ownerUid, expiresAt, viewerUid);

    res.set("Cache-Control", "private, no-store");
    return res.json({ ok: true, recorded: result.committed, viewedAt });
  } catch (error: any) {
    const message = String(error?.message || "");
    return res.status(Number(error?.statusCode || (message === "AUTH_REQUIRED" ? 401 : 500))).json({
      error: message === "AUTH_REQUIRED" ? "Kimlik doğrulaması gerekli." : (message || "Hikaye görüntülemesi kaydedilemedi."),
    });
  }
});

app.get("/api/stories/:storyId/viewers", async (req, res) => {
  try {
    const storyId = String(req.params.storyId || "").trim();
    if (!storyId) return res.status(400).json({ error: "Hikaye bilgisi eksik." });
    const { story } = await resolveStoryOwner(req, storyId);
    const metaSnapshot = await rtdb.ref(storyViewMetaPath(storyId)).get();
    const meta = metaSnapshot.val() || {};
    const requestedLimit = Number(req.query.limit ?? STORY_VIEWER_PAGE_LIMIT);
    const listLimit = Math.min(Math.max(requestedLimit, 0), STORY_VIEWER_PAGE_LIMIT);
    const viewers: any[] = [];
    if (listLimit > 0) {
      const snapshot = await rtdb.ref(storyViewsPath(storyId))
        .orderByChild("viewedAt")
        .limitToLast(listLimit)
        .get();
      snapshot.forEach(child => {
        const value = child.val();
        if (!value || typeof value !== "object") return;
        viewers.push({
          viewerId: String(value.viewerId || child.key || ""),
          viewerName: String(value.viewerName || "Tiome kullanıcısı"),
          viewerPhoto: String(value.viewerPhoto || ""),
          viewedAt: Number(value.viewedAt || 0),
        });
      });
    }
    viewers.sort((first, second) => Number(second.viewedAt || 0) - Number(first.viewedAt || 0));
    res.set("Cache-Control", "private, no-store");
    return res.json({
      storyId,
      viewCount: Math.max(Number(meta?.viewCount || 0), viewers.length),
      viewers,
    });
  } catch (error: any) {
    const message = String(error?.message || "");
    return res.status(Number(error?.statusCode || (message === "AUTH_REQUIRED" ? 401 : 500))).json({
      error: message === "AUTH_REQUIRED" ? "Kimlik doğrulaması gerekli." : (message || "Hikaye görüntüleyenleri yüklenemedi."),
    });
  }
});

app.get("/api/store/events", (req, res) => {
  res.setHeader("Content-Type", "text/event-stream");
  res.setHeader("Cache-Control", "no-cache, no-transform");
  res.setHeader("Connection", "keep-alive");
  res.setHeader("X-Accel-Buffering", "no");
  res.write(`retry: 3000\nevent: store-change\ndata: ${JSON.stringify({ collection: "*", action: "updated", storeType: "firebase-firestore", timestamp: Date.now() })}\n\n`);
  const heartbeat = setInterval(() => {
    try {
      res.write(`event: heartbeat\ndata: ${Date.now()}\n\n`);
    } catch {
      clearInterval(heartbeat);
    }
  }, 25000);
  req.on("close", () => clearInterval(heartbeat));
});

app.get("/api/store/users/:uid", async (req, res) => {
  let firestoreError: any = null;
  try {
    const record = documentToRecord(await withFirestoreTimeout(
      db.collection("users").doc(req.params.uid).get(),
      `Firestore users/${req.params.uid} okuma`
    ));
    if (!record) return res.status(404).json({ error: "Kullanıcı bulunamadı." });
    return res.json(record);
  } catch (error: any) {
    firestoreError = error;
  }

  try {
    const record = await readRealtimeStoreRecord("users", req.params.uid);
    if (record) return res.json({ ...record, fallbackStore: "firebase-rtdb" });
    return res.status(503).json({
      error: `Kullanıcı Firestore kotası/erişimi nedeniyle okunamadı ve RTDB yedeğinde bulunamadı. Firestore: ${errorMessage(firestoreError)}`
    });
  } catch (realtimeError: any) {
    return res.status(500).json({
      error: `Kullanıcı okunamadı. Firestore: ${errorMessage(firestoreError)} | RTDB: ${errorMessage(realtimeError)}`
    });
  }
});

app.get("/api/store/users-by-email/:email", async (req, res) => {
  let firestoreError: any = null;
  const email = decodeURIComponent(req.params.email).toLowerCase();
  try {
    const snapshot = await withFirestoreTimeout(
      db.collection("users").where("email", "==", email).limit(1).get(),
      "Firestore e-posta ile kullanıcı okuma"
    );
    const record = snapshot.empty ? null : documentToRecord(snapshot.docs[0]);
    if (!record) return res.status(404).json({ error: "Kullanıcı bulunamadı." });
    return res.json(record);
  } catch (error: any) {
    firestoreError = error;
  }

  try {
    const records = await queryRealtimeStoreRecords("users", "email", email, 1);
    if (records[0]) return res.json({ ...records[0], fallbackStore: "firebase-rtdb" });
    const lowerRecords = await queryRealtimeStoreRecords("users", "emailLower", email, 1);
    if (lowerRecords[0]) return res.json({ ...lowerRecords[0], fallbackStore: "firebase-rtdb" });
    return res.status(503).json({
      error: `Kullanıcı Firestore kotası/erişimi nedeniyle okunamadı ve RTDB yedeğinde bulunamadı. Firestore: ${errorMessage(firestoreError)}`
    });
  } catch (realtimeError: any) {
    return res.status(500).json({
      error: `Kullanıcı okunamadı. Firestore: ${errorMessage(firestoreError)} | RTDB: ${errorMessage(realtimeError)}`
    });
  }
});

app.post("/api/users/claim-provisioned-profile", async (req, res) => {
  try {
    const decoded = await authenticatedToken(req);
    const uid = String(decoded.uid || "").trim();
    const email = String(decoded.email || "").trim().toLowerCase();
    const recordId = String(req.body?.recordId || "").trim();
    if (!uid || !email || decoded.email_verified !== true) {
      return res.status(403).json({ error: "Doğrulanmış Google e-posta hesabı gerekli." });
    }
    if (!recordId) return res.status(400).json({ error: "Aktarılacak profil kaydı eksik." });

    const sourceRef = db.collection("users").doc(recordId);
    const sourceSnapshot = await withFirestoreTimeout(sourceRef.get(), "Hazırlanmış profil okuma").catch(() => null);
    const source = (sourceSnapshot ? documentToRecord(sourceSnapshot) : null)
      || await readRealtimeStoreRecord("users", recordId).catch(() => null);
    if (!source) return res.status(404).json({ error: "Hazırlanmış profil bulunamadı." });

    const sourceEmail = String(source.emailLower || source.email || "").trim().toLowerCase();
    const isPending = Boolean(source.pendingGoogleAccount || source.profileClaimed === false);
    if (sourceEmail !== email) return res.status(403).json({ error: "Profil bu Google e-posta hesabına ait değil." });
    if (!isPending && recordId === uid) return res.json({ ok: true, profile: source });
    if (!isPending && recordId !== uid) return res.status(409).json({ error: "Profil daha önce başka bir hesaba aktarılmış." });

    const now = Date.now();
    const profile: any = {
      ...source,
      id: uid,
      uid,
      email,
      emailLower: email,
      pendingGoogleAccount: false,
      profileClaimed: true,
      claimedAt: now,
      claimedFromRecordId: recordId,
      isDiscoveryHidden: Boolean(source.pendingDiscoveryHidden),
      serverUpdatedAt: now,
    };
    delete profile.pendingDiscoveryHidden;
    delete profile.provisioningRecordId;
    delete profile.fallbackStore;

    const targetRef = db.collection("users").doc(uid);
    const batch = db.batch();
    batch.set(targetRef, profile, { merge: true });
    if (recordId !== uid) batch.delete(sourceRef);
    await withFirestoreTimeout(batch.commit(), "Google profil aktarımı");

    const realtimeUpdates: Record<string, any> = {
      [`${realtimeStoreBasePath("users")}/${safeRealtimeKey(uid)}`]: profile,
    };
    if (recordId !== uid) {
      realtimeUpdates[`${realtimeStoreBasePath("users")}/${safeRealtimeKey(recordId)}`] = null;
    }
    const realtimeMirrored = await rtdb.ref().update(realtimeUpdates).then(() => true).catch(error => {
      console.warn("Google profil aktarımı RTDB yedeğine yazılamadı:", error);
      return false;
    });
    return res.json({ ok: true, profile, realtimeMirrored });
  } catch (error: any) {
    const message = String(error?.message || "");
    const isAuthError = message === "AUTH_REQUIRED" || String(error?.code || "").startsWith("auth/");
    return res.status(isAuthError ? 401 : 500).json({
      error: isAuthError ? "Google oturumu geçersiz veya süresi dolmuş." : (message || "Google profili aktarılamadı.")
    });
  }
});

app.get("/api/chats/:chatId/messages", async (req, res) => {
  try {
    const uid = await authenticatedUid(req);
    const chatId = String(req.params.chatId || "").trim();
    const pageSize = Math.min(Math.max(Number(req.query.limit || 24), 1), 90);
    const beforeTimestamp = Math.max(0, Number(req.query.beforeTimestamp || 0));
    const beforeId = safeRealtimeKey(String(req.query.beforeId || ""));
    if (!chatId) return res.status(400).json({ error: "Sohbet kimliği eksik." });

    let messageQuery = rtdb.ref(`liveChatMessages/${safeRealtimeKey(chatId)}`)
      .orderByChild("timestamp");
    if (beforeTimestamp > 0) messageQuery = messageQuery.endAt(beforeTimestamp, beforeId || undefined);
    const snapshot = await messageQuery.limitToLast(pageSize + (beforeTimestamp > 0 ? 2 : 1)).get();
    const raw = snapshot.val() || {};
    const records = Object.entries(raw)
      .map(([id, value]: [string, any]) => ({ ...(value || {}), id: value?.id || id }))
      .filter((record: any) => (
        record.chatId === chatId
        && (record.senderId === uid || record.receiverId === uid)
        && !(beforeTimestamp > 0 && Number(record.timestamp || 0) === beforeTimestamp && safeRealtimeKey(record.id) === beforeId)
      ))
      .sort((first: any, second: any) => (
        Number(first.timestamp || 0) - Number(second.timestamp || 0)
        || String(first.id || "").localeCompare(String(second.id || ""))
      ));

    return res.json({ messages: records.slice(-pageSize), hasMore: records.length > pageSize });
  } catch (error: any) {
    const message = String(error?.message || "");
    const isAuthError = message === "AUTH_REQUIRED" || String(error?.code || "").startsWith("auth/");
    return res.status(isAuthError ? 401 : 500).json({
      error: isAuthError ? "Sohbet geçmişi için yeniden giriş gerekli." : (message || "Sohbet geçmişi yüklenemedi.")
    });
  }
});

function swipeAction(record: any): boolean {
  return ["like", "liked", "matched", "pass", "passed"].includes(String(record?.action || record?.status || ""));
}

function swipeTime(record: any): number {
  return Number(record?.timestamp || 0) || recordTimestamp(record);
}

// Both stores can contain valid account actions. An available but incomplete Firestore query is not authoritative.
async function readMergedSwipeRecords<T>(firestore: Promise<T>, realtime: Promise<T>): Promise<T[]> {
  const [primary, mirror] = await Promise.allSettled([firestore, realtime]);
  if (primary.status === "rejected" && mirror.status === "rejected") {
    throw Object.assign(new Error("Swipe history temporarily unavailable."), {statusCode: 503});
  }
  return [mirror, primary].flatMap(result => result.status === "fulfilled" ? [result.value] : []);
}

function swipeHistoryError(res: express.Response, error: any) {
  const authError = error?.message === "AUTH_REQUIRED" || String(error?.code || "").startsWith("auth/");
  const status = authError ? 401 : Number(error?.statusCode || 503);
  return res.status(status).json({error: status === 503 ? "Swipe history temporarily unavailable." : "Swipe access denied."});
}

app.get("/api/store/swipes/:id", async (req, res) => {
  try {
    const uid = await authenticatedUid(req);
    const sources = await readMergedSwipeRecords(
      withFirestoreTimeout(db.collection("swipes").doc(req.params.id).get(), "Firestore swipe lookup").then(documentToRecord),
      readRealtimeStoreRecord("swipes", req.params.id),
    );
    const swipe = sources.filter(row => swipeAction(row) && req.params.id === row.from + "_" + row.to)
      .sort((a, b) => swipeTime(b) - swipeTime(a))[0];
    if (!swipe) return res.status(404).json({error: "Swipe not found."});
    if (swipe.from !== uid && swipe.to !== uid) return res.status(403).json({error: "Swipe access denied."});
    return res.set("Cache-Control", "no-store").json(swipe);
  } catch (error) { return swipeHistoryError(res, error); }
});

app.get("/api/store/swipes", async (req, res) => {
  try {
    const uid = await authenticatedUid(req);
    const field = String(req.query.field || "");
    if ((field !== "from" && field !== "to") || req.query.eq !== uid) {
      return res.status(403).json({error: "Swipe access denied."});
    }
    const limit = Math.max(1, Math.min(MAX_QUERY_LIMIT, Math.floor(Number(req.query.limit) || 100)));
    const since = Math.max(0, Number(req.query.since) || 0);
    const sources = await readMergedSwipeRecords(
      withFirestoreTimeout(db.collection("swipes").where(field, "==", uid).limit(MAX_QUERY_LIMIT).get(),
        "Firestore swipe history").then(snapshot => snapshot.docs.map(documentToRecord)),
      queryRealtimeStoreRecords("swipes", field, uid, MAX_QUERY_LIMIT),
    );
    const latest = new Map<string, any>();
    for (const row of sources.flat()) {
      if (!swipeAction(row) || row[field] !== uid || !row.from || !row.to || row.from === row.to) continue;
      const pair = row.from + "_" + row.to;
      const previous = latest.get(pair);
      if (!previous || swipeTime(row) > swipeTime(previous)) latest.set(pair, row);
    }
    const rows = [...latest.values()].filter(row => !since || recordTimestamp(row) > since)
      .sort((a, b) => swipeTime(b) - swipeTime(a)).slice(0, limit);
    if (String(req.query.order).toLowerCase() === "asc") rows.reverse();
    return res.set("Cache-Control", "no-store").json(rows);
  } catch (error) { return swipeHistoryError(res, error); }
});

app.get("/api/store/:collection/:id", async (req, res) => {
  let collectionName = "";
  let firestoreError: any = null;
  try {
    collectionName = safeCollectionName(req.params.collection);
    const record = documentToRecord(await withFirestoreTimeout(
      db.collection(collectionName).doc(req.params.id).get(),
      `Firestore ${collectionName}/${req.params.id} okuma`
    ));
    if (!record) return res.status(404).json({ error: "Kayıt bulunamadı." });
    return res.json(publicStoreRecord(collectionName, record));
  } catch (error: any) {
    firestoreError = error;
  }

  try {
    collectionName = collectionName || safeCollectionName(req.params.collection);
    const record = await readRealtimeStoreRecord(collectionName, req.params.id);
    if (record) return res.json(publicStoreRecord(collectionName, { ...record, fallbackStore: "firebase-rtdb" }));
    return res.status(503).json({
      error: `Kayıt Firestore kotası/erişimi nedeniyle okunamadı ve RTDB yedeğinde bulunamadı. Firestore: ${errorMessage(firestoreError)}`
    });
  } catch (realtimeError: any) {
    return res.status(500).json({
      error: `Kayıt okunamadı. Firestore: ${errorMessage(firestoreError)} | RTDB: ${errorMessage(realtimeError)}`
    });
  }
});

app.get("/api/store/:collection", async (req, res) => {
  let collectionName = "";
  let firestoreError: any = null;
  const field = String(req.query.field || "");
  const eq = req.query.eq !== undefined ? String(req.query.eq) : "";
  const limitValue = Math.min(Math.max(Number(req.query.limit || 100), 1), MAX_QUERY_LIMIT);
  const ascending = String(req.query.order || "").toLowerCase() === "asc";
  const since = Math.max(0, Number(req.query.since || 0));
  const cursor = Math.max(0, Number(req.query.cursor || 0));
  try {
    collectionName = safeCollectionName(req.params.collection);

    let query: admin.firestore.Query = db.collection(collectionName);
    if (field) query = query.where(field, "==", eq);
    if (!field) {
      query = query.orderBy("serverUpdatedAt", "desc");
      if (cursor > 0) query = query.startAfter(cursor);
    }
    const snapshot = await withFirestoreTimeout(
      query.limit(limitValue).get(),
      `Firestore ${collectionName} liste okuma`
    );
    const records = snapshot.docs
      .map(documentToRecord)
      .filter(Boolean)
      .filter((record: any) => !since || recordTimestamp(record) > since)
      .sort((a: any, b: any) => recordTimestamp(b) - recordTimestamp(a));
    if (ascending) records.reverse();
    return res.json(records.map(record => publicStoreRecord(collectionName, record)));
  } catch (error: any) {
    firestoreError = error;
  }

  try {
    collectionName = collectionName || safeCollectionName(req.params.collection);
    const records = await queryRealtimeStoreRecords(collectionName, field, eq, limitValue, ascending, since, cursor);
    return res.json(records.map((record: any) => publicStoreRecord(collectionName, { ...record, fallbackStore: "firebase-rtdb" })));
  } catch (realtimeError: any) {
    return res.status(500).json({
      error: `Veriler okunamadı. Firestore: ${errorMessage(firestoreError)} | RTDB: ${errorMessage(realtimeError)}`
    });
  }
});

app.post("/api/store/:collection", async (req, res) => {
  try {
    const collectionName = safeCollectionName(req.params.collection);
    const payload = expandDotPathPayload(stripLargePayload(req.body?.data || req.body || {}));
    const id = String(req.body?.id || payload.id || payload.uid || randomUUID());
    if (collectionName === "swipes") {
      const owner = await authenticatedUid(req).catch(() => "");
      if (!owner) return res.status(401).json({error: "Google session required."});
      if (payload.from !== owner || typeof payload.to !== "string" || !payload.to || payload.to === owner ||
          id !== owner + "_" + payload.to || !swipeAction(payload)) {
        return res.status(403).json({error: "Swipe access denied."});
      }
    }
    let storyPrevious: any = {};
    let storyOwner = "";
    if (collectionName === "stories") {
      storyPrevious = documentToRecord(await withFirestoreTimeout(
        db.collection(collectionName).doc(id).get(),
        `Firestore ${collectionName}/${id} sahiplik okuma`
      )) || {};
      storyOwner = await assertStoryWriteAllowed(req, id, payload, storyPrevious);
    }
    if (collectionName === "users") {
      // A push-token/presence stub is not a completed or verified account.
      const owner = await authenticatedUid(req);
      if (owner !== id) { const error: any = new Error("profile_owner_required"); error.statusCode = 403; throw error; }
      let previous: any;
      try { previous = documentToRecord(await withFirestoreTimeout(db.collection("users").doc(id).get(), "Profile verification state")) || {}; }
      catch { previous = await readRealtimeStoreRecord("users", id) || {}; }
      await assertAdminFaceBypassWriteAllowed(req, id, payload, previous);
      await assertFaceProfileWriteAllowed(req, id, payload, previous);
    }
    const rawRecord = { ...payload, id, serverUpdatedAt: Date.now() };
    const record = collectionName === "stories"
      ? applyStoryRetention({ ...rawRecord, userId: storyOwner }, storyPrevious)
      : rawRecord;
    let firestoreError: any = null;
    try {
      await withFirestoreTimeout(
        db.collection(collectionName).doc(id).set(record, { merge: true }),
        `Firestore ${collectionName}/${id} yazma`
      );
    } catch (error: any) {
      if (collectionName === "stories") throw error;
      firestoreError = error;
      console.warn(`Firestore write skipped for ${collectionName}/${id}; RTDB fallback deneniyor:`, error);
    }
    await mirrorRealtimeRecord(collectionName, id, record);
    if (collectionName === "calls") {
      const liveCall = (await rtdb.ref(`liveCalls/${safeRealtimeKey(id)}`).get()).val() || record;
      await upsertCallHistoryMessage(liveCall);
    }
    return res.json(firestoreError ? { ...record, fallbackStore: "firebase-rtdb", firestoreError: errorMessage(firestoreError) } : record);
  } catch (error: any) {
    return res.status(Number(error?.statusCode || 500)).json({ error: error.message || "Veri kaydedilemedi." });
  }
});

app.put("/api/store/:collection/:id", async (req, res) => {
  try {
    const collectionName = safeCollectionName(req.params.collection);
    const payload = expandDotPathPayload(stripLargePayload(req.body?.data || req.body || {}));
    const ref = db.collection(collectionName).doc(req.params.id);
    const storyActorUid = collectionName === "stories" ? await authenticatedUid(req) : "";

    if (collectionName === "calls") {
      let firestoreError: any = null;
      let record: any;
      try {
        record = await withFirestoreTimeout(
          db.runTransaction(async transaction => {
            const snapshot = await transaction.get(ref);
            const merged = mergeCallRecord(documentToRecord(snapshot) || {}, payload, req.params.id);
            transaction.set(ref, merged, { merge: true });
            return merged;
          }),
          `Firestore ${collectionName}/${req.params.id} transaction guncelleme`
        );
      } catch (error: any) {
        firestoreError = error;
        const previous = await readRealtimeStoreRecord(collectionName, req.params.id).catch(() => null) || {};
        record = mergeCallRecord(previous, payload, req.params.id);
        console.warn(`Firestore call transaction skipped for ${req.params.id}; RTDB devam ediyor:`, error);
      }
      await mirrorRealtimeRecord(collectionName, req.params.id, record, payload);
      const liveCall = (await rtdb.ref(`liveCalls/${safeRealtimeKey(req.params.id)}`).get()).val() || record;
      await upsertCallHistoryMessage(liveCall);
      return res.json(firestoreError
        ? { ...record, fallbackStore: "firebase-rtdb", firestoreError: errorMessage(firestoreError) }
        : record);
    }

    let firestoreError: any = null;
    let previous = {};
    try {
      previous = documentToRecord(await withFirestoreTimeout(
        ref.get(),
        `Firestore ${collectionName}/${req.params.id} onceki kayıt okuma`
      )) || {};
    } catch (error: any) {
      if (collectionName === "stories") throw error;
      firestoreError = error;
      previous = await readRealtimeStoreRecord(collectionName, req.params.id).catch(() => null) || {};
    }
    if (collectionName === "stories") {
      const ownerUid = await assertStoryWriteAllowed(req, req.params.id, payload, previous);
      if (ownerUid !== storyActorUid) {
        const error: any = new Error("Hikaye sahibi doğrulanamadı.");
        error.statusCode = 403;
        throw error;
      }
    }
    if (collectionName === "users") {
      await assertAdminFaceBypassWriteAllowed(req, req.params.id, payload, previous);
      await assertFaceProfileWriteAllowed(req, req.params.id, payload, previous);
    }
    const rawRecord = {
      ...deepMergeRecord(previous, payload),
      id: req.params.id,
      serverUpdatedAt: Date.now()
    };
    const record = collectionName === "stories"
      ? applyStoryRetention({ ...rawRecord, userId: storyActorUid }, previous)
      : rawRecord;
    if (collectionName === "messages" && payload.mediaExpired === true) {
      const mediaPath = String((previous as any)?.mediaPath || "");
      const mediaId = mediaPath.startsWith("server-media:") ? mediaPath.slice("server-media:".length) : "";
      const storagePath = mediaPath.startsWith("firebase-storage:") ? mediaPath.slice("firebase-storage:".length) : "";
      if (mediaId) {
        const mediaRef = db.collection("media").doc(mediaId);
        const mediaRecord = documentToRecord(await mediaRef.get()) as any;
        if (mediaRecord?.storagePath) await bucket.file(mediaRecord.storagePath).delete({ ignoreNotFound: true });
        await mediaRef.delete();
      } else if (storagePath.startsWith("tiome-media/")) {
        await bucket.file(storagePath).delete({ ignoreNotFound: true });
        const mediaRecords = await db.collection("media").where("storagePath", "==", storagePath).limit(10).get();
        if (!mediaRecords.empty) {
          const mediaBatch = db.batch();
          mediaRecords.docs.forEach(mediaRecord => mediaBatch.delete(mediaRecord.ref));
          await mediaBatch.commit();
        }
      }
    }
    try {
      await withFirestoreTimeout(
        ref.set(record, { merge: true }),
        `Firestore ${collectionName}/${req.params.id} guncelleme`
      );
    } catch (error: any) {
      if (collectionName === "stories") throw error;
      firestoreError = error;
      console.warn(`Firestore update skipped for ${collectionName}/${req.params.id}; RTDB fallback deneniyor:`, error);
    }
    await mirrorRealtimeRecord(collectionName, req.params.id, record, payload);
    return res.json(firestoreError ? { ...record, fallbackStore: "firebase-rtdb", firestoreError: errorMessage(firestoreError) } : record);
  } catch (error: any) {
    return res.status(Number(error?.statusCode || 500)).json({ error: error.message || "Veri güncellenemedi." });
  }
});

app.post("/api/chats/clear", async (req, res) => {
  try {
    const actorUid = await authenticatedUid(req);
    const partnerUid = String(req.body?.partnerUid || "").trim();
    const requestedChatId = String(req.body?.chatId || "").trim();
    if (!partnerUid || partnerUid === actorUid) {
      return res.status(400).json({ error: "Sohbet katilimcilari gecersiz." });
    }

    const chatId = [actorUid, partnerUid].sort().join("_");
    if (requestedChatId !== chatId) {
      return res.status(403).json({ error: "Bu sohbet temizlenemez." });
    }

    const safeChatId = safeRealtimeKey(chatId);
    const [storeSnapshot, chatSnapshot] = await Promise.all([
      rtdb.ref(realtimeStoreBasePath("messages")).orderByChild("chatId").equalTo(chatId).get(),
      rtdb.ref(`liveChatMessages/${safeChatId}`).get(),
    ]);
    const realtimeRecords = new Map<string, any>();
    Object.entries(storeSnapshot.val() || {}).forEach(([id, value]) => {
      realtimeRecords.set(id, realtimeValueToRecord(id, value));
    });
    Object.entries(chatSnapshot.val() || {}).forEach(([id, value]) => {
      realtimeRecords.set(id, realtimeValueToRecord(id, value));
    });
    await Promise.all([...realtimeRecords.entries()].map(([id, record]) => (
      deleteRealtimeRecord("messages", id, record)
    )));
    await rtdb.ref().update({
      [`liveChatMessages/${safeChatId}`]: null,
      [`liveChatMessageSignals/${safeChatId}`]: null,
    });

    let firestoreDeleted = 0;
    while (true) {
      const snapshot = await withFirestoreTimeout(
        db.collection("messages").where("chatId", "==", chatId).limit(300).get(),
        `Firestore ${chatId} sohbet temizleme okuma`
      );
      if (snapshot.empty) break;
      const records = snapshot.docs.map(documentToRecord).filter(Boolean);
      const batch = db.batch();
      snapshot.docs.forEach(document => batch.delete(document.ref));
      await withFirestoreTimeout(batch.commit(), `Firestore ${chatId} sohbet temizleme`);
      await Promise.all(records.map((record: any) => (
        deleteRealtimeRecord("messages", String(record.id || ""), record)
      )));
      firestoreDeleted += snapshot.size;
      if (snapshot.size < 300) break;
    }

    const clearedAt = Date.now();
    const clearerName = String(req.body?.clearerName || "Kullanici").trim().slice(0, 80) || "Kullanici";
    const clearerPhoto = String(req.body?.clearerPhoto || "").trim().slice(0, 2048);
    const marker = {
      id: `chat_clear_${safeChatId}_${clearedAt}`,
      chatId,
      senderId: actorUid,
      receiverId: partnerUid,
      senderName: clearerName,
      senderPhoto: clearerPhoto,
      text: `${clearerName} adlı kişi sohbeti temizledi.`,
      type: "system",
      timestamp: clearedAt,
      serverUpdatedAt: clearedAt,
      clearBefore: clearedAt,
      systemEvent: "chat_cleared",
      delivered: true,
      read: true,
    };
    await withFirestoreTimeout(
      db.collection("messages").doc(marker.id).set(marker, { merge: true }),
      `Firestore ${chatId} sohbet temizleme isareti`
    );
    await mirrorRealtimeRecord("messages", marker.id, marker);

    return res.json({
      ok: true,
      chatId,
      deleted: Math.max(realtimeRecords.size, firestoreDeleted),
      realtimeDeleted: realtimeRecords.size,
      firestoreDeleted,
      marker,
    });
  } catch (error: any) {
    const message = String(error?.message || "");
    return res.status(message === "AUTH_REQUIRED" ? 401 : 500).json({
      error: message === "AUTH_REQUIRED" ? "Kimlik dogrulamasi gerekli." : (message || "Sohbet temizlenemedi."),
    });
  }
});

app.delete("/api/store/:collection", async (req, res) => {
  try {
    const collectionName = safeCollectionName(req.params.collection);
    if (collectionName === "stories") {
      return res.status(405).json({ error: "Hikayeler toplu olarak silinemez." });
    }
    const field = String(req.query.field || "");
    const eq = req.query.eq !== undefined ? String(req.query.eq) : "";
    if (!field) return res.status(400).json({ error: "Silme için alan filtresi gerekli." });
    const realtimeSnapshot = await rtdb.ref(realtimeStoreBasePath(collectionName))
      .orderByChild(field)
      .equalTo(eq)
      .get();
    const realtimeRecords = Object.entries(realtimeSnapshot.val() || {})
      .map(([id, value]) => realtimeValueToRecord(id, value))
      .filter(Boolean) as any[];
    await Promise.all(realtimeRecords.map(record => (
      deleteRealtimeRecord(collectionName, String(record.id || ""), record)
    )));

    let firestoreDeleted = 0;
    let firestoreError = "";
    try {
      while (true) {
        const snapshot = await withFirestoreTimeout(
          db.collection(collectionName).where(field, "==", eq).limit(300).get(),
          `Firestore ${collectionName} toplu silme okuma`
        );
        if (snapshot.empty) break;
        const records = snapshot.docs.map(documentToRecord).filter(Boolean);
        const batch = db.batch();
        snapshot.docs.forEach(document => batch.delete(document.ref));
        await withFirestoreTimeout(batch.commit(), `Firestore ${collectionName} toplu silme`);
        await Promise.all(records.map((record: any) => (
          deleteRealtimeRecord(collectionName, String(record.id || ""), record).catch(error => {
            console.warn(`RTDB delete mirror skipped for ${collectionName}/${record?.id || ""}:`, error);
          })
        )));
        firestoreDeleted += snapshot.size;
        if (snapshot.size < 300) break;
      }
    } catch (error: any) {
      firestoreError = errorMessage(error);
      console.warn(`Firestore ${collectionName} toplu silme atlandı; RTDB temizliği tamamlandı:`, error);
    }

    return res.json({
      ok: true,
      deleted: Math.max(realtimeRecords.length, firestoreDeleted),
      realtimeDeleted: realtimeRecords.length,
      firestoreDeleted,
      ...(firestoreError ? { fallbackStore: "firebase-rtdb", firestoreError } : {})
    });
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Veriler silinemedi." });
  }
});

app.delete("/api/store/:collection/:id", async (req, res) => {
  try {
    const collectionName = safeCollectionName(req.params.collection);
    const ref = db.collection(collectionName).doc(req.params.id);
    let previous: any = null;
    let firestoreError: any = null;
    if (collectionName === "stories") {
      const actorUid = await authenticatedUid(req);
      previous = documentToRecord(await withFirestoreTimeout(
        ref.get(),
        `Firestore ${collectionName}/${req.params.id} silme sahiplik okuma`
      ));
      if (!previous || storyOwnerFromRecord(previous) !== actorUid) {
        return res.status(403).json({ error: "Bu hikaye yalnızca sahibi tarafından silinebilir." });
      }
      await withFirestoreTimeout(ref.delete(), `Firestore ${collectionName}/${req.params.id} silme`);
      await deleteRealtimeRecord(collectionName, req.params.id, previous);
      return res.json({ ok: true });
    }
    try {
      previous = documentToRecord(await withFirestoreTimeout(
        ref.get(),
        `Firestore ${collectionName}/${req.params.id} silme oncesi okuma`
      ));
      await withFirestoreTimeout(ref.delete(), `Firestore ${collectionName}/${req.params.id} silme`);
    } catch (error: any) {
      firestoreError = error;
      previous = await readRealtimeStoreRecord(collectionName, req.params.id).catch(() => null);
      console.warn(`Firestore delete skipped for ${collectionName}/${req.params.id}; RTDB delete deneniyor:`, error);
    }
    await deleteRealtimeRecord(collectionName, req.params.id, previous);
    if (firestoreError) return res.json({ ok: true, fallbackStore: "firebase-rtdb", firestoreError: errorMessage(firestoreError) });
    return res.json({ ok: true });
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Veri silinemedi." });
  }
});

app.post("/api/media", async (req, res) => {
  try {
    const rawDataUrl = String(req.body?.dataUrl || "");
    const parsed = parseDataUrl(rawDataUrl);
    const kind = mediaKind(parsed.contentType);
    if (!kind) return res.status(400).json({ error: "Yalnizca image/*, audio/* veya video/* medya yuklenebilir." });
    const buffer = Buffer.from(parsed.base64Data, "base64");
    const maxBytes = maxBytesForMedia(kind);
    if (buffer.length > maxBytes) {
      return res.status(413).json({ error: `Medya dosyasi ${Math.round(maxBytes / 1024 / 1024)} MB sinirini asiyor.` });
    }

    const id = String(req.body?.id || randomUUID());
    const ownerUid = String(req.body?.ownerUid || "").trim();
    const requestedKind = String(req.body?.kind || kind);
    const originalPath = sanitizeMediaPath(req.body?.path || id);
    const ext = extensionForContentType(parsed.contentType);
    const storagePath = `tiome-media/${ownerUid || "shared"}/${id}.${ext}`;
    const token = randomUUID();
    const file = bucket.file(storagePath);
    await file.save(buffer, {
      resumable: false,
      contentType: parsed.contentType,
      metadata: {
        cacheControl: requestedKind.startsWith("ephemeral-") ? "private, no-store, max-age=0" : "public, max-age=31536000, immutable",
        metadata: {
          firebaseStorageDownloadTokens: token,
          ownerUid,
          kind: requestedKind,
          originalPath
        }
      }
    });

    const record = {
      id,
      ownerUid,
      kind: requestedKind,
      originalPath,
      path: `server-media:${id}`,
      storagePath,
      contentType: parsed.contentType,
      size: buffer.length,
      url: firebaseStorageDownloadUrl(storagePath, token),
      createdAt: Date.now(),
      serverUpdatedAt: Date.now()
    };
    await db.collection("media").doc(id).set(record, { merge: true });
    return res.json({
      id,
      path: record.path,
      url: record.url,
      contentType: record.contentType,
      size: record.size
    });
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Medya Firebase Storage'a kaydedilemedi." });
  }
});

app.get("/api/media/:id/raw", async (req, res) => {
  try {
    const record = documentToRecord(await db.collection("media").doc(req.params.id).get()) as any;
    if (!record?.storagePath) return res.status(404).json({ error: "Medya bulunamadi." });
    const file = bucket.file(record.storagePath);
    const [metadata] = await file.getMetadata();
    const total = Number(metadata.size || record.size || 0);
    const range = String(req.headers.range || "");
    res.setHeader("Content-Type", record.contentType || "application/octet-stream");
    const ephemeral = String(record.kind || "").startsWith("ephemeral-");
    res.setHeader("Cache-Control", ephemeral ? "private, no-store, max-age=0" : "public, max-age=31536000, immutable");
    if (ephemeral) res.setHeader("Pragma", "no-cache");
    res.setHeader("Accept-Ranges", "bytes");

    if (range.startsWith("bytes=") && total > 0) {
      const [rawStart, rawEnd] = range.replace("bytes=", "").split("-");
      const start = rawStart ? Number.parseInt(rawStart, 10) : 0;
      const end = rawEnd ? Number.parseInt(rawEnd, 10) : total - 1;
      if (!Number.isFinite(start) || !Number.isFinite(end) || start < 0 || end < start || start >= total) {
        res.setHeader("Content-Range", `bytes */${total}`);
        return res.status(416).end();
      }
      const safeEnd = Math.min(end, total - 1);
      res.status(206);
      res.setHeader("Content-Range", `bytes ${start}-${safeEnd}/${total}`);
      res.setHeader("Content-Length", String(safeEnd - start + 1));
      return file.createReadStream({ start, end: safeEnd }).pipe(res);
    }

    if (total > 0) res.setHeader("Content-Length", String(total));
    return file.createReadStream().pipe(res);
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Medya okunamadi." });
  }
});

app.delete("/api/media/storage", async (req, res) => {
  try {
    const storagePath = String(req.query.path || "").trim();
    if (!storagePath.startsWith("tiome-media/")) {
      return res.status(400).json({ error: "Geçersiz medya yolu." });
    }
    await bucket.file(storagePath).delete({ ignoreNotFound: true });
    const records = await db.collection("media").where("storagePath", "==", storagePath).limit(10).get();
    if (!records.empty) {
      const batch = db.batch();
      records.docs.forEach(record => batch.delete(record.ref));
      await batch.commit();
    }
    return res.json({ ok: true, deleted: records.size });
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Medya silinemedi." });
  }
});

app.delete("/api/media/:id", async (req, res) => {
  try {
    const id = String(req.params.id || "").replace(/^server-media:/, "");
    const ref = db.collection("media").doc(id);
    const record = documentToRecord(await ref.get()) as any;
    if (record?.storagePath) await bucket.file(record.storagePath).delete({ ignoreNotFound: true });
    await ref.delete();
    return res.json({ ok: true });
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Medya silinemedi." });
  }
});

app.post("/api/push/register", async (req, res) => {
  try {
    const uid = String(req.body?.uid || "").trim();
    const token = String(req.body?.token || "").trim();
    const platform = String(req.body?.platform || "android").trim();
    if (!uid || !token) return res.status(400).json({ error: "Push kaydi icin kullanici ve token gerekli." });

    const usersSnapshot = await db.collection("users").where("pushToken", "==", token).limit(20).get();
    const batch = db.batch();
    usersSnapshot.docs.forEach(document => {
      if (document.id === uid) return;
      const removed = withoutPushToken(document.data(), token);
      if (removed.changed) batch.set(document.ref, removed.record, { merge: true });
    });

    const now = Date.now();
    const userRef = db.collection("users").doc(uid);
    const previous = documentToRecord(await userRef.get()) || { id: uid, uid };
    const pushTokens = previous.pushTokens && typeof previous.pushTokens === "object"
      ? { ...previous.pushTokens }
      : {};
    pushTokens[pushTokenRecordKey(token)] = { token, ownerUid: uid, active: true, platform, updatedAt: now };
    batch.set(userRef, {
      ...previous,
      id: uid,
      uid,
      pushEnabled: true,
      pushToken: token,
      pushTokens,
      pushTokenUpdatedAt: now,
      serverUpdatedAt: now
    }, { merge: true });
    await batch.commit();
    return res.json({ ok: true, uid, tokenKey: pushTokenRecordKey(token) });
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Push token kaydedilemedi." });
  }
});

app.post("/api/push/unregister", async (req, res) => {
  try {
    const uid = String(req.body?.uid || "").trim();
    const token = String(req.body?.token || "").trim();
    if (!uid || !token) return res.status(400).json({ error: "Push kaydini kaldirmak icin kullanici ve token gerekli." });
    const userRef = db.collection("users").doc(uid);
    const previous = documentToRecord(await userRef.get()) || {};
    const removed = withoutPushToken(previous, token);
    if (removed.changed) await userRef.set(removed.record, { merge: true });
    return res.json({ ok: true, removed: removed.changed });
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Push token kaldirilamadi." });
  }
});

app.post("/api/calls/notify", async (req, res) => {
  try {
    const actorUid = await authenticatedUid(req);
    const call = req.body?.call || {};
    const to = String(call.to || "").trim();
    if (!call.id || !to) return res.status(400).json({ error: "Arama kimligi veya alici eksik." });
    if (String(call.by || "") !== actorUid) return res.status(403).json({ error: "Bu arama bildirimi gönderilemez." });
    const authoritativeCall = (await rtdb.ref(`liveCalls/${safeRealtimeKey(String(call.id))}`).get()).val() || call;
    if (String(authoritativeCall.status || "") !== "ringing") {
      await upsertCallHistoryMessage(authoritativeCall);
      return res.json({ ok: false, reason: "call_not_ringing" });
    }
    await upsertCallHistoryMessage(authoritativeCall);
    const recipientRecord = await readRealtimeStoreRecord("users", to).catch(() => null)
      || documentToRecord(await db.collection("users").doc(to).get())
      || {};
    const tokens = collectPushTokensForUser(to, recipientRecord);
    const title = call.type === "video" ? "Gelen goruntulu arama" : "Gelen sesli arama";
    const body = call.byName ? `${call.byName} seni ariyor.` : "Tiome aramasi var.";
    const result = await sendPushToTokens({
      tokens,
      title,
      body,
      ttlMs: 30_000,
      imageUrl: String(call.byPhoto || ""),
      channelId: "tiome-calls",
      data: {
        kind: "incoming_call",
        callId: String(call.id),
        callType: String(call.type || "voice"),
        callerId: String(call.by || ""),
        callerName: String(call.byName || ""),
        callerPhoto: String(call.byPhoto || ""),
        recipientUid: to
      }
    });
    if ((result as any).reason) return res.status(202).json(result);
    return res.json(result);
  } catch (error: any) {
    const message = String(error?.message || "");
    return res.status(message === "AUTH_REQUIRED" ? 401 : 500).json({
      error: message === "AUTH_REQUIRED" ? "Kimlik dogrulamasi gerekli." : (message || "Arama bildirimi gonderilemedi.")
    });
  }
});

app.post("/api/calls/action", async (req, res) => {
  try {
    const actorUid = await authenticatedUid(req);
    const callId = String(req.body?.callId || "").trim();
    const action = String(req.body?.action || "").trim();
    if (!callId || !["rejected", "no_answer", "ended"].includes(action)) {
      return res.status(400).json({ error: "Gecerli arama aksiyonu eksik." });
    }
    const now = Date.now();
    const callKey = safeRealtimeKey(callId);
    const liveSnapshot = await rtdb.ref(`liveCalls/${callKey}`).get();
    const fallbackCall = liveSnapshot.val()
      || await readRealtimeStoreRecord("calls", callId).catch(() => null)
      || documentToRecord(await db.collection("calls").doc(callId).get())
      || null;
    if (!fallbackCall) return res.status(404).json({ error: "Arama kaydı bulunamadı." });
    if (![String(fallbackCall.by || ""), String(fallbackCall.to || "")].includes(actorUid)) {
      return res.status(403).json({ error: "Bu arama güncellenemez." });
    }

    const missedPushRequestId = randomUUID();
    const transaction = await rtdb.ref(`liveCalls/${callKey}`).transaction((current: any) => {
      const base = current && typeof current === "object" ? current : fallbackCall;
      let merged = mergeCallRecord(base, {
        status: action,
        actionUpdatedAt: now,
        endedAt: Number(req.body?.endedAt || base?.endedAt || now),
        endedBy: String(req.body?.endedBy || actorUid),
        endReason: String(req.body?.endReason || base?.endReason || action),
        serverUpdatedAt: now,
      }, callId);
      if (action === "no_answer" && String(merged.status || "") === "no_answer" && !merged.missedPushSentAt) {
        merged = {
          ...merged,
          missedPushSentAt: now,
          missedPushRequestId,
        };
      }
      return merged;
    });
    const record = transaction.snapshot.val() || fallbackCall;
    await rtdb.ref().update({
      [`incomingCalls/${safeRealtimeKey(String(record.to || ""))}/${callKey}`]: null,
      [`liveCallIce/${callKey}`]: null,
    });
    await writeRealtimeStoreRecord("calls", callId, record);
    await upsertCallHistoryMessage(record);
    void db.collection("calls").doc(callId).set(record, { merge: true }).catch(error => {
      console.warn(`Call action Firestore backup skipped for ${callId}:`, error);
    });

    let pushResult: any = null;
    if (action === "no_answer" && record.missedPushRequestId === missedPushRequestId) {
      const recipientUid = String(record.to || "");
      const recipientRecord = await readRealtimeStoreRecord("users", recipientUid).catch(() => null)
        || documentToRecord(await db.collection("users").doc(recipientUid).get())
        || {};
      const callLabel = String(record.type || "voice") === "video" ? "görüntülü" : "sesli";
      pushResult = await sendPushToTokens({
        tokens: collectPushTokensForUser(recipientUid, recipientRecord),
        title: `Cevapsız ${callLabel} arama`,
        body: record.byName ? `${record.byName} aradı.` : "Bir aramayı kaçırdın.",
        ttlMs: 60_000,
        imageUrl: String(record.byPhoto || ""),
        channelId: "tiome-messages",
        data: {
          kind: "missed_call",
          callId,
          callType: String(record.type || "voice"),
          callerId: String(record.by || ""),
          callerName: String(record.byName || ""),
          callerPhoto: String(record.byPhoto || ""),
          recipientUid,
        },
      });
    }
    return res.json({ ok: true, call: record, push: pushResult });
  } catch (error: any) {
    const message = String(error?.message || "");
    return res.status(message === "AUTH_REQUIRED" ? 401 : 500).json({
      error: message === "AUTH_REQUIRED" ? "Kimlik dogrulamasi gerekli." : (message || "Arama aksiyonu kaydedilemedi.")
    });
  }
});

app.post("/api/quick-video/join", joinQuickVideoQueue);
app.post("/api/quick-video/heartbeat", joinQuickVideoQueue);

app.post("/api/quick-video/like", async (req, res) => {
  try {
    const uid = await authenticatedUid(req);
    const sessionId = String(req.body?.sessionId || "").trim();
    if (!sessionId) return res.status(400).json({ error: "Görüntülü eşleşme oturumu eksik." });

    const now = Date.now();
    let failureReason = "";
    const quickVideoMatchRef = rtdb.ref("quickVideoMatch");
    const initialMatchSnapshot = await quickVideoMatchRef.get();
    if (!initialMatchSnapshot.exists()) {
      return res.status(409).json({ error: "Görüntülü eşleşme bulunamadı." });
    }
    const initialMatchValue = initialMatchSnapshot.val();
    const transactionResult = await quickVideoMatchRef.transaction((currentValue: any) => {
      const transactionValue = currentValue && typeof currentValue === "object"
        ? currentValue
        : initialMatchValue;
      if (!transactionValue || typeof transactionValue !== "object") {
        failureReason = "Görüntülü eşleşme bulunamadı.";
        return;
      }
      const root = { ...transactionValue };
      const sessions = root.sessions && typeof root.sessions === "object" ? { ...root.sessions } : {};
      const assignments = root.assignments && typeof root.assignments === "object" ? { ...root.assignments } : {};
      const session = sessions[sessionId];
      if (!session || session.status === "ended") {
        failureReason = "Görüntülü eşleşme sona ermiş.";
        return;
      }
      const participantUids = [String(session.callerUid || ""), String(session.calleeUid || "")];
      if (!participantUids.includes(uid)) {
        failureReason = "Bu görüntülü eşleşmeyi beğenemezsin.";
        return;
      }
      if (Number(session.expiresAt || 0) > 0 && now >= Number(session.expiresAt) && !session.mutualMatch) {
        failureReason = "Görüntülü eşleşme süresi doldu.";
        return;
      }

      const peerUid = participantUids.find(value => value && value !== uid) || "";
      if (!peerUid || assignments[uid]?.sessionId !== sessionId || assignments[peerUid]?.sessionId !== sessionId) {
        failureReason = "Görüntülü eşleşme ataması geçersiz.";
        return;
      }

      const likes = session.likes && typeof session.likes === "object" ? { ...session.likes } : {};
      likes[uid] = Number(likes[uid] || now);
      const callerLiked = Boolean(likes[session.callerUid]);
      const calleeLiked = Boolean(likes[session.calleeUid]);
      const mutualMatch = callerLiked && calleeLiked;
      sessions[sessionId] = {
        ...session,
        likes,
        mutualMatch,
        ...(mutualMatch && !session.matchedAt ? { matchedAt: now } : {}),
        updatedAt: now
      };

      participantUids.forEach(participantUid => {
        const otherUid = participantUid === session.callerUid ? session.calleeUid : session.callerUid;
        assignments[participantUid] = {
          ...assignments[participantUid],
          likedByMe: Boolean(likes[participantUid]),
          likedByPeer: Boolean(likes[otherUid]),
          mutualMatch,
          updatedAt: now
        };
      });
      root.sessions = sessions;
      root.assignments = assignments;
      return root;
    }, undefined, false);

    if (!transactionResult.committed) {
      return res.status(failureReason.includes("süresi doldu") ? 410 : 409).json({
        error: failureReason || "Görüntülü eşleşme beğenisi kaydedilemedi."
      });
    }

    const committedRoot = transactionResult.snapshot.val() || {};
    const assignment = committedRoot.assignments?.[uid] || null;
    const peerUid = String(assignment?.peerUid || "").trim();
    if (!assignment || !peerUid) {
      return res.status(409).json({ error: "Görüntülü eşleşme beğenisi doğrulanamadı." });
    }

    const swipeId = `${uid}_${peerUid}`;
    const swipeRecord = {
      id: swipeId,
      from: uid,
      to: peerUid,
      action: "like",
      quickVideoSessionId: sessionId,
      timestamp: now,
      serverUpdatedAt: now
    };
    await Promise.all([
      writeRealtimeStoreRecord("swipes", swipeId, swipeRecord),
      withFirestoreTimeout(
        db.collection("swipes").doc(swipeId).set(swipeRecord, { merge: true }),
        `Firestore quick-video swipe ${swipeId}`
      ).catch(error => {
        console.warn(`Quick-video swipe Firestore yedeği atlandı: ${swipeId}`, error);
      })
    ]);

    return res.json({ ok: true, assignment });
  } catch (error: any) {
    if (error?.message === "AUTH_REQUIRED" || error?.code === "auth/argument-error") {
      return res.status(401).json({ error: "Görüntülü eşleşmeyi beğenmek için yeniden giriş yapmalısın." });
    }
    return res.status(500).json({ error: error.message || "Görüntülü eşleşme beğenisi kaydedilemedi." });
  }
});

app.post("/api/quick-video/leave", async (req, res) => {
  try {
    const uid = await authenticatedUid(req);
    const requestedSessionId = String(req.body?.sessionId || "").trim();
    await rtdb.ref("quickVideoMatch").transaction((currentValue: any) => {
      if (!currentValue || typeof currentValue !== "object") return currentValue;
      const root = { ...currentValue };
      const queue = root.queue && typeof root.queue === "object" ? { ...root.queue } : {};
      const assignments = root.assignments && typeof root.assignments === "object" ? { ...root.assignments } : {};
      const sessions = root.sessions && typeof root.sessions === "object" ? { ...root.sessions } : {};
      const assignment = assignments[uid];
      const sessionId = requestedSessionId || String(assignment?.sessionId || "");
      delete queue[uid];
      delete assignments[uid];
      if (sessionId && sessions[sessionId]) {
        const session = sessions[sessionId];
        const peerUid = session.callerUid === uid ? session.calleeUid : session.callerUid;
        if (peerUid) delete assignments[peerUid];
        sessions[sessionId] = {
          ...session,
          status: "ended",
          endedBy: uid,
          endedAt: Date.now(),
          updatedAt: Date.now()
        };
      }
      root.queue = queue;
      root.assignments = assignments;
      root.sessions = sessions;
      return root;
    }, undefined, false);
    return res.json({ ok: true });
  } catch (error: any) {
    if (error?.message === "AUTH_REQUIRED" || error?.code === "auth/argument-error") {
      return res.status(401).json({ error: "Hızlı eşleşmeden çıkmak için yeniden giriş yapmalısın." });
    }
    return res.status(500).json({ error: error.message || "Hızlı görüntülü eşleşme kapatılamadı." });
  }
});

app.post("/api/messages/reply", async (req, res) => {
  try {
    const sourceMessageId = String(req.body?.sourceMessageId || "").trim();
    const notificationActionToken = String(req.body?.notificationActionToken || "").trim();
    const text = String(req.body?.text || "").trim();
    if (!sourceMessageId || !notificationActionToken || !text) {
      return res.status(400).json({ error: "Güvenli yanıt bilgileri ve metin gerekli." });
    }

    const actionRef = db.collection("notification_actions").doc(sourceMessageId);
    const action = await db.runTransaction(async transaction => {
      const snapshot = await transaction.get(actionRef);
      if (!snapshot.exists) throw new Error("MESSAGE_REPLY_TOKEN_INVALID");
      const record = snapshot.data() || {};
      if (
        String(record.notificationActionToken || "") !== notificationActionToken
        || Number(record.expiresAt || 0) <= Date.now()
      ) {
        throw new Error("MESSAGE_REPLY_TOKEN_INVALID");
      }
      transaction.delete(actionRef);
      return record;
    });

    const chatId = String(action.chatId || "").trim();
    const senderId = String(action.receiverId || "").trim();
    const receiverId = String(action.senderId || "").trim();
    if (!chatId || !senderId || !receiverId || chatId !== [senderId, receiverId].sort().join("_")) {
      return res.status(403).json({ error: "Bildirim sohbet bilgileri geçersiz." });
    }
    if (
      (req.body?.chatId && String(req.body.chatId) !== chatId)
      || (req.body?.senderId && String(req.body.senderId) !== senderId)
      || (req.body?.receiverId && String(req.body.receiverId) !== receiverId)
    ) {
      return res.status(403).json({ error: "Bildirim yanıtı katılımcıları eşleşmiyor." });
    }

    const senderRecord = documentToRecord(await db.collection("users").doc(senderId).get()) || {};
    const senderPhoto = firstProfilePhoto(senderRecord);
    const id = randomUUID();
    const record = {
      id,
      chatId,
      senderId,
      receiverId,
      senderName: String(senderRecord.displayName || senderRecord.name || "Kullanıcı"),
      senderPhoto,
      text: text.slice(0, 1000),
      type: "text",
      timestamp: Date.now(),
      read: false,
      source: "android_notification_reply",
      sourceMessageId,
      serverUpdatedAt: Date.now()
    };
    await db.collection("messages").doc(id).set(record);
    await mirrorRealtimeRecord("messages", id, record);
    const recipientRecord = documentToRecord(await db.collection("users").doc(receiverId).get()) || {};
    await sendPushToTokens({
      tokens: collectPushTokensForUser(receiverId, recipientRecord),
      title: `${record.senderName} mesaj gönderdi`,
      body: record.text.slice(0, 120),
      ttlMs: 7 * 24 * 60 * 60 * 1000,
      imageUrl: senderPhoto,
      channelId: "tiome-events-v2",
      systemNotification: true,
      data: {
        kind: "incoming_message",
        messageId: id,
        chatId,
        senderId,
        receiverId,
        recipientUid: receiverId,
        senderName: record.senderName,
        senderPhoto,
        imageUrl: senderPhoto,
        messageType: "text",
        text: record.text
      }
    }).catch(() => undefined);
    return res.json(record);
  } catch (error: any) {
    const message = String(error?.message || "");
    return res.status(message === "MESSAGE_REPLY_TOKEN_INVALID" ? 403 : 500).json({
      error: message === "MESSAGE_REPLY_TOKEN_INVALID"
        ? "Bildirim yanıtı geçersiz veya daha önce kullanılmış."
        : (message || "Bildirim yanıtı kaydedilemedi.")
    });
  }
});

app.post("/api/messages/notify", async (req, res) => {
  try {
    const actorUid = await authenticatedUid(req);
    const message = req.body?.message || {};
    const to = String(message.receiverId || message.to || "").trim();
    const senderId = String(message.senderId || "").trim();
    const chatId = String(message.chatId || "").trim();
    if (!message.id || !to) return res.status(400).json({ error: "Mesaj kimligi veya alici eksik." });
    if (!senderId || senderId !== actorUid) return res.status(403).json({ error: "Başka bir kullanıcı adına bildirim gönderilemez." });
    if (chatId !== [senderId, to].sort().join("_")) return res.status(403).json({ error: "Sohbet katılımcıları geçersiz." });

    const messageId = String(message.id);
    const authoritativeMessage = await readRealtimeStoreRecord("messages", messageId).catch(() => null)
      || documentToRecord(await db.collection("messages").doc(messageId).get());
    if (!authoritativeMessage) return res.status(409).json({ error: "Mesaj kaydı henüz hazır değil." });
    if (
      String(authoritativeMessage.senderId || "") !== senderId
      || String(authoritativeMessage.receiverId || "") !== to
      || String(authoritativeMessage.chatId || "") !== chatId
    ) {
      return res.status(403).json({ error: "Mesaj kaydı ile bildirim isteği eşleşmiyor." });
    }

    const notificationActionToken = randomUUID();
    const notificationAction = {
      notificationActionToken,
      sourceMessageId: messageId,
      chatId,
      senderId,
      receiverId: to,
      issuedAt: Date.now(),
      expiresAt: Date.now() + 7 * 24 * 60 * 60 * 1000,
    };
    const actionStored = await db.collection("notification_actions").doc(messageId)
      .set(notificationAction)
      .then(() => true)
      .catch(error => {
        console.warn("Güvenli bildirim yanıtı kaydedilemedi:", error);
        return false;
      });
    if (!actionStored) {
      return res.status(503).json({ error: "Güvenli bildirim yanıtı hazırlanamadı." });
    }

    const recipientRecord = documentToRecord(await db.collection("users").doc(to).get()) || {};
    const senderRecord = documentToRecord(await db.collection("users").doc(senderId).get()) || {};
    const senderPhoto = firstProfilePhoto(authoritativeMessage.senderPhoto, message.senderPhoto, senderRecord);
    const senderName = String(authoritativeMessage.senderName || senderRecord.displayName || senderRecord.name || "").trim();
    const type = String(authoritativeMessage.type || message.type || "text");
    const fallbackBody =
      type === "image" ? "Yeni bir fotoğraf gönderildi." :
      type === "video" ? "Yeni bir video gönderildi." :
      type === "voice" ? "Yeni bir ses kaydı gönderildi." :
      "Yeni bir mesajın var.";
    const title = type === "video"
      ? (senderName ? `${senderName} video gönderdi` : "Yeni video")
      : (senderName ? `${senderName} mesaj gönderdi` : "Yeni mesaj");
    const body = String(authoritativeMessage.text || message.text || "").trim().slice(0, 120) || fallbackBody;
    const result = await sendPushToTokens({
      tokens: collectPushTokensForUser(to, recipientRecord),
      title,
      body,
      ttlMs: 7 * 24 * 60 * 60 * 1000,
      imageUrl: senderPhoto,
      channelId: "tiome-events-v2",
      systemNotification: true,
      data: {
        kind: "incoming_message",
        messageId,
        chatId,
        senderId,
        receiverId: to,
        recipientUid: to,
        senderName,
        senderPhoto,
        imageUrl: senderPhoto,
        mediaUrl: String(message.mediaUrl || ""),
        messageType: type,
        text: body,
        notificationActionToken
      }
    });
    if ((result as any).reason) return res.status(202).json(result);
    return res.json(result);
  } catch (error: any) {
    const message = String(error?.message || "");
    const isAuthError = message === "AUTH_REQUIRED" || String(error?.code || "").startsWith("auth/");
    return res.status(isAuthError ? 401 : 500).json({
      error: isAuthError ? "Mesaj bildirimi için yeniden giriş gerekli." : (message || "Mesaj bildirimi gonderilemedi.")
    });
  }
});

app.post("/api/shadow-messages", async (req, res) => {
  try {
    const payload = {
      ...(req.body || {}),
      id: String(req.body?.id || randomUUID()),
      createdAt: Date.now(),
      expiresAt: Date.now() + 12 * 60 * 60 * 1000,
      serverUpdatedAt: Date.now()
    };
    await db.collection("shadow_messages").doc(payload.id).set(payload, { merge: true });
    return res.json({ ok: true, id: payload.id });
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Güvenlik geçmişi kaydedilemedi." });
  }
});

app.post("/api/reports/analyze", async (req, res) => {
  try {
    const aiVerdict = await analyzeReportWithGemini(req.body).catch(() => null);
    const fallback = buildReportFallback(req.body);
    const verdict = {
      ...fallback,
      ...(aiVerdict || {})
    };
    if (!verdict.valid) {
      verdict.bannedUserId = "";
      verdict.banDurationDays = 0;
    }
    return res.json(verdict);
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Rapor analizi tamamlanamadı." });
  }
});

app.post("/api/verify-face", async (_req, res) => {
  return res.json({
    isValid: false,
    samePerson: false,
    livenessPassed: false,
    errorReason: "Yüz doğrulama cihaz üzerinde yapılır. Sunucu doğrulaması devre dışı."
  });
});

app.post("/api/chat/respond", async (_req, res) => {
  return res.json({
    ok: true,
    response: "Merhaba! Sohbeti nazik ve doğal şekilde devam ettirebilirsin."
  });
});

type AccountDeleteFilter = {
  collectionName: string;
  field: string;
  value?: string;
};

const ACCOUNT_DELETE_FILTERS: AccountDeleteFilter[] = [
  { collectionName: "messages", field: "senderId" },
  { collectionName: "messages", field: "receiverId" },
  { collectionName: "reports", field: "reporterId" },
  { collectionName: "reports", field: "reportedId" },
  { collectionName: "banned_users", field: "uid" },
  { collectionName: "swipes", field: "from" },
  { collectionName: "swipes", field: "to" },
  { collectionName: "stories", field: "userId" },
  { collectionName: "blocks", field: "from" },
  { collectionName: "blocks", field: "to" },
  { collectionName: "media", field: "ownerUid" },
  { collectionName: "deleted_chats", field: "userId" },
  { collectionName: "deleted_chats", field: "partnerId" },
  { collectionName: "calls", field: "by" },
  { collectionName: "calls", field: "to" },
  { collectionName: "typing", field: "userId" },
  { collectionName: "location_samples", field: "uid" },
  { collectionName: "encounters", field: "ownerUid" },
  { collectionName: "encounters", field: "otherUid" },
  { collectionName: "shadow_messages", field: "senderId" },
  { collectionName: "shadow_messages", field: "receiverId" },
  { collectionName: "premium_likes", field: "from" },
  { collectionName: "premium_likes", field: "to" },
  { collectionName: "premium_likes", field: "userId" },
  { collectionName: "premium_likes", field: "likerId" },
  { collectionName: "premium_likes", field: "likedUserId" }
];

async function mapWithConcurrency<T>(
  items: T[],
  concurrency: number,
  worker: (item: T) => Promise<void>
) {
  let cursor = 0;
  const workers = Array.from({ length: Math.min(concurrency, items.length) }, async () => {
    while (cursor < items.length) {
      const item = items[cursor++];
      await worker(item);
    }
  });
  await Promise.all(workers);
}

async function deleteFirestoreAccountRecords(uid: string, filters: AccountDeleteFilter[]) {
  const deleted: Record<string, number> = {};
  await Promise.all([
    db.collection("users").doc(uid).delete(),
    db.collection("banned_users").doc(uid).delete()
  ]);
  deleted.users = 1;
  await mapWithConcurrency(filters, 8, async ({ collectionName, field, value }) => {
    let count = 0;
    const targetValue = value || uid;
    while (true) {
      const snapshot = await db.collection(collectionName)
        .where(field, "==", targetValue)
        .limit(450)
        .get();
      if (snapshot.empty) break;
      const batch = db.batch();
      snapshot.docs.forEach(document => batch.delete(document.ref));
      await batch.commit();
      count += snapshot.size;
      if (snapshot.size < 450) break;
    }
    deleted[collectionName] = Number(deleted[collectionName] || 0) + count;
  });
  return deleted;
}

function accountRealtimeDeleteUpdates(collectionName: string, id: string, record: any) {
  const safeId = safeRealtimeKey(id);
  const updates: Record<string, any> = {
    [realtimeStoreRecordPath(collectionName, id)]: null
  };
  if (collectionName === "messages") {
    const chatId = String(record?.chatId || "").trim();
    const senderId = String(record?.senderId || record?.from || "").trim();
    const receiverId = String(record?.receiverId || record?.to || "").trim();
    if (chatId) {
      updates[`liveChatMessages/${safeRealtimeKey(chatId)}/${safeId}`] = null;
      updates[`liveChatMessageSignals/${safeRealtimeKey(chatId)}/${safeId}`] = null;
    }
    [senderId, receiverId].filter(Boolean).forEach(participantUid => {
      updates[`liveUserMessages/${safeRealtimeKey(participantUid)}/${safeId}`] = null;
      updates[`liveUserMessageSignals/${safeRealtimeKey(participantUid)}/${safeId}`] = null;
    });
  } else if (collectionName === "calls") {
    const receiverId = String(record?.to || "").trim();
    updates[`liveCalls/${safeId}`] = null;
    updates[`liveCallIce/${safeId}`] = null;
    if (receiverId) updates[`incomingCalls/${safeRealtimeKey(receiverId)}/${safeId}`] = null;
  } else if (collectionName === "typing") {
    const chatId = String(record?.chatId || "").trim();
    const userId = String(record?.userId || "").trim();
    if (chatId && userId) updates[`liveTyping/${safeRealtimeKey(chatId)}/${safeRealtimeKey(userId)}`] = null;
  } else if (collectionName === "encounters") {
    const ownerUid = String(record?.ownerUid || "").trim();
    if (ownerUid) updates[`liveEncounters/${safeRealtimeKey(ownerUid)}/${safeId}`] = null;
  } else if (collectionName === "location_samples") {
    const locationUid = String(record?.uid || "").trim();
    if (locationUid) updates[`liveLocations/${safeRealtimeKey(locationUid)}`] = null;
  } else if (collectionName === "stories") {
    const now = Date.now();
    const tombstone = {
      id,
      storyId: id,
      userId: String(record?.userId || ""),
      deleted: true,
      deletedAt: now,
      serverUpdatedAt: now,
      liveSignalAt: now,
      liveSignalNonce: `${safeId}_account_deleted_${now}`
    };
    updates[`store/storyDeletes/${safeId}`] = tombstone;
    updates[`liveStorySignals/${safeId}`] = tombstone;
  }
  return updates;
}

async function deleteRealtimeAccountRecords(uid: string, filters: AccountDeleteFilter[]) {
  const deleted: Record<string, number> = {};
  await mapWithConcurrency(filters, 8, async ({ collectionName, field, value }) => {
    const targetValue = value || uid;
    const snapshot = await rtdb.ref(realtimeStoreBasePath(collectionName))
      .orderByChild(field)
      .equalTo(targetValue)
      .get();
    const records = Object.entries(snapshot.val() || {});
    for (let index = 0; index < records.length; index += 250) {
      const updates: Record<string, any> = {};
      records.slice(index, index + 250).forEach(([id, record]) => {
        Object.assign(updates, accountRealtimeDeleteUpdates(collectionName, id, record));
      });
      if (Object.keys(updates).length) await rtdb.ref().update(updates);
    }
    deleted[collectionName] = Number(deleted[collectionName] || 0) + records.length;
  });
  return deleted;
}

async function clearAccountRealtimeRoots(uid: string) {
  const safeUid = safeRealtimeKey(uid);
  await rtdb.ref().update({
    [realtimeStoreRecordPath("users", uid)]: null,
    [`presence/${safeUid}`]: null,
    [`liveLocations/${safeUid}`]: null,
    [`liveEncounters/${safeUid}`]: null,
    [`incomingCalls/${safeUid}`]: null,
    [`liveUserMessages/${safeUid}`]: null,
    [`liveUserMessageSignals/${safeUid}`]: null,
    [`liveChatState/${safeUid}`]: null,
    [`quickVideoHistory/${safeUid}`]: null
  });
  await rtdb.ref("quickVideoMatch").transaction((currentValue: any) => {
    if (!currentValue || typeof currentValue !== "object") return currentValue;
    const root = { ...currentValue };
    const queue = root.queue && typeof root.queue === "object" ? { ...root.queue } : {};
    const assignments = root.assignments && typeof root.assignments === "object" ? { ...root.assignments } : {};
    const sessions = root.sessions && typeof root.sessions === "object" ? { ...root.sessions } : {};
    const dailyUsage = root.dailyUsage && typeof root.dailyUsage === "object" ? { ...root.dailyUsage } : {};
    delete queue[uid];
    delete assignments[uid];
    Object.entries(sessions).forEach(([sessionId, rawSession]) => {
      const session = rawSession as any;
      if (session?.callerUid !== uid && session?.calleeUid !== uid) return;
      const peerUid = session.callerUid === uid ? session.calleeUid : session.callerUid;
      if (peerUid) delete assignments[peerUid];
      delete sessions[sessionId];
    });
    Object.keys(dailyUsage).forEach(dayKey => {
      if (!dailyUsage[dayKey] || typeof dailyUsage[dayKey] !== "object") return;
      dailyUsage[dayKey] = { ...dailyUsage[dayKey] };
      delete dailyUsage[dayKey][uid];
    });
    root.queue = queue;
    root.assignments = assignments;
    root.sessions = sessions;
    root.dailyUsage = dailyUsage;
    return root;
  }, undefined, false);
}

app.delete("/api/account-delete/:uid", async (req, res) => {
  try {
    const authenticatedUserId = await authenticatedUid(req);
    const uid = String(req.params.uid || "").trim();
    if (!uid) return res.status(400).json({ error: "Silinecek kullanıcı kimliği eksik." });
    if (authenticatedUserId !== uid) {
      return res.status(403).json({ error: "Yalnızca kendi hesabını kalıcı olarak silebilirsin." });
    }

    const startedAt = Date.now();
    const realtimeUser = await readRealtimeStoreRecord("users", uid).catch(() => null);
    const firestoreUser = realtimeUser ? null : documentToRecord(await db.collection("users").doc(uid).get());
    const userRecord = realtimeUser || firestoreUser || {};
    const filters = [...ACCOUNT_DELETE_FILTERS];
    const deviceIp = String(userRecord?.deviceIp || "").trim();
    const deviceId = String(userRecord?.deviceId || "").trim();
    if (deviceIp) filters.push({ collectionName: "banned_users", field: "ip", value: deviceIp });
    if (deviceId) filters.push({ collectionName: "banned_users", field: "deviceId", value: deviceId });

    await clearAccountRealtimeRoots(uid);
    const cleanupTasks = [
      () => deleteFirestoreAccountRecords(uid, filters),
      () => deleteRealtimeAccountRecords(uid, filters),
      () => bucket.deleteFiles({ prefix: `tiome-media/${uid}/`, force: true })
    ];
    const cleanupResults = await Promise.allSettled(cleanupTasks.map(task => task()));
    const cleanupWarnings: string[] = [];
    for (let index = 0; index < cleanupResults.length; index += 1) {
      if (cleanupResults[index].status === "fulfilled") continue;
      try {
        await cleanupTasks[index]();
      } catch (retryError) {
        cleanupWarnings.push(errorMessage(retryError));
      }
    }
    let authDeleted = false;
    try {
      await admin.auth().deleteUser(uid);
      authDeleted = true;
    } catch (error: any) {
      if (error?.code === "auth/user-not-found") authDeleted = true;
      else cleanupWarnings.push(errorMessage(error));
    }

    return res.json({
      ok: authDeleted && cleanupWarnings.length === 0,
      uid,
      authDeleted,
      cleanupWarnings,
      durationMs: Date.now() - startedAt
    });
  } catch (error: any) {
    const message = String(error?.message || "");
    return res.status(message === "AUTH_REQUIRED" ? 401 : 500).json({
      error: message === "AUTH_REQUIRED" ? "Kimlik doğrulaması gerekli." : (message || "Hesap verileri silinemedi.")
    });
  }
});

app.post("/api/stripe/create-checkout-session", async (req, res) => {
  try {
    const stripe = getStripe();
    if (!stripe) return res.status(503).json({ error: "Stripe canlı ödeme anahtarı ayarlanmamış." });
    const userId = String(req.body?.userId || "");
    const requestedPriceId = String(req.body?.priceId || "");
    const priceId = requestedPriceId || process.env.STRIPE_PRICE_ID || process.env.STRIPE_MONTHLY_PRICE_ID || "";
    if (!priceId) return res.status(503).json({ error: "Stripe price id ayarlanmamış." });
    const price = await stripe.prices.retrieve(priceId);
    const mode: Stripe.Checkout.SessionCreateParams.Mode = price.recurring ? "subscription" : "payment";
    const appUrl = process.env.APP_URL || "https://example.invalid";
    const session = await stripe.checkout.sessions.create({
      payment_method_types: ["card"],
      line_items: [{ price: priceId, quantity: 1 }],
      mode,
      client_reference_id: userId || undefined,
      metadata: { userId, priceId },
      subscription_data: mode === "subscription" ? { metadata: { userId, priceId } } : undefined,
      payment_intent_data: mode === "payment" ? { metadata: { userId, priceId } } : undefined,
      success_url: `${appUrl}?stripe_status=success&session_id={CHECKOUT_SESSION_ID}`,
      cancel_url: `${appUrl}?stripe_status=cancel`
    });
    return res.json({ id: session.id, url: session.url, isSandbox: false });
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Stripe Checkout session error." });
  }
});

app.get("/api/stripe/checkout-session/:sessionId", async (req, res) => {
  try {
    const stripe = getStripe();
    if (!stripe) return res.status(503).json({ error: "Stripe canlı ödeme anahtarı ayarlanmamış." });
    const session = await stripe.checkout.sessions.retrieve(req.params.sessionId, { expand: ["customer", "subscription"] });
    return res.json({
      id: session.id,
      mode: session.mode,
      status: session.status,
      paymentStatus: session.payment_status,
      customerId: getStripeObjectId(session.customer as any),
      subscriptionId: getStripeObjectId(session.subscription as any),
      userId: session.client_reference_id || session.metadata?.userId || ""
    });
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Stripe session lookup error." });
  }
});

app.post("/api/stripe/cancel-subscription", async (req, res) => {
  try {
    const stripe = getStripe();
    if (!stripe) return res.status(503).json({ error: "Stripe canlı ödeme anahtarı ayarlanmamış." });
    const subscriptionId = String(req.body?.subscriptionId || "");
    if (!subscriptionId) return res.status(400).json({ error: "İptal edilecek Stripe abonelik ID'si bulunamadı." });
    const subscription = await stripe.subscriptions.cancel(subscriptionId);
    return res.json({ cancelled: true, subscriptionId: subscription.id, status: subscription.status });
  } catch (error: any) {
    return res.status(500).json({ error: error.message || "Stripe abonelik iptali başarısız." });
  }
});

// Viewer records never outlive their story. The scheduled sweep covers expired
// stories even when their owner never reopens the app; the delete trigger clears
// them immediately for manual and client-side expiry deletes.
export const purgeExpiredStoryViewers = functions
  .region(REGION)
  .pubsub
  .schedule("every 15 minutes")
  .timeZone("Europe/Istanbul")
  .onRun(async () => {
    await purgeExpiredStoryViews();
    return null;
  });

export const clearStoryViewersOnStoryDelete = functions
  .region(REGION)
  .database
  .ref("/store/stories/{storyId}")
  .onDelete(async (_snapshot, context) => {
    const storyId = String(context.params.storyId || "");
    if (storyId) await removeStoryViewData(storyId);
    return null;
  });

export const clearStoryViewersOnFirestoreStoryDelete = functions
  .region(REGION)
  .firestore
  .document("stories/{storyId}")
  .onDelete(async (_snapshot, context) => {
    const storyId = String(context.params.storyId || "");
    if (storyId) await removeStoryViewData(storyId);
    return null;
  });

registerDailyQuotaRoutes(app, firebaseDailyQuota(db, rtdb), authenticatedUid);

export const tiomeApi = functions
  .region(REGION)
  .runWith({
    memory: "512MB",
    minInstances: 1,
    timeoutSeconds: 60,
    secrets: ["TURN_SHARED_SECRET"]
  })
  .https
  .onRequest(app);
