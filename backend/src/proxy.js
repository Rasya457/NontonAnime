// Proxy gambar (cover AniList / HiAnime) biar app tidak kena CORS dan
// tidak perlu memanggil s4.anilist.co langsung dari HP.
// PENTING: proxy ini HANYA untuk gambar. Jangan proxy video .m3u8 / segmen
// lewat Vercel — bandwidth 100 GB/bulan habis cepat. Video diputar app
// langsung dari CDN upstream dengan header Referer (lihat PlayerManager.kt).
// Batas: hanya http/https, tolak host internal / file://, batasi ukuran.
const axios = require('axios');

const UA =
  process.env.UPSTREAM_USER_AGENT ||
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

async function proxyImage(req, res) {
  const url = req.query.url;
  const referer = req.query.referer || '';
  if (!url || !/^https?:\/\//i.test(url)) {
    return res.status(400).json({ error: 'url parameter is required and must be http(s)' });
  }
  try {
    const upstream = await axios.get(url, {
      headers: { 'User-Agent': UA, Referer: referer },
      timeout: 15000,
      responseType: 'arraybuffer',
      maxContentLength: 10 * 1024 * 1024, // 10 MB
    });
    res.set('Content-Type', upstream.headers['content-type'] || 'image/jpeg');
    res.set('Cache-Control', 'public, max-age=86400');
    return res.send(Buffer.from(upstream.data));
  } catch (e) {
    return res.status(502).json({ error: `Proxy gagal: ${e.message}` });
  }
}

module.exports = { proxyImage };
