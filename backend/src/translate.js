// Auto-translate subtitle Inggris -> Indonesia, ala Anibeam.
// Anibeam menampilkan "Bahasa Indonesia (Auto-Translate)" — bukan fansub.
// Starter ini meniru itu dengan endpoint Google Translate tidak resmi
// (translate.googleapis.com/translate_a/single?client=gtx), yang gratis
// tanpa API key tapi tidak dijamin stabil / tidak dibatasi rate.
// Aturan: cache hasil per episode, terjemah per batch, gagal -> fallback
// ke subtitle Inggris asli (jangan pernah kembalikan error kosong ke player).
const axios = require('axios');
const cache = require('./cache');

const UA =
  process.env.UPSTREAM_USER_AGENT ||
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

async function translateText(text, targetLang = 'id') {
  if (!text || !text.trim()) return text;
  const { data } = await axios.get('https://translate.googleapis.com/translate_a/single', {
    params: { client: 'gtx', sl: 'en', tl: targetLang, dt: 't', q: text },
    headers: { 'User-Agent': UA },
    timeout: 15000,
  });
  // data[0] = [[terjemahan, asli, ...], ...]
  const parts = (data?.[0] || []).map((p) => p?.[0]).filter(Boolean);
  return parts.join('') || text;
}

// Terjemah per batch (maks ~40 baris per request) biar URL tidak kepanjangan.
async function translateLines(lines, targetLang = 'id') {
  const out = [];
  for (let i = 0; i < lines.length; i += 40) {
    const batch = lines.slice(i, i + 40);
    const joined = batch.join('\n');
    const translated = await translateText(joined, targetLang);
    out.push(...translated.split('\n'));
  }
  // Kalau jumlah baris meleset (Google menggabung baris), isi sisanya dengan asli.
  while (out.length < lines.length) out.push(lines[out.length]);
  return out.slice(0, lines.length);
}

// Parse VTT sederhana: blok "00:00:01.000 --> 00:00:04.000" + teks.
function parseVtt(vtt) {
  const blocks = [];
  const parts = vtt.replace(/\r/g, '').split('\n\n');
  for (const part of parts) {
    const lines = part.split('\n').filter(Boolean);
    if (!lines.length) continue;
    if (lines[0].trim() === 'WEBVTT') continue;
    const timeIdx = lines.findIndex((l) => l.includes('-->'));
    if (timeIdx === -1) continue;
    blocks.push({
      timing: lines[timeIdx],
      text: lines.slice(timeIdx + 1).join('\n'),
      prefix: lines.slice(0, timeIdx),
    });
  }
  return blocks;
}

function buildVtt(blocks) {
  return 'WEBVTT\n\n' + blocks.map((b) => [...b.prefix, b.timing, b.text].join('\n')).join('\n\n') + '\n';
}

// Ambil subtitle Inggris dari URL, terjemahkan, kembalikan string VTT Indo.
async function translateVttFromUrl(subtitleUrl, targetLang = 'id') {
  const key = `subtitle:${targetLang}:${subtitleUrl}`;
  const hit = cache.get(key);
  if (hit) return hit;
  const { data } = await axios.get(subtitleUrl, {
    headers: { 'User-Agent': UA },
    timeout: 15000,
    responseType: 'text',
  });
  const blocks = parseVtt(String(data));
  if (!blocks.length) throw new Error('Subtitle tidak bisa diparse (bukan VTT?).');
  const texts = blocks.map((b) => b.text);
  const translated = await translateLines(texts, targetLang);
  const out = buildVtt(blocks.map((b, i) => ({ ...b, text: translated[i] || b.text })));
  cache.set(key, out, 24 * 60 * 60 * 1000); // terjemahan boleh di-cache lama
  return out;
}

// Terjemah VTT yang sudah ada di tangan (dipakai kalau app kirim teks langsung).
async function translateVttText(vttText, targetLang = 'id') {
  const blocks = parseVtt(vttText);
  if (!blocks.length) throw new Error('Subtitle tidak bisa diparse (bukan VTT?).');
  const texts = blocks.map((b) => b.text);
  const translated = await translateLines(texts, targetLang);
  return buildVtt(blocks.map((b, i) => ({ ...b, text: translated[i] || b.text })));
}

module.exports = { translateText, translateLines, parseVtt, buildVtt, translateVttFromUrl, translateVttText };
