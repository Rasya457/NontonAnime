// AniList GraphQL — sumber metadata resmi, tanpa API key untuk data publik.
// https://docs.anilist.co/reference/object/query
// Catatan jujur: dari beberapa IP datacenter (termasuk VM ini, 2026-11-21 &
// 2026-12-04) AniList kadang diblokir Cloudflare ("Your request was blocked").
// Dari laptop / Vercel biasanya lolos. Kode di sini tidak menyembunyikan itu:
// kalau upstream error, kembalikan 502 + pesan aslinya.
const axios = require('axios');
const cache = require('./cache');

const ANILIST_URL = 'https://graphql.anilist.co';
const UA = process.env.UPSTREAM_USER_AGENT || 'Mozilla/5.0';

async function query(graphqlQuery, variables) {
  const { data } = await axios.post(
    ANILIST_URL,
    { query: graphqlQuery, variables },
    {
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
        'User-Agent': UA,
      },
      timeout: 15000,
    }
  );
  if (data.errors) throw new Error(data.errors.map((e) => e.message).join('; '));
  return data.data;
}

function simplify(media) {
  if (!media) return null;
  return {
    id: media.id,
    title: media.title || {},
    cover: media.coverImage?.large || media.coverImage?.medium || null,
    banner: media.bannerImage || null,
    score: media.averageScore ? media.averageScore / 10 : null, // 85 -> 8.5
    format: media.format || null,
    status: media.status || null,
    season: media.season || null,
    seasonYear: media.seasonYear || null,
    episodes: media.episodes || null,
    duration: media.duration || null,
    genres: media.genres || [],
    description: media.description || null,
    studios: (media.studios?.nodes || []).map((s) => s.name),
    characters: (media.characters?.nodes || []).map((c) => ({
      name: c.name?.full,
      image: c.image?.large,
      role: c.role,
    })),
  };
}

async function searchAnime(q, page = 1, perPage = 20) {
  const key = `anilist:search:${q}:${page}:${perPage}`;
  const hit = cache.get(key);
  if (hit) return hit;
  const data = await query(
    `query ($search: String, $page: Int, $perPage: Int) {
      Page(page: $page, perPage: $perPage) {
        media(search: $search, type: ANIME) {
          id title { romaji english native }
          coverImage { large medium }
          averageScore format status season seasonYear episodes genres
        }
      }
    }`,
    { search: q, page, perPage }
  );
  const out = (data.Page?.media || []).map(simplify);
  cache.set(key, out, 30 * 60 * 1000);
  return out;
}

async function getAnimeById(id) {
  const key = `anilist:anime:${id}`;
  const hit = cache.get(key);
  if (hit) return hit;
  const data = await query(
    `query ($id: Int) {
      Media(id: $id, type: ANIME) {
        id title { romaji english native }
        coverImage { large medium } bannerImage description
        averageScore format status season seasonYear episodes duration genres
        studios { nodes { name } }
        characters(sort: ROLE, perPage: 10) {
          nodes { name { full } image { large } }
        }
        recommendations(perPage: 10) {
          nodes { mediaRecommendation { id title { romaji english } coverImage { large } averageScore } }
        }
      }
    }`,
    { id: Number(id) }
  );
  const media = simplify(data.Media);
  if (media) {
    media.recommendations = (data.Media.recommendations?.nodes || [])
      .map((n) => n.mediaRecommendation)
      .filter(Boolean)
      .map((m) => ({
        id: m.id,
        title: m.title,
        cover: m.coverImage?.large,
        score: m.averageScore ? m.averageScore / 10 : null,
      }));
  }
  cache.set(key, media, 60 * 60 * 1000);
  return media;
}

async function getTrending(page = 1, perPage = 20) {
  const key = `anilist:trending:${page}:${perPage}`;
  const hit = cache.get(key);
  if (hit) return hit;
  const data = await query(
    `query ($page: Int, $perPage: Int) {
      Page(page: $page, perPage: $perPage) {
        media(type: ANIME, sort: TRENDING_DESC) {
          id title { romaji english native }
          coverImage { large medium }
          averageScore format status season seasonYear episodes genres
        }
      }
    }`,
    { page, perPage }
  );
  const out = (data.Page?.media || []).map(simplify);
  cache.set(key, out, 30 * 60 * 1000);
  return out;
}

module.exports = { searchAnime, getAnimeById, getTrending };
