const {test} = require('node:test')
const assert = require('node:assert/strict')
const {PGlite} = require('@electric-sql/pglite')
const {server, createRpcExecutor} = require('./index')
const fs = require('node:fs')

test('two isolated email identities over HTTP with PostgreSQL policies',async t=>{
  const db = new PGlite()
  t.after(()=>db.close())
  await db.exec(`
    CREATE ROLE miku_api;
    CREATE TABLE mikumiku_users(id uuid primary key,nickname text);
    CREATE TABLE mikumiku_auth_identities(provider text,provider_scope text,provider_user_id text,
      user_id uuid references mikumiku_users,primary key(provider,provider_scope,provider_user_id));
    CREATE TABLE mikumiku_favorites(user_id uuid references mikumiku_users,
      media_type text check(media_type in ('music','video')),source text,item_id text,
      created_at timestamptz default now(),primary key(user_id,media_type,source,item_id));
    ALTER TABLE mikumiku_users ENABLE ROW LEVEL SECURITY;
    ALTER TABLE mikumiku_auth_identities ENABLE ROW LEVEL SECURITY;
    ALTER TABLE mikumiku_favorites ENABLE ROW LEVEL SECURITY;
  `)
  await db.exec(fs.readFileSync(__dirname+'/role.sql','utf8'))
  await db.exec('SET ROLE miku_api')
  // PGlite has one connection. Queue leases like a pool of size one.
  let tail = Promise.resolve()
  const pool = {async connect(){
    const previous=tail
    let release
    tail=new Promise(resolve=>{release=resolve})
    await previous
    return {query:db.query.bind(db),release}
  }}
  const app=server(pool,async header=>new Map([['Bearer A','test-a'],['Bearer B','test-b']]).get(header))
  await new Promise(resolve=>app.listen(0,'127.0.0.1',resolve))
  t.after(()=>app.close())
  const req=async (who,method='GET',body,path='favorites',status=200)=>{
    const response=await fetch('http://127.0.0.1:'+app.address().port+'/v1/'+path,{
      headers:{'Content-Type':'application/json',...(who?{authorization:'Bearer '+who}:{})},
      method,body:JSON.stringify(body)})
    const result=await response.json()
    assert.equal(response.status,status,JSON.stringify(result))
    return result
  }
  await req(null,'GET',undefined,'me',401)
  await req('invalid','GET',undefined,'favorites',401)
  const me=x=>req(x,'GET',undefined,'me')
  const [a,a2,b]=await Promise.all([me('A'),me('A'),me('B')])
  assert.equal(a.id,a2.id)
  assert.notEqual(a.id,b.id)
  const f={media_type:'video',source:'bilibili',item_id:'BV1234567890'}
  await req('A','PUT',f)
  await req('A','PUT',f)
  assert.deepEqual((await req('B')).items,[])
  await req('B','GET',undefined,'favorites?user_id='+a.id,404)
  for (const method of ['PUT','DELETE']) await req('B',method,{...f,user_id:a.id},'favorites',400)
  await req('B','PATCH',f,'favorites',404)
  await req('B','DELETE',f)
  await req('B','PUT',f)
  await req('B','DELETE',f)
  assert.deepEqual((await req('A')).items,[f])
  await req('A','DELETE',f)
  assert.deepEqual((await req('A')).items,[])
  await db.exec("BEGIN")
  await db.query("SELECT set_config('miku.uid',$1,true)",[b.id])
  assert.equal((await db.query("SELECT id FROM mikumiku_users WHERE id=$1",[a.id])).rows.length,0)
  await assert.rejects(db.query("INSERT INTO mikumiku_favorites(user_id,media_type,source,item_id) VALUES($1,'video','bilibili','other')",[a.id]),{code:'42501'})
  await db.exec("ROLLBACK")
  await db.exec('RESET ROLE')
  await db.exec(fs.readFileSync(__dirname+'/rollback.sql','utf8'))
  assert.equal((await db.query('SELECT * FROM mikumiku_users')).rows.length,2)
})

test('CloudBase verifier fails closed before database access',async t=>{
  const original = global.fetch
  const app = server({connect(){throw new Error('unexpected database access')}})
  await new Promise(resolve=>app.listen(0,'127.0.0.1',resolve))
  t.after(()=>{global.fetch=original; app.close()})
  for (const [status,payload,expected] of [[401,{},401],[200,{sub:'anonymous'},403],
      [200,{email:'a@example.invalid'},401],[503,{},503]]) {
    let called=false
    global.fetch=async (url,options)=>{
      called=true
      assert.equal(url,'https://mikumiku-test-d8gry3ixr966c42c1.api.tcloudbasegateway.com/auth/v1/user/me')
      assert.equal(options.headers.Authorization,'Bearer fixture')
      return Response.json(payload,{status})
    }
    const response=await original('http://127.0.0.1:'+app.address().port+'/v1/me',
      {headers:{authorization:'Bearer fixture'}})
    assert.equal(called,true)
    assert.equal(response.status,expected)
  }
})

test('Restricted RPC executor forwards user token without admin creds and enforces error mapping',async t=>{
  const original = global.fetch
  const calls = []
  global.fetch = async (url, options) => {
    calls.push({ url, method: options.method || 'GET', auth: options.headers.Authorization, body: options.body })
    if (url.endsWith('/auth/v1/user/me')) {
      return Response.json({ sub: 'sub-a', email: 'a@example.com' }, { status: 200 })
    }
    if (url.endsWith('/v1/rdb/rest/rpc/miku_get_me')) {
      return Response.json({ id: '00000000-0000-4000-8000-000000000001', mid: 999999, nickname: 'Miku 用户', avatar_path: '' }, { status: 200 })
    }
    if (url.endsWith('/v1/rdb/rest/rpc/miku_update_profile')) {
      const parsed = JSON.parse(options.body)
      assert.deepEqual(Object.keys(parsed).sort(), ['p_avatar_path', 'p_nickname'])
      return Response.json({ id: '00000000-0000-4000-8000-000000000001', mid: 999999, nickname: parsed.p_nickname, avatar_path: parsed.p_avatar_path }, { status: 200 })
    }
    if (url.endsWith('/v1/rdb/rest/rpc/miku_put_favorite')) {
      const parsed = JSON.parse(options.body)
      assert.deepEqual(Object.keys(parsed).sort(), ['p_item_id', 'p_media_type', 'p_source'])
      return Response.json({ ok: true }, { status: 200 })
    }
    if (url.endsWith('/v1/rdb/rest/rpc/miku_delete_favorite')) {
      return Response.json({ message: 'test_limit' }, { status: 400 })
    }
    if (url.endsWith('/v1/rdb/rest/rpc/miku_get_heartbeat_playlist')) {
      return Response.json({
        name: '心动歌单',
        updated_at: '2026-12-30T04:00:00Z',
        tracks: [{ source: 'bilibili', track_id: 'BV1Xupu6qEE8:42530636251', sort_order: 0, title: '再会', artist: 'Ayase', cover_url: '', duration_sec: 240 }]
      }, { status: 200 })
    }
    if (url.endsWith('/v1/rdb/rest/rpc/miku_put_heartbeat_playlist')) {
      const parsed = JSON.parse(options.body)
      assert.equal(Array.isArray(parsed.p_tracks), true)
      assert.equal(parsed.p_tracks.length, 1)
      return Response.json({ ok: true, name: '心动歌单', count: 1, updated_at: '2026-12-30T04:00:00Z' }, { status: 200 })
    }
    if (url.endsWith('/v1/rdb/rest/rpc/miku_get_recommendation_config')) {
      return Response.json({ config: { schemaVersion: 2, activeProfileId: 'preset_acg_world', profiles: [{ id: 'preset_acg_world' }] }, updated_at: '2026-12-30T09:00:00Z' }, { status: 200 })
    }
    if (url.endsWith('/v1/rdb/rest/rpc/miku_put_recommendation_config')) {
      const parsed = JSON.parse(options.body)
      assert.equal(parsed.p_config.activeProfileId, 'preset_acg_world')
      return Response.json({ ok: true, updated_at: '2026-12-30T09:00:00Z' }, { status: 200 })
    }
    return Response.json({ message: 'not found' }, { status: 404 })
  }
  const app = server(createRpcExecutor())
  await new Promise(resolve => app.listen(0, '127.0.0.1', resolve))
  t.after(() => { global.fetch = original; app.close() })

  const r1 = await original('http://127.0.0.1:' + app.address().port + '/v1/me', {
    headers: { authorization: 'Bearer user-jwt-a' }
  })
  assert.equal(r1.status, 200)
  const me1 = await r1.json()
  assert.equal(me1.nickname, 'Miku 用户')
  assert.equal(me1.mid, 999999)

  // Profile update rejects attempts to mutate mid, accepts valid nickname & preset/image avatar
  const rProfBad = await original('http://127.0.0.1:' + app.address().port + '/v1/me', {
    method: 'PUT',
    headers: { authorization: 'Bearer user-jwt-a', 'content-type': 'application/json' },
    body: JSON.stringify({ nickname: 'Eric', mid: 100001 })
  })
  assert.equal(rProfBad.status, 400)

  const rProfOk = await original('http://127.0.0.1:' + app.address().port + '/v1/me', {
    method: 'PUT',
    headers: { authorization: 'Bearer user-jwt-a', 'content-type': 'application/json' },
    body: JSON.stringify({ nickname: 'Eric', avatar_path: 'preset:sakura' })
  })
  assert.equal(rProfOk.status, 200)
  const profOk = await rProfOk.json()
  assert.equal(profOk.nickname, 'Eric')
  assert.equal(profOk.avatar_path, 'preset:sakura')
  assert.equal(profOk.mid, 999999)

  const r2 = await original('http://127.0.0.1:' + app.address().port + '/v1/favorites', {
    method: 'PUT',
    headers: { authorization: 'Bearer user-jwt-a', 'content-type': 'application/json' },
    body: JSON.stringify({ media_type: 'video', source: 'bilibili', item_id: 'BV1xx411c7mD' })
  })
  assert.equal(r2.status, 200)
  assert.deepEqual(await r2.json(), { ok: true })

  // Heartbeat playlist PUT + GET + reject forged user_id
  const rPlBad = await original('http://127.0.0.1:' + app.address().port + '/v1/playlists', {
    method: 'PUT',
    headers: { authorization: 'Bearer user-jwt-a', 'content-type': 'application/json' },
    body: JSON.stringify({ user_id: 'forged', tracks: [] })
  })
  assert.equal(rPlBad.status, 400)

  const rPlPut = await original('http://127.0.0.1:' + app.address().port + '/v1/playlists', {
    method: 'PUT',
    headers: { authorization: 'Bearer user-jwt-a', 'content-type': 'application/json' },
    body: JSON.stringify({
      tracks: [
        { source: 'bilibili', track_id: 'BV1Xupu6qEE8:42530636251', title: '再会', artist: 'Ayase', duration_sec: 240 },
        { source: 'bilibili', track_id: 'BV1Xupu6qEE8:42530636251', title: '再会', artist: 'Ayase', duration_sec: 240 }
      ]
    })
  })
  assert.equal(rPlPut.status, 200)
  assert.equal((await rPlPut.json()).count, 1)

  const rPlGet = await original('http://127.0.0.1:' + app.address().port + '/v1/playlists', {
    headers: { authorization: 'Bearer user-jwt-a' }
  })
  assert.equal(rPlGet.status, 200)
  const plBody = await rPlGet.json()
  assert.equal(plBody.name, '心动歌单')
  assert.equal(plBody.tracks.length, 1)

  // Recommendation config PUT/GET + reject forged user_id
  const rRecBad = await original('http://127.0.0.1:' + app.address().port + '/v1/recommendation-config', {
    method: 'PUT',
    headers: { authorization: 'Bearer user-jwt-a', 'content-type': 'application/json' },
    body: JSON.stringify({ user_id: 'forged', config: {} })
  })
  assert.equal(rRecBad.status, 400)

  const rRecPut = await original('http://127.0.0.1:' + app.address().port + '/v1/recommendation-config', {
    method: 'PUT',
    headers: { authorization: 'Bearer user-jwt-a', 'content-type': 'application/json' },
    body: JSON.stringify({ config: { schemaVersion: 2, activeProfileId: 'preset_acg_world', profiles: [{ id: 'preset_acg_world' }] } })
  })
  assert.equal(rRecPut.status, 200)

  const rRecGet = await original('http://127.0.0.1:' + app.address().port + '/v1/recommendation-config', {
    headers: { authorization: 'Bearer user-jwt-a' }
  })
  assert.equal(rRecGet.status, 200)
  assert.equal((await rRecGet.json()).config.activeProfileId, 'preset_acg_world')

  // Verify RPC never receives user_id or admin key
  assert.equal(calls.every(c => c.auth === 'Bearer user-jwt-a'), true)

  const r3 = await original('http://127.0.0.1:' + app.address().port + '/v1/favorites', {
    method: 'DELETE',
    headers: { authorization: 'Bearer user-jwt-a', 'content-type': 'application/json' },
    body: JSON.stringify({ media_type: 'video', source: 'bilibili', item_id: 'BV1xx411c7mD' })
  })
  assert.equal(r3.status, 409)
})
