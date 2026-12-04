// HiAnime / AniWatch — scraper, BUKAN API resmi.
// Pola ini mengikuti aniwatch-api v2 (ghoshRitesh12/aniwatch-api) dan
// hianime-api (ryanwtf88/hianime-api) yang sudah publik:
//   - search:  GET {base}/search?keyword=...&page=1  (parse HTML)
//   - episodes: GET {base}/ajax/v2/episode/list/{animeId}
//   - servers:  GET {base}/ajax/v2/episode/servers?episodeId={episodeId}
//   - sources:  GET {base}/ajax/v2/episode/sources?id={serverId}&server={server}&category={sub|dub}
//     -> JSON { link, sources, tracks, intro, outro, ... }
//
// JUJUR — bagian rapuh, jangan kaget:
// 1. HiAnime sering diblokir Cloudflare dari IP datacenter / Vercel.
//    Kode ini mencoba HIANIME_BASES berurutan; kalau semua gagal,
//    kembalikan error yang jelas + saran fallback Sokuja, bukan data palsu.
// 2. Field `link` di sources kadang berupa URL embed (VidCloud/MegaCloud)
//    yang isinya masih terenkripsi / butuh extractor lanjutan. Kunci
//    dekripsi HiAnime berubah berkali-kali (itu alasan aniwatch-api dan
//    Consumet sering mati). Starter ini mengembalikan apa adanya:
//    - kalau upstream sudah memberi `sources` (.m3u8) langsung, pakai itu.
//    - kalau hanya ada `link` embed, kembalikan embedUrl + isEncrypted=true,
//      dan app boleh jatuh ke WebView (lihat PlayerScreen.kt) atau Sokuja.
//    Jangan pura-pura .m3u8 itu selalu ada.
// 3. Domain berubah — ubah HIANIME_BASES di env, jangan di app.
const axios = require('axios');
const cheerio = require('cheerio');
const cache = require('./cache');

const UA =
  process.env.UPSTREAM_USER_AGENT ||
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

function bases() {
  // hianime.to = domain asli, MATI sejak shutdown Maret 2026 (tes 1 Des 2026:
  // no response). Yang hidup sekarang clone: hianimex.com.in (terverifikasi
  // 2026-12-04: /search + /ajax/v2/episode/* jalan). hianime.fm DICABUT
  // 2026-12-04: search-nya jalan tapi /ajax/v2/* 404 — codebase-nya beda
  // (AJAX di /api/theme/ajax), jadi episode/server/sources tidak bisa.
  // hianimes.se disimpan sebagai cadangan (Next.js, parser belum diverifikasi).
  const raw = process.env.HIANIME_BASES || 'https://hianimex.com.in,https://hianimes.se,https://hianime.to';
  return raw.split(',').map((s) => s.trim().replace(/\/$/, '')).filter(Boolean);
}

function client(base) {
  return axios.create({
    baseURL: base,
    headers: {
      'User-Agent': UA,
      Accept: 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8',
      'Accept-Language': 'en-US,en;q=0.9',
      Referer: `${base}/`,
    },
    timeout: 15000,
    maxRedirects: 10,
  });
}

// Satu percobaan ke satu base. Dipakai tryBases (coba semua) dan
// jalur baseOverride (lihat bawah): ID anime/episode itu PER-BASE —
// id 240 = "Primal Season 3" di hianimex tapi "Attack on Titan" di
// hianime.fm. Jadi slug/episodeId HARUS selalu dipakai di base yang
// sama dengan base tempat slug itu ditemukan. Mencoba semua base
// dengan id dari base lain bisa mengembalikan anime yang salah.
async function tryOneBase(base, fn) {
  return Promise.race([
    fn(client(base), base),
    new Promise((_, reject) =>
      setTimeout(() => reject(new Error(`Timeout 12 detik ke ${base}`)), 12000)
    ),
  ]);
}

async function tryBases(fn, onlyBase = null) {
  if (onlyBase) {
    try {
      const data = await tryOneBase(onlyBase, fn);
      return { base: onlyBase, data };
    } catch (e) {
      e.triedBases = [onlyBase];
      throw e;
    }
  }
  const tried = [];
  let lastError = null;
  for (const base of bases()) {
    tried.push(base);
    try {
      const data = await tryOneBase(base, fn);
      return { base, data };
    } catch (e) {
      lastError = e;
    }
  }
  const err = new Error(
    `Semua base HiAnime gagal (${tried.join(', ')}). ` +
      `Terakhir: ${lastError?.response?.status || ''} ${lastError?.message || lastError}`
  );
  err.triedBases = tried;
  err.status = lastError?.response?.status;
  throw err;
}

async function search(q, page = 1) {
  const key = `hianime:search:${q}:${page}`;
  const hit = cache.get(key);
  if (hit) return hit;
  const { base, data } = await tryBases(async (http, base) => {
    const res = await http.get('/search', { params: { keyword: q, page } });
    const html = typeof res.data === 'string' ? res.data : '';
    // Cloudflare kadang membalas halaman verifikasi (200, tanpa hasil)
    // ke IP datacenter/Vercel — jangan terima sebagai "0 hasil", karena
    // hasil kosong itu lalu di-cache dan meracuni resolve berikutnya.
    if (/just a moment|cf-turnstile|attention required|verifying you are human/i.test(html)) {
      throw new Error('Diblokir halaman verifikasi Cloudflare (coba base lain / ulangi nanti).');
    }
    const $ = cheerio.load(res.data);
    const out = [];
    // Selector HiAnime saat ini (2026); kalau berubah, update di sini saja.
    $('.flw-item').each((_, el) => {
      const a = $(el).find('.film-name a, a.film-name, .film-detail .film-name a').first();
      const href = a.attr('href') || '';
      const title = (a.text() || '').trim();
      // href bisa relatif (/attack-on-titan-173) atau absolut
      // (https://hianime.fm/attack-on-titan-240) tergantung clone.
      const slug = href.replace(/^https?:\/\/[^/]+\//, '').replace(/^\//, '').split('?')[0];
      const img = $(el).find('img').first().attr('data-src') || $(el).find('img').first().attr('src') || null;
      if (slug && title) out.push({ slug, title, cover: img, url: `${base}/${slug}`, base });
    });
    // Hasil kosong = hampir pasti diblokir / halaman salah, bukan
    // "anime tidak ada" — lempar supaya tryBases pindah ke base lain
    // dan hasil kosong tidak masuk cache.
    if (!out.length) throw new Error('Hasil search kosong — kemungkinan diblokir Cloudflare atau selector berubah.');
    return out;
  });
  cache.set(key, data, 10 * 60 * 1000);
  return data;
}

async function getEpisodes(animeSlugOrId, baseOverride = null) {
  // animeSlugOrId: "attack-on-titan-173" atau "173" (angka di ujung slug).
  const id = String(animeSlugOrId).split('-').pop();
  const key = `hianime:episodes:${baseOverride || 'any'}:${id}`;
  const hit = cache.get(key);
  if (hit) return hit;
  const { data } = await tryBases(async (http) => {
    const res = await http.get(`/ajax/v2/episode/list/${id}`);
    const html = res.data?.html || '';
    const $ = cheerio.load(html);
    const out = [];
    // .ep-item ITU SENDIRI <a>-nya (class "ssl-item ep-item",
    // data-number + data-id di elemen itu) — bukan parent berisi <a>.
    // Dicek 2026-12-04 di hianimex: find('a') di dalamnya kosong,
    // makanya daftar episode selalu kosong sebelum fix ini.
    $('.ep-item').each((_, el) => {
      const $el = $(el);
      const a = $el.is('a') ? $el : $el.find('a').first();
      const episodeId = $el.attr('data-id') || a.attr('data-id');
      const num = Number($el.attr('data-number') || a.attr('data-number') || $el.attr('data-number'));
      const title = ($el.attr('title') || a.attr('title') || $el.text() || '').trim();
      if (episodeId) out.push({ episode: num, episodeId, title });
    });
    // Fallback: kalau list kosong, kembalikan html mentah untuk debug.
    if (!out.length) throw new Error('Daftar episode kosong — kemungkinan selector berubah atau diblokir Cloudflare.');
    return out;
  }, baseOverride);
  cache.set(key, data, 10 * 60 * 1000);
  return data;
}

async function getServers(animeEpisodeId, baseOverride = null) {
  const key = `hianime:servers:${baseOverride || 'any'}:${animeEpisodeId}`;
  const hit = cache.get(key);
  if (hit) return hit;
  const { data } = await tryBases(async (http) => {
    const res = await http.get('/ajax/v2/episode/servers', {
      params: { episodeId: animeEpisodeId },
    });
    const html = res.data?.html || '';
    const $ = cheerio.load(html);
    const out = [];
    // Sama seperti episode: data-id / data-type / data-server-id ada di
    // elemen .server-item itu sendiri (div.item.server-item), <a> di
    // dalamnya cuma label "HD-1". Dicek 2026-12-04 di hianimex.
    $('.server-item').each((_, el) => {
      const $el = $(el);
      const a = $el.find('a').first();
      const serverId = $el.attr('data-id') || a.attr('data-id');
      const server = ($el.attr('data-server-id') || $el.attr('data-server') || a.attr('data-server-id') || '').trim();
      const category = ($el.attr('data-type') || a.attr('data-type') || '').trim().toLowerCase(); // sub / dub / raw
      const label = (a.text() || $el.text() || '').trim();
      if (serverId) out.push({ serverId, server: server || label, category: category || 'sub', label });
    });
    if (!out.length) throw new Error('Daftar server kosong — kemungkinan selector berubah atau diblokir Cloudflare.');
    return out;
  }, baseOverride);
  cache.set(key, data, 10 * 60 * 1000);
  return data;
}

async function getSources({ animeEpisodeId, server = 'hd-1', category = 'sub', serverId = null, base: baseOverride = null }) {
  const key = `hianime:sources:${baseOverride || 'any'}:${animeEpisodeId}:${server}:${category}`;
  const hit = cache.get(key);
  if (hit) return hit;

  // Kalau serverId belum diketahui, ambil dulu dari getServers().
  let sid = serverId;
  if (!sid) {
    const servers = await getServers(animeEpisodeId, baseOverride);
    const match =
      servers.find((s) => s.server === server && s.category === category) ||
      servers.find((s) => s.category === category) ||
      servers[0];
    if (!match) throw new Error('Server tidak ditemukan untuk episode ini.');
    sid = match.serverId;
    server = match.server || server;
  }

  const { base, data } = await tryBases(async (http, base) => {
    const res = await http.get('/ajax/v2/episode/sources', {
      params: { id: sid, server, category },
    });
    const body = res.data || {};
    // Bentuk umum aniwatch-api v2:
    // { link, sources: [{url, type, quality}], tracks: [{file, label, kind}], intro, outro }
    const sources = (body.sources || []).map((s) => ({
      url: s.url || s.file,
      quality: s.quality || s.label || 'auto',
      isM3U8: /\.m3u8/i.test(s.url || s.file || ''),
    })).filter((s) => s.url);
    const subtitles = (body.tracks || body.subtitles || [])
      .filter((t) => t.kind === 'captions' || t.label)
      .map((t) => ({ lang: t.label || t.lang, url: t.file || t.url, kind: t.kind || 'captions' }));
    return {
      base,
      embedUrl: body.link || null,
      // Kalau sources kosong tapi link ada, berarti masih terenkripsi / embed.
      isEncrypted: sources.length === 0 && !!body.link,
      sources,
      subtitles,
      intro: body.intro || null, // { start, end } dalam detik
      outro: body.outro || null,
      headers: { Referer: `${base}/`, 'User-Agent': UA },
    };
  }, baseOverride);
  // Cache lebih pendek — link .m3u8 cepat kedaluwarsa.
  cache.set(key, data, 5 * 60 * 1000);
  return data;
}

module.exports = { search, getEpisodes, getServers, getSources, bases };
