import type { Env } from "./env";
import { ApiError } from "./errors";
import type { Caller } from "./firebaseAuth";
import { deleteDocument, docId, getDocument, hasField, listDocuments, patchIfUnchanged, sendPush, stringField } from "./google";

/*
 * POST /v1/incidents/{id}/notify: replaces the Firestore trigger of the old backend (Workers have
 * none). The app calls it right after writing an incident. Everything is read from Firestore
 * under the caller's own uid; nothing in the request body is trusted. The incident is stamped
 * with notifiedAt first (optimistic lock), so repeated calls never push twice.
 */
export async function notifyIncident(env: Env, caller: Caller, incidentId: string) {
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(incidentId)) throw new ApiError("invalid-argument", "Id insiden tidak valid.");
  const familyPath = `families/${caller.uid}`;
  const incidentPath = `${familyPath}/incidents/${incidentId}`;

  const incident = await getDocument(env, incidentPath);
  if (!incident?.updateTime) throw new ApiError("not-found", "Insiden tidak ditemukan.");
  if (hasField(incident, "notifiedAt")) return { sent: 0, alreadyNotified: true };

  // No parent device yet: leave the incident unstamped, so a later call can still push it.
  const devices = (await listDocuments(env, `${familyPath}/devices`)).filter(
    (device) => stringField(device, "role") === "parent",
  );
  if (devices.length === 0) return { sent: 0, alreadyNotified: false };

  const claimed = await patchIfUnchanged(
    env,
    incidentPath,
    { notifiedAt: { timestampValue: new Date().toISOString() } },
    incident.updateTime,
  );
  if (!claimed) return { sent: 0, alreadyNotified: true };

  const data = {
    type: "incident",
    incidentId,
    childName: stringField(incident, "childName") ?? "",
    // Content in an app: the app's name ("TikTok"), not its package.
    domain: stringField(incident, "sourceAppName") || stringField(incident, "domain") || "",
    category: stringField(incident, "category") ?? "",
  };

  let sent = 0;
  for (const device of devices) {
    const token = docId(device);
    const result = await sendPush(env, token, data);
    if (result === "sent") sent++;
    if (result === "invalid-token") await deleteDocument(env, `${familyPath}/devices/${token}`);
  }
  return { sent, alreadyNotified: false };
}
