// Keep the library usable while fetching artwork, with bounded requests and a
// retry delay for unavailable/delisted apps. Meta signs CDN URLs with an expiry
// (`oe`, a hex Unix time), so artwork is refreshed a day before it passes; art
// checked without a Meta session is repeated once a session is available.
const artworkOf = game => game.image && !game.image.startsWith('data:') ? game.image : '';
function artworkExpiry(url) {
  const oe = url.match(/[?&]oe=([0-9a-f]+)/i)?.[1];
  return oe ? parseInt(oe, 16) * 1000 : 0;
}
// Artwork that has not passed its signed expiry; an APK icon does not count.
export function currentArtwork(game, now = Date.now()) {
  const art = artworkOf(game);
  const expiry = artworkExpiry(art);
  return art && !(expiry && expiry <= now) ? art : '';
}
function refreshDue(game) {
  const art = artworkOf(game);
  const expiry = artworkExpiry(art);
  // Retry after an hour when the artwork expires (or there is none yet), otherwise after a week.
  const retry = (game.artworkCheckedAt || 0) + (expiry || !art ? 3600000 : 7 * 86400000);
  return Math.max(expiry ? expiry - 86400000 : 0, retry);
}
export async function loadLibraryArtwork(games, api, update, now = Date.now(), current = () => true) {
  const session = Boolean(api.token);
  const pending = games.filter(g => g.source === 'meta' && /^\d+$/.test(g.id) &&
    ((session && !g.artworkSignedIn && !artworkOf(g)) || now >= refreshDue(g)))
    // Installed and downloaded games are the ones the player sees first.
    .sort((a, b) => Number(Boolean(b.downloaded || b.installed || b.nativeInstalled)) - Number(Boolean(a.downloaded || a.installed || a.nativeInstalled)));
  let next = 0;
  await Promise.all(Array.from({ length: Math.min(3, pending.length) }, async () => {
    // A newer lookup (for example one made once the Meta session arrives) can stop this sweep early;
    // a request already in flight still reports its result (the caller guards writes).
    while (next < pending.length && current()) {
      const game = pending[next++];
      let image = '';
      try { image = await api.artwork(game.id); } catch { /* Preserve cached art on network/API failures. */ }
      await update(game.id, { ...(image ? { image } : {}), artworkCheckedAt: now, artworkSignedIn: session });
    }
  }));
}
