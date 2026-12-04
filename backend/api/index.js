// Entry Vercel (serverless) + dipakai juga oleh server.js lokal.
// Satu pola saja: Express app, export untuk @vercel/node.
const express = require('express');
const anilist = require('../src/anilist');
const hianime = require('../src/hianime');
const mapping = require('../src/mapping');
const sokuja = require('../src/sokuja');
const translate = require('../src/translate');
const { proxyImage } = require('../src/proxy');

const app = express();
app.use(express.json({ limit: '1mb' }));

// CORS longgar untuk starter (app kamu sendiri). Kalau sudah produksi,
// ganti '*' dengan origin aplikasi kamu.
app.use((req, res, next) => {
  res.set('Access-Control-Allow-Origin', '*');
  res.set('Access-Control-Allow-Headers', 'Content-Type');
  res.set('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
  if (req.method === 'OPTIONS') return res.sendStatus(204);
  next();
});

function upstreamError(res, e) {
  // Jangan bocorkan stack; kembalikan pesan upstream yang berguna.
  const status = e?.response?.status && e.response.status >= 400 ? 502 : 502;
  return res.status(status).json({ error: e.message || 'Upstream gagal', triedBases: e.triedBases || undefined });
}

app.get('/api/health', (req, res) => {
  res.json({
    ok: true,
    service: 'anime-starter-backend',
    hianimeBases: hianime.bases(),
    sokujaBases: sokuja.bases(),
    time: new Date().toISOString(),
  });
});

// --- AniList ---
app.get('/api/anilist/search', async (req, res) => {
  const q = String(req.query.q || '').trim();
  if (!q) return res.status(400).json({ error: 'q parameter is required' });
  try {
    res.json(await anilist.searchAnime(q, Number(req.query.page || 1)));
  } catch (e) { upstreamError(res, e); }
});

app.get('/api/anilist/anime/:id', async (req, res) => {
  try {
    const data = await anilist.getAnimeById(req.params.id);
    if (!data) return res.status(404).json({ error: 'Anime tidak ditemukan di AniList' });
    res.json(data);
  } catch (e) { upstreamError(res, e); }
});

app.get('/api/anilist/trending', async (req, res) => {
  try {
    res.json(await anilist.getTrending(Number(req.query.page || 1)));
  } catch (e) { upstreamError(res, e); }
});

// --- Mapping AniList ID -> HiAnime slug (perbaikan bug #9) ---
// GET /api/resolve?anilistId=16498
//   -> { anilistId, slug, title, confidence, method: "override"|"auto-match" }
// Kalau tidak ada yang cukup cocok: 404 + candidates (bukan firstOrNull).
app.get('/api/resolve', async (req, res) => {
  const anilistId = String(req.query.anilistId || '').trim();
  if (!anilistId) return res.status(400).json({ error: 'anilistId parameter is required' });
  try {
    res.json(await mapping.resolve(anilistId));
  } catch (e) {
    res.status(e.status || 502).json({
      error: e.message || 'Resolve gagal',
      candidates: e.candidates || undefined,
      triedBases: e.triedBases || undefined,
    });
  }
});

// GET /api/hianime/anime/by-anilist/16498/episodes
//   Resolve dulu pakai AniList ID, baru ambil episode — ini jalur yang
//   dipakai Kotlin sekarang (bukan search judul + firstOrNull).
app.get('/api/hianime/anime/by-anilist/:anilistId/episodes', async (req, res) => {
  try {
    const resolved = await mapping.resolve(req.params.anilistId);
    const episodes = await hianime.getEpisodes(resolved.slug, resolved.base || null);
    // Isi episode yang hilang dari HiAnime lewat Sokuja (kalau ada
    // override kurasi untuk slug ini) — lihat mapping.js.
    res.json({ ...resolved, episodes: mapping.fillMissingEpisodes(resolved.slug, episodes) });
  } catch (e) {
    res.status(e.status || 502).json({
      error: e.message || 'Upstream gagal',
      candidates: e.candidates || undefined,
      triedBases: e.triedBases || undefined,
    });
  }
});

// --- HiAnime ---
app.get('/api/hianime/search', async (req, res) => {
  const q = String(req.query.q || '').trim();
  if (!q) return res.status(400).json({ error: 'q parameter is required' });
  try {
    res.json(await hianime.search(q, Number(req.query.page || 1)));
  } catch (e) { upstreamError(res, e); }
});

app.get('/api/hianime/anime/:slug/episodes', async (req, res) => {
  try {
    // ?base=… opsional — pin ke base tempat slug ditemukan (lihat hianime.js).
    // Sama seperti rute by-anilist: isi episode yang hilang dari Sokuja.
    const episodes = await hianime.getEpisodes(req.params.slug, req.query.base ? String(req.query.base) : null);
    res.json(mapping.fillMissingEpisodes(req.params.slug, episodes));
  } catch (e) { upstreamError(res, e); }
});

app.get('/api/hianime/episode/servers', async (req, res) => {
  const animeEpisodeId = String(req.query.animeEpisodeId || '').trim();
  if (!animeEpisodeId) return res.status(400).json({ error: 'animeEpisodeId parameter is required' });
  try {
    res.json(await hianime.getServers(animeEpisodeId, req.query.base ? String(req.query.base) : null));
  } catch (e) { upstreamError(res, e); }
});

app.get('/api/hianime/episode/sources', async (req, res) => {
  const animeEpisodeId = String(req.query.animeEpisodeId || '').trim();
  if (!animeEpisodeId) return res.status(400).json({ error: 'animeEpisodeId parameter is required' });
  try {
    res.json(await hianime.getSources({
      animeEpisodeId,
      server: String(req.query.server || 'hd-1'),
      category: String(req.query.category || 'sub'),
      serverId: req.query.serverId ? String(req.query.serverId) : null,
      base: req.query.base ? String(req.query.base) : null,
    }));
  } catch (e) { upstreamError(res, e); }
});

// --- Subtitle auto-translate ---
// GET /api/subtitle/translate?url=<url .vtt Inggris>&lang=id
// atau POST { vtt: "...", lang: "id" }
// Mengembalikan text/vtt. Gagal -> 502, app harus fallback ke subtitle Inggris.
app.get('/api/subtitle/translate', async (req, res) => {
  const url = String(req.query.url || '').trim();
  const lang = String(req.query.lang || 'id');
  if (!url) return res.status(400).json({ error: 'url parameter is required (URL subtitle .vtt Inggris)' });
  try {
    const vtt = await translate.translateVttFromUrl(url, lang);
    res.set('Content-Type', 'text/vtt; charset=utf-8');
    res.send(vtt);
  } catch (e) { upstreamError(res, e); }
});

app.post('/api/subtitle/translate', async (req, res) => {
  const vtt = req.body?.vtt;
  const lang = String(req.body?.lang || 'id');
  if (!vtt) return res.status(400).json({ error: 'vtt field is required' });
  try {
    res.set('Content-Type', 'text/vtt; charset=utf-8');
    res.send(await translate.translateVttText(vtt, lang));
  } catch (e) { upstreamError(res, e); }
});

// --- Sokuja fallback ---
app.get('/api/sokuja/search', async (req, res) => {
  const q = String(req.query.q || '').trim();
  if (!q) return res.status(400).json({ error: 'q parameter is required' });
  try {
    res.json(await sokuja.search(q));
  } catch (e) { upstreamError(res, e); }
});

app.get('/api/sokuja/anime/:slug', async (req, res) => {
  try {
    res.json(await sokuja.getAnime(req.params.slug));
  } catch (e) { upstreamError(res, e); }
});

// --- Proxy gambar ---
app.get('/api/proxy', proxyImage);

app.use((req, res) => res.status(404).json({ error: 'Route tidak ditemukan', path: req.path }));

module.exports = app;
