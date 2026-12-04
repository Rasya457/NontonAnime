// Sokuja — FALLBACK saja, bukan utama.
// Alasan: sub Indo fansub asli + 1080p, tapi tidak ada HLS terstruktur.
// Player episode Sokuja di-render lewat JS, jadi di fetch statis tidak
// selalu kelihatan iframe/URL video. Karena itu v1 mengembalikan URL halaman
// episode untuk dibuka di WebView (lihat PlayerScreen.kt -> mode WebView),
// bukan .m3u8 untuk ExoPlayer. Jangan janjiin ExoPlayer langsung di sini.
//
// Terverifikasi 2026-11-21: Psyren ongoing 6 episode; base dicoba berurutan
// sokuja.net -> sokuja.id -> x6.sokuja.uk. Domain bisa berubah — ubah env.
const axios = require('axios');
const cheerio = require('cheerio');
const cache = require('./cache');

const UA =
  process.env.UPSTREAM_USER_AGENT ||
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

function bases() {
  const raw = process.env.SOKUJA_BASES || 'https://sokuja.net,https://sokuja.id,https://x6.sokuja.uk';
  return raw.split(',').map((s) => s.trim().replace(/\/$/, '')).filter(Boolean);
}

// Hard timeout 12 detik — alasan sama seperti hianime.js: timeout axios
// saja tidak menghentikan DNS/koneksi yang menggantung di IP datacenter.
function withTimeout(promise, ms, label) {
  return Promise.race([
    promise,
    new Promise((_, reject) => setTimeout(() => reject(new Error(`Timeout ${ms / 1000} detik ke ${label}`)), ms)),
  ]);
}

async function search(q) {
  const key = `sokuja:search:${q}`;
  const hit = cache.get(key);
  if (hit) return hit;
  let lastError = null;
  for (const base of bases()) {
    try {
      const { data } = await withTimeout(axios.get(`${base}/anime/`, {
        params: { s: q },
        headers: { 'User-Agent': UA, Referer: `${base}/` },
        timeout: 15000,
      }), 12000, base);
      const $ = cheerio.load(data);
      const out = [];
      // Pola link episode: /{slug}-episode-{n}-subtitle-indonesia/
      $('a[href*="-episode-"][href*="subtitle-indonesia"]').each((_, el) => {
        const href = $(el).attr('href') || '';
        const title = ($(el).text() || '').trim();
        if (href && title) out.push({ title, url: href.startsWith('http') ? href : `${base}${href}` });
      });
      // Dedupe by URL.
      const seen = new Set();
      const deduped = out.filter((o) => (seen.has(o.url) ? false : (seen.add(o.url), true)));
      cache.set(key, deduped, 10 * 60 * 1000);
      return deduped;
    } catch (e) {
      lastError = e;
    }
  }
  throw new Error(`Sokuja gagal di semua base. Terakhir: ${lastError?.message || lastError}`);
}

// Ambil halaman detail anime Sokuja -> daftar episode (URL WebView).
async function getAnime(slug) {
  const key = `sokuja:anime:${slug}`;
  const hit = cache.get(key);
  if (hit) return hit;
  let lastError = null;
  for (const base of bases()) {
    try {
      const { data } = await withTimeout(axios.get(`${base}/anime/${slug}/`, {
        headers: { 'User-Agent': UA, Referer: `${base}/` },
        timeout: 15000,
      }), 12000, base);
      const $ = cheerio.load(data);
      const episodes = [];
      $('a[href*="-episode-"]').each((_, el) => {
        const href = $(el).attr('href') || '';
        const title = ($(el).text() || '').trim();
        if (href) episodes.push({ title, webviewUrl: href.startsWith('http') ? href : `${base}${href}` });
      });
      const seen = new Set();
      const deduped = episodes.filter((e) => (seen.has(e.webviewUrl) ? false : (seen.add(e.webviewUrl), true)));
      const result = { base, slug, episodes: deduped, note: 'Buka episodes[].webviewUrl di WebView. ExoPlayer langsung tidak dijamin.' };
      cache.set(key, result, 10 * 60 * 1000);
      return result;
    } catch (e) {
      lastError = e;
    }
  }
  throw new Error(`Sokuja gagal di semua base. Terakhir: ${lastError?.message || lastError}`);
}

module.exports = { search, getAnime, bases };
