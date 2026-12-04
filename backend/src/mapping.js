// Mapping AniList ID -> HiAnime slug — perbaikan bug #9 (2026-12-04).
//
// MASALAH LAMA:
//   Kotlin memanggil searchProvider(judul) lalu ambil results.firstOrNull().
//   Itu rawan salah anime: judul mirip ("Attack on Titan" vs
//   "Attack on Titan Season 2", "One Piece" vs "One Piece Film Red"),
//   judul Romaji vs English beda ("Shingeki no Kyojin" vs "Attack on Titan"),
//   dan hasil search tidak terurut berdasarkan AniList ID sama sekali.
//
// PERBAIKAN — 3 lapis, urut dari yang paling bisa dipercaya:
//   1. OVERRIDES (manual, kurasi): AniList ID -> slug yang SUDAH diverifikasi
//      langsung. Tambah di sini kalau kamu sudah cek satu anime.
//   2. AUTO-MATCH (otomatis): ambil semua varian judul dari AniList
//      (english, romaji, native), search HiAnime dengan tiap varian,
//      beri skor kecocokan judul, ambil yang terbaik HANYA kalau skornya
//      lolos ambang. Kalau tidak ada yang lolos, kembalikan 404 + daftar
//      kandidat — JANGAN tebak firstOrNull.
//   3. CACHE: hasil mapping disimpan 24 jam, jadi tidak search ulang
//      tiap buka detail anime yang sama.
//
// Endpoint baru (lihat api/index.js):
//   GET /api/resolve?anilistId=16498
//   GET /api/hianime/anime/by-anilist/16498/episodes
const anilist = require('./anilist');
const hianime = require('./hianime');
const cache = require('./cache');

// --- 1. Overrides manual ---
// Hanya isi yang SUDAH diverifikasi langsung, jangan tebak — dan WAJIB
// sertakan `base`, karena ID anime itu PER-BASE (id 240 = "Primal Season 3"
// di hianimex, tapi "Attack on Titan" di hianime.fm — dicek 2026-12-04).
// Override lama 16498 -> attack-on-titan-173 DIHAPUS 2026-12-04: slug itu
// dari HiAnime asli yang sudah mati Maret 2026; auto-match sekarang
// menemukan slug clone yang hidup (mis. attack-on-titan-240 di hianime.fm).
const OVERRIDES = {
  // Diverifikasi langsung 2026-12-04 dari /search hianimex.com.in:
  // Attack on Titan -> attack-on-titan-bgaoa-173 (ep 1 id 1259,
  // "To You Two Thousand Years Later", 25 episode).
  // One Piece -> one-piece-114.
  // Alasan ada override: /search HiAnime sering kena halaman verifikasi
  // Cloudflare dari IP Vercel (intermiten), sementara endpoint /ajax/v2/*
  // (episode/server/sources) jalan stabil — jadi anime yang sudah
  // diverifikasi jangan lewat search lagi.
  16498: { slug: 'attack-on-titan-bgaoa-173', title: 'Attack on Titan', base: 'https://hianimex.com.in' },
  21: { slug: 'one-piece-114', title: 'One Piece', base: 'https://hianimex.com.in' },
  // Diverifikasi langsung 2026-12-04 dari /api/resolve (auto-match skor 1)
  // + /search hianimex.com.in: The Ramparts of Ice Season 2 (AniList
  // 213805) -> the-ramparts-of-ice-season-2-d7c45-30, 9 episode terdaftar
  // (ep 2-10; ep 1 tidak muncul di daftar ajax hianimex saat dicek).
  // Override supaya resolve instan — auto-match dari Vercel sempat 17,5 dtk
  // (cold start + search) dan bikin aplikasi timeout.
  213805: { slug: 'the-ramparts-of-ice-season-2-d7c45-30', title: 'The Ramparts of Ice Season 2', base: 'https://hianimex.com.in' },
};

const MIN_SCORE = 0.6; // ambang auto-match; di bawah ini = tidak cocok

function normalize(title) {
  return String(title || '')
    .toLowerCase()
    .replace(/[^a-z0-9\u3040-\u30ff\u4e00-\u9fff ]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function tokens(title) {
  const stop = new Set(['the', 'a', 'an', 'season', 'part', 'cour', 'no', 'season']);
  return normalize(title).split(' ').filter((w) => w && !stop.has(w));
}

// Skor 0..1: gabungan token overlap (Jaccard) + bonus judul persis.
// Contoh: "attack on titan" vs "attack on titan" = 1.0.
// "shingeki no kyojin" vs "attack on titan" = 0 (wajar — varian judul
// yang berbeda tidak boleh dicocokkan, harus ada varian English yang cocok).
function score(candidateTitle, anilistTitles) {
  let best = 0;
  for (const ref of anilistTitles) {
    const a = new Set(tokens(candidateTitle));
    const b = new Set(tokens(ref));
    if (!a.size || !b.size) continue;
    const inter = [...a].filter((w) => b.has(w)).length;
    const union = new Set([...a, ...b]).size;
    const jaccard = union ? inter / union : 0;
    const exact = normalize(candidateTitle) === normalize(ref) ? 1 : 0;
    best = Math.max(best, Math.max(jaccard, exact));
  }
  return best;
}

async function resolve(anilistId) {
  const id = Number(anilistId);
  if (!id) {
    const e = new Error('anilistId harus angka');
    e.status = 400;
    throw e;
  }
  const key = `mapping:anilist:${id}`;
  const cached = cache.get(key);
  if (cached) return cached;

  // Lapis 1 — override manual, tanpa panggil upstream sama sekali.
  if (OVERRIDES[id]) {
    const out = {
      anilistId: id,
      slug: OVERRIDES[id].slug,
      title: OVERRIDES[id].title,
      base: OVERRIDES[id].base || null,
      confidence: 1,
      method: 'override',
    };
    cache.set(key, out, 24 * 60 * 60 * 1000);
    return out;
  }

  // Lapis 2 — auto-match.
  const anime = await anilist.getAnimeById(id);
  if (!anime) {
    const e = new Error(`Anime AniList ${id} tidak ditemukan`);
    e.status = 404;
    throw e;
  }
  const variants = [
    anime.title?.english,
    anime.title?.romaji,
    anime.title?.native,
  ].filter(Boolean);

  const seen = new Map(); // slug -> candidate
  for (const q of variants) {
    try {
      const results = await hianime.search(q);
      for (const r of results || []) {
        if (r.slug && !seen.has(r.slug)) seen.set(r.slug, r);
      }
    } catch (e) {
      // Satu varian gagal (mis. Cloudflare) jangan gugurkan semuanya.
    }
  }
  if (!seen.size) {
    const e = new Error(`Tidak ada kandidat HiAnime untuk AniList ${id} (${variants.join(' / ')})`);
    e.status = 502;
    throw e;
  }
  const scored = [...seen.values()]
    .map((c) => ({ ...c, confidence: score(c.title, variants) }))
    .sort((a, b) => b.confidence - a.confidence);
  const best = scored[0];
  if (!best || best.confidence < MIN_SCORE) {
    const e = new Error(
      `Tidak ada kandidat HiAnime yang cukup cocok untuk AniList ${id}. ` +
        `Terbaik: ${best ? `${best.title} (${best.slug}, skor ${best.confidence.toFixed(2)})` : 'tidak ada'}. ` +
        `Tambahkan mapping manual di src/mapping.js OVERRIDES.`
    );
    e.status = 404;
    e.candidates = scored.slice(0, 3);
    throw e;
  }
  const out = {
    anilistId: id,
    slug: best.slug,
    title: best.title,
    base: best.base || null,
    confidence: Number(best.confidence.toFixed(2)),
    method: 'auto-match',
    anilistTitles: variants,
  };
  cache.set(key, out, 24 * 60 * 60 * 1000);
  return out;
}

// SOKUJA_OVERRIDES — pengisi episode yang HILANG dari HiAnime.
// Kunci: slug HiAnime (bukan AniList ID), supaya bisa dipakai di dua rute
// episode (by-anilist dan slug polos). Nilai: slug + base Sokuja yang
// SUDAH diverifikasi langsung (bukan tebakan URL).
//
// Kasus pertama (2026-12-04): The Ramparts of Ice Season 2 — daftar
// episode HiAnime (hianimex) cuma ep 2-10, padahal metadata mereka
// sendiri bilang 10 episode; ep 1 tidak ada di daftar mereka. Sokuja
// punya lengkap ep 1-10 sub Indo (dicek dari halaman anime Sokuja).
// Episode yang hilang diisi dari Sokuja dengan source:'sokuja' +
// webviewUrl — aplikasi membukanya di WebView Sokuja, bukan ExoPlayer.
// Hanya nomor 1..max(HiAnime) yang diisi, supaya tidak mengarang
// episode yang belum tayang (AniList bilang 13 total, baru 10 tayang).
const SOKUJA_OVERRIDES = {
  'the-ramparts-of-ice-season-2-d7c45-30': { slug: 'koori-no-jouheki-season-2', base: 'https://sokuja.net' },
};

function fillMissingEpisodes(hianimeSlug, episodes) {
  const fb = SOKUJA_OVERRIDES[hianimeSlug];
  if (!fb || !Array.isArray(episodes) || !episodes.length) return episodes;
  const nums = new Set(episodes.map((e) => e.episode));
  const max = Math.max(...episodes.map((e) => e.episode));
  if (!Number.isFinite(max) || max < 1) return episodes;
  // Judul episode Sokuja mengikuti pola judul yang sudah ada, mis.
  // "The Ramparts of Ice Season 2 Episode 2" -> prefix
  // "The Ramparts of Ice Season 2".
  const sibling = episodes.find((e) => typeof e.title === 'string' && / Episode \d+/.test(e.title));
  const prefix = sibling ? sibling.title.replace(/ Episode \d+.*$/, '') : null;
  const out = [...episodes];
  for (let n = 1; n <= max; n++) {
    if (nums.has(n)) continue;
    out.push({
      episode: n,
      episodeId: `sokuja:${n}`,
      title: prefix ? `${prefix} Episode ${n}` : `Episode ${n}`,
      source: 'sokuja',
      webviewUrl: `${fb.base}/${fb.slug}-episode-${n}-subtitle-indonesia/`,
    });
  }
  return out.sort((a, b) => a.episode - b.episode);
}

module.exports = { resolve, OVERRIDES, SOKUJA_OVERRIDES, fillMissingEpisodes, normalize, score, MIN_SCORE };
