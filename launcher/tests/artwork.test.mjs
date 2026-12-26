import test from 'node:test';
import assert from 'node:assert/strict';
import { QuestStore } from '../core/meta.mjs';
import { State } from '../core/state.mjs';
import { loadLibraryArtwork, currentArtwork } from '../core/artwork.mjs';

test('owned artwork uses the exact public listing and hero image without credentials', async () => {
  const api = new QuestStore('private-token', async (_url, options) => {
    assert.equal(options.body.has('access_token'), false);
    assert.equal(JSON.parse(options.body.get('variables')).itemId, '123456');
    return Response.json({ data: { item: { id:'123456', hero:{uri:'https://cdn.oculuscdn.com/art.jpg'} } } });
  });
  assert.equal(await api.artwork('123456'), 'https://cdn.oculuscdn.com/art.jpg');
  api.request = async () => Response.json({ data:{ item:{id:'654321',hero:{uri:'wrong'}} } });
  await assert.rejects(api.artwork('123456'), /requested artwork/);
});

test('library refresh preserves artwork, ownership and installed state through enrichment', async () => {
  const state = new State('unused');
  state.put({id:'123456',source:'meta',owned:true,installed:true,image:'cached'});
  state.put({id:'123456',source:'meta',owned:true,image:''});
  assert.equal(state.data.games[0].image,'cached');
  await loadLibraryArtwork(state.data.games, {artwork:async()=> 'new-art'}, async(id,patch)=>state.put({id,...patch}));
  assert.equal(state.data.games[0].image,'new-art');
  assert.equal(state.data.games[0].owned,true);
  assert.equal(state.data.games[0].installed,true);
});

test('artwork requests are bounded, cached, and do not erase images on failure', async () => {
  const now = Date.now();
  const games = Array.from({length:8},(_,i)=>({id:String(100000+i),source:'meta',image:i===0?'cached':''}));
  games.push({id:'local:game',source:'installed'}, {id:'999999',source:'meta',image:'fresh',artworkCheckedAt:now});
  let active=0, peak=0, calls=0;
  const api = {artwork:async()=>{ calls++; active++; peak=Math.max(peak,active); await new Promise(r=>setTimeout(r,2)); active--; throw new Error('offline'); }};
  await loadLibraryArtwork(games,api,async(id,patch)=>Object.assign(games.find(g=>g.id===id),patch),now);
  assert.equal(calls,8); assert.ok(peak<=3); assert.equal(games[0].image,'cached');
  await loadLibraryArtwork(games,api,async()=>assert.fail('retry too soon'),now+1000);
  assert.equal(calls,8);
});

test('a signed-in session asks graph.oculus.com when the public storefront is unavailable', async () => {
  const seen = [];
  const api = new QuestStore('private-token', async (url, options) => {
    seen.push({ url: String(url), token: options.body.get('access_token') });
    if (String(url).includes('www.meta.com')) return new Response('<html>error</html>', { status: 400, headers: { 'content-type': 'text/html' } });
    return Response.json({ data: { item: { id: '123456', hero: { uri: 'https://scontent.oculuscdn.com/art.jpg' } } } });
  });
  assert.equal(await api.artwork('123456'), 'https://scontent.oculuscdn.com/art.jpg');
  assert.deepEqual(seen, [{ url: 'https://www.meta.com/ocapi/graphql', token: null }, { url: 'https://graph.oculus.com/graphql', token: 'private-token' }]);
});

test('without a Meta session an unavailable public storefront stays an error', async () => {
  let calls = 0;
  const api = new QuestStore('', async () => { calls++; return new Response('<html>error</html>', { status: 400, headers: { 'content-type': 'text/html' } }); });
  await assert.rejects(api.artwork('123456'), /Meta request failed \(400\)/);
  assert.equal(calls, 1);
});

test('artwork checked before the saved Meta session arrived is looked up again with it', async () => {
  const now = Date.now();
  const game = { id: '123456', source: 'meta' };
  await loadLibraryArtwork([game], { artwork: async () => { throw new Error('unavailable'); } }, async (_, patch) => Object.assign(game, patch), now);
  assert.equal(game.artworkSignedIn, false);
  assert.equal(game.image, undefined);
  let calls = 0;
  const api = { token: 'session', artwork: async () => { calls++; return 'https://scontent.oculuscdn.com/art.jpg'; } };
  await loadLibraryArtwork([game], api, async (_, patch) => Object.assign(game, patch), now + 1000);
  assert.equal(calls, 1);
  assert.equal(game.image, 'https://scontent.oculuscdn.com/art.jpg');
  assert.equal(game.artworkSignedIn, true);
  await loadLibraryArtwork([game], api, async () => assert.fail('refreshed again too soon'), now + 2000);
});

test('Meta CDN artwork is refreshed before its signed expiry', async () => {
  const now = Date.UTC(2026, 0, 1);
  const oe = ((now + 12 * 3600000) / 1000).toString(16);
  const game = { id: '123456', source: 'meta', artworkSignedIn: true, artworkCheckedAt: now - 3 * 86400000,
    image: `https://scontent.oculuscdn.com/v/t1/art.jpg?stp=dst-jpg&oe=${oe}&_nc_ht=scontent.oculuscdn.com` };
  let calls = 0;
  const api = { token: 'session', artwork: async () => { calls++; return `https://scontent.oculuscdn.com/v/t1/new.jpg?oe=${((now + 5 * 86400000) / 1000).toString(16)}`; } };
  await loadLibraryArtwork([game], api, async (_, patch) => Object.assign(game, patch), now);
  assert.equal(calls, 1);
  assert.match(game.image, /new\.jpg/);
});

test('a failed refresh of expiring artwork waits an hour before retrying', async () => {
  const now = Date.UTC(2026, 0, 1);
  const oe = ((now - 3600000) / 1000).toString(16);
  const game = { id: '123456', source: 'meta', artworkSignedIn: true, artworkCheckedAt: now - 2 * 3600000,
    image: `https://scontent.oculuscdn.com/v/t1/art.jpg?oe=${oe}` };
  let calls = 0;
  const api = { token: 'session', artwork: async () => { calls++; throw new Error('offline'); } };
  await loadLibraryArtwork([game], api, async (_, patch) => Object.assign(game, patch), now);
  assert.equal(calls, 1);
  assert.equal(game.artworkCheckedAt, now);
  await loadLibraryArtwork([game], api, async () => assert.fail('retried too soon'), now + 1000);
  assert.equal(calls, 1);
});

test('a mismatched or artwork-less public listing falls back to the signed-in session', async () => {
  const mismatch = async url => String(url).includes('www.meta.com')
    ? Response.json({ data: { item: { id: '999999', hero: { uri: 'https://cdn.oculuscdn.com/wrong.jpg' } } } })
    : Response.json({ data: { item: { id: '123456', cover_landscape_image: { uri: 'https://scontent.oculuscdn.com/art.jpg' } } } });
  assert.equal(await new QuestStore('private-token', mismatch).artwork('123456'), 'https://scontent.oculuscdn.com/art.jpg');
  const empty = async url => String(url).includes('www.meta.com')
    ? Response.json({ data: { item: { id: '123456', hero: { uri: '' } } } })
    : Response.json({ data: { item: { id: '123456', hero: { uri: 'https://scontent.oculuscdn.com/art.jpg' } } } });
  assert.equal(await new QuestStore('private-token', empty).artwork('123456'), 'https://scontent.oculuscdn.com/art.jpg');
});

test('a blocked public storefront is only tried once per lookup session', async () => {
  const seen = [];
  const api = new QuestStore('private-token', async (url, options) => {
    seen.push({ url: String(url), token: options.body.get('access_token') });
    if (String(url).includes('www.meta.com')) return new Response('<html>error</html>', { status: 400, headers: { 'content-type': 'text/html' } });
    return Response.json({ data: { item: { id: '123456', hero: { uri: 'https://scontent.oculuscdn.com/art.jpg' } } } });
  });
  for (let i = 0; i < 3; i++) assert.equal(await api.artwork('123456'), 'https://scontent.oculuscdn.com/art.jpg');
  assert.deepEqual(seen.map(s => s.url), ['https://www.meta.com/ocapi/graphql', 'https://graph.oculus.com/graphql', 'https://graph.oculus.com/graphql', 'https://graph.oculus.com/graphql']);
  assert.deepEqual(seen.map(s => s.token), [null, 'private-token', 'private-token', 'private-token']);
});

test('only unexpired Meta CDN artwork counts as cover art', () => {
  const now = Date.UTC(2026, 0, 1);
  const future = ((now + 3600000) / 1000).toString(16), past = ((now - 3600000) / 1000).toString(16);
  assert.equal(currentArtwork({ image: 'data:image/png;base64,AAAA' }, now), '');
  assert.equal(currentArtwork({ image: `https://scontent.oculuscdn.com/art.jpg?oe=${future}` }, now), `https://scontent.oculuscdn.com/art.jpg?oe=${future}`);
  assert.equal(currentArtwork({ image: `https://scontent.oculuscdn.com/art.jpg?oe=${past}` }, now), '');
  assert.equal(currentArtwork({ image: 'https://cdn.oculuscdn.com/art.jpg' }, now), 'https://cdn.oculuscdn.com/art.jpg');
});

test('artwork with an unreadable oe expiry falls back to the weekly retry', async () => {
  const now = Date.UTC(2026, 0, 1);
  const games = [
    { id: '123456', source: 'meta', artworkSignedIn: true, artworkCheckedAt: now - 1000, image: 'https://scontent.oculuscdn.com/art.jpg?oe=zzz' },
    { id: '123457', source: 'meta', artworkSignedIn: true, artworkCheckedAt: now - 30 * 86400000, image: 'https://scontent.oculuscdn.com/art.jpg?oe=0' },
  ];
  let calls = 0;
  const api = { token: 'session', artwork: async () => { calls++; return 'https://scontent.oculuscdn.com/new.jpg'; } };
  await loadLibraryArtwork(games, api, async (id, patch) => Object.assign(games.find(g => g.id === id), patch), now);
  assert.equal(calls, 1);
  assert.equal(games[0].image, 'https://scontent.oculuscdn.com/art.jpg?oe=zzz');
  assert.equal(games[1].image, 'https://scontent.oculuscdn.com/new.jpg');
});

test('a superseded lookup stops before fetching the rest of the library', async () => {
  const now = Date.now();
  const games = Array.from({ length: 8 }, (_, i) => ({ id: String(100000 + i), source: 'meta' }));
  let calls = 0;
  const api = { token: 'session', artwork: async () => { calls++; return 'https://scontent.oculuscdn.com/art.jpg'; } };
  await loadLibraryArtwork(games, api, async () => {}, now, () => calls < 1);
  assert.equal(calls, 1);
});
