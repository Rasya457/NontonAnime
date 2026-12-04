// Jalankan lokal: npm install && npm run dev  ->  http://localhost:3001/api/health
// Vercel memakai api/index.js, file ini hanya untuk lokal.
// Env dibaca dari shell / .env yang di-load manual — tanpa dotenv, biar
// tidak ada dependensi tambahan. Contoh: PORT=3001 node server.js
const app = require('./api/index');

const PORT = process.env.PORT || 3001;
app.listen(PORT, () => {
  console.log(`anime-starter-backend jalan di http://localhost:${PORT}`);
  console.log(`Cek: http://localhost:${PORT}/api/health`);
  console.log(`Coba: http://localhost:${PORT}/api/anilist/search?q=attack%20on%20titan`);
});
