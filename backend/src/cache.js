// Cache in-memory sederhana: LRU kecil + TTL.
// Cukup untuk starter / 10 user. Kalau user naik, ganti ke Upstash Redis
// tanpa mengubah pemanggil — fungsi get/set sama.
const MAX_ENTRIES = 500;

const store = new Map(); // key -> { value, expiresAt }

function get(key) {
  const hit = store.get(key);
  if (!hit) return null;
  if (Date.now() > hit.expiresAt) {
    store.delete(key);
    return null;
  }
  // Refresh posisi LRU.
  store.delete(key);
  store.set(key, hit);
  return hit.value;
}

function set(key, value, ttlMs = 10 * 60 * 1000) {
  if (store.size >= MAX_ENTRIES) {
    // Hapus entry paling lama.
    const oldest = store.keys().next().value;
    store.delete(oldest);
  }
  store.set(key, { value, expiresAt: Date.now() + ttlMs });
}

function del(key) {
  store.delete(key);
}

module.exports = { get, set, del };
