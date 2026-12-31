const { initializeApp } = require('firebase-admin/app');
const { getAuth } = require('firebase-admin/auth');
const { getDatabase } = require('firebase-admin/database');
const { onCall, HttpsError } = require('firebase-functions/v2/https');
const { onSchedule } = require('firebase-functions/v2/scheduler');

const databaseURL = 'https://sunny-silly-world-default-rtdb.asia-southeast1.firebasedatabase.app';
initializeApp({ databaseURL });
const db = getDatabase();

exports.deleteSunnyAccount = onCall({ region: 'us-central1', timeoutSeconds: 120 }, async (request) => {
  if (!request.auth) throw new HttpsError('unauthenticated', 'Sign in first.');
  const authTime = Number(request.auth.token.auth_time);
  const now = Date.now();
  if (!Number.isFinite(authTime) || authTime * 1000 > now + 60000 || now - authTime * 1000 > 5 * 60 * 1000) {
    throw new HttpsError('failed-precondition', 'Sign in again before deleting your account.');
  }
  const uid = request.auth.uid;
  // Block client writes while deleting. The marker also blocks stale ID tokens.
  await db.ref('deleting/' + uid).set(now);
  const feedback = await db.ref('feedback').orderByChild('uid').equalTo(uid).get();
  const updates = {};
  for (const path of ['users', 'scores', 'premium', 'checkin']) updates[path + '/' + uid] = null;
  feedback.forEach((child) => { updates['feedback/' + child.key] = null; });
  await db.ref().update(updates);
  // If this fails, the signed-in user can retry the operation.
  await getAuth().deleteUser(uid);
  return { deleted: true };
});

// Keep the marker beyond the lifetime of previously issued ID tokens.
exports.cleanDeletionMarkers = onSchedule({ schedule: 'every 24 hours', region: 'us-central1' }, async () => {
  const old = await db.ref('deleting').orderByValue().endAt(Date.now() - 24 * 60 * 60 * 1000).get();
  const updates = {};
  old.forEach((child) => { updates[child.key] = null; });
  if (Object.keys(updates).length) await db.ref('deleting').update(updates);
});
