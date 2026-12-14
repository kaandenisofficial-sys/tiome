export const ADMIN_FACE_BYPASS_FIELDS = [
  "faceVerificationBypassed",
  "faceVerificationBypassedAt",
  "faceVerificationBypassedBy",
] as const;

export function requestsAdminFaceBypass(payload: unknown) {
  if (!payload || typeof payload !== "object" || Array.isArray(payload)) return false;
  const record = payload as Record<string, unknown>;
  const includesBypassField = Object.keys(record).some(key => key.startsWith("faceVerificationBypassed"));
  const requestsBypassMethod = Object.prototype.hasOwnProperty.call(record, "faceVerificationMethod")
    && String(record.faceVerificationMethod || "").trim().toLowerCase() === "admin_bypass";
  return includesBypassField || requestsBypassMethod;
}

export function changesAdminFaceBypass(previous: unknown, payload: unknown) {
  if (!payload || typeof payload !== "object" || Array.isArray(payload)) return false;
  const before = previous && typeof previous === "object" && !Array.isArray(previous)
    ? previous as Record<string, unknown>
    : {};
  const next = payload as Record<string, unknown>;
  const bypassFieldChanged = Object.keys(next).some(key => (
    key.startsWith("faceVerificationBypassed")
    && JSON.stringify(before[key]) !== JSON.stringify(next[key])
  ));
  if (bypassFieldChanged) return true;
  if (!Object.prototype.hasOwnProperty.call(next, "faceVerificationMethod")) return false;
  const oldMethod = String(before.faceVerificationMethod || "").trim().toLowerCase();
  const newMethod = String(next.faceVerificationMethod || "").trim().toLowerCase();
  return oldMethod !== newMethod && (oldMethod === "admin_bypass" || newMethod === "admin_bypass");
}

export function hasAdminFaceBypassClaim(decodedToken: unknown, recordId: string) {
  if (!decodedToken || typeof decodedToken !== "object") return false;
  const claims = decodedToken as Record<string, unknown>;
  return String(claims.uid || "") === String(recordId || "")
    && claims.tiomeAdminCreated === true
    && claims.faceVerificationBypassed === true;
}

const SERVER_FACE_FIELDS = ["faceVerificationMethod", "faceVerifiedAt", "facePhotoSha256", "faceVerificationReceiptId"];

/** Existing verified accounts may edit their profile; only a trusted server may grant new verification. */
export function faceProfileWriteError(previous: any, payload: any, claims: any, recordId: string): string | null {
  if (!claims?.uid || claims.uid !== recordId) return "profile_owner_required";
  const before = previous || {}, next = payload || {};
  const adminCreated = hasAdminFaceBypassClaim(claims, recordId);
  for (const key of SERVER_FACE_FIELDS) {
    if (!Object.prototype.hasOwnProperty.call(next, key)) continue;
    if (JSON.stringify(before[key]) === JSON.stringify(next[key])) continue;
    if (key === "faceVerificationMethod" && adminCreated && next[key] === "admin_bypass") continue;
    return "server_face_fields_read_only";
  }
  if (!adminCreated && (next.isFaceVerified === true && before.isFaceVerified !== true
      || next.onboardingCompleted === true && before.onboardingCompleted !== true)) return "server_face_verification_required";
  if (before.faceVerificationMethod === "sface_server") {
    for (const key of ["photoURL", "images", "photos"]) {
      const oldPhoto = key === "photoURL" ? before[key] : before[key]?.[0];
      const newPhoto = key === "photoURL" ? next[key] : next[key]?.[0];
      if (Object.prototype.hasOwnProperty.call(next, key) && newPhoto !== oldPhoto)
        return "verified_main_photo_locked";
    }
  }
  return null;
}
