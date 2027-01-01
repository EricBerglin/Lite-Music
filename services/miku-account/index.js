const http = require('node:http')
const env = process.env.CLOUDBASE_ENV || 'mikumiku-test-d8gry3ixr966c42c1'
const gatewayBase = 'https://' + env + '.api.tcloudbasegateway.com'

class Failure extends Error {
  constructor(status, code) { super(code); this.status = status }
}

async function verify(header) {
  const result = await fetch(gatewayBase + '/auth/v1/user/me', {
    headers: { Authorization: header }, redirect: 'error', signal: AbortSignal.timeout(6000)
  })
  if ([401, 403].includes(result.status)) throw new Failure(401, 'invalid_session')
  if (!result.ok) throw new Failure(503, 'auth_unavailable')
  const identity = await result.json()
  if (typeof identity.email !== 'string' || !identity.email.includes('@')) throw new Failure(403, 'email_required')
  return identity.sub
}

async function transaction(pool, sub, work) {
  const db = await pool.connect()
  let broken = false
  try {
    await db.query('BEGIN')
    await db.query("SET LOCAL statement_timeout = '5s'")
    await db.query("SELECT set_config('miku.subject',$1,true)", [sub])
    await db.query('SELECT pg_advisory_xact_lock(hashtextextended($1,0))', [env + ':' + sub])
    const key = ['cloudbase', env, sub]
    const mapped = await db.query(
      'SELECT user_id FROM public.mikumiku_auth_identities WHERE provider=$1 AND provider_scope=$2 AND provider_user_id=$3', key)
    const id = mapped.rows[0]?.user_id ?? require('node:crypto').randomUUID()
    await db.query("SELECT set_config('miku.uid',$1,true)", [id])
    if (!mapped.rows.length) {
      await db.query('INSERT INTO public.mikumiku_users(id,nickname) VALUES($1,$2)', [id, 'Miku 用户'])
      await db.query('INSERT INTO public.mikumiku_auth_identities(provider,provider_scope,provider_user_id,user_id) VALUES($1,$2,$3,$4)', [...key, id])
    }
    const output = await work(db, id)
    await db.query('COMMIT')
    return output
  } catch (error) {
    try { await db.query('ROLLBACK') } catch { broken = true }
    throw error
  } finally { db.release(broken) }
}

function mapRpcError(status, body) {
  const msg = String(body?.message || body?.error || '')
  if (msg.includes('invalid_session') || status === 401) return new Failure(401, 'invalid_session')
  if (msg.includes('email_required')) return new Failure(403, 'email_required')
  if (msg.includes('missing_profile')) return new Failure(403, 'missing_profile')
  if (msg.includes('invalid_favorite')) return new Failure(400, 'invalid_favorite')
  if (msg.includes('invalid_playlist')) return new Failure(400, 'invalid_playlist')
  if (msg.includes('invalid_profile')) return new Failure(400, 'invalid_profile')
  if (msg.includes('invalid_recommendation_config')) return new Failure(400, 'invalid_recommendation_config')
  if (msg.includes('test_limit')) return new Failure(409, 'test_limit')
  if (msg.includes('pagination_required')) return new Failure(409, 'pagination_required')
  if (status === 403) return new Failure(403, 'forbidden')
  return new Failure(503, 'service_unavailable')
}

function createRpcExecutor(baseUrl = gatewayBase) {
  async function callRpc(fnName, authHeader, payload) {
    const res = await fetch(baseUrl + '/v1/rdb/rest/rpc/' + fnName, {
      method: 'POST',
      headers: {
        Authorization: authHeader,
        'Content-Type': 'application/json',
        Accept: 'application/json'
      },
      body: JSON.stringify(payload || {}),
      redirect: 'error',
      signal: AbortSignal.timeout(8000)
    })
    let data = null
    try { data = await res.json() } catch { data = null }
    if (!res.ok) throw mapRpcError(res.status, data)
    return data
  }
  return {
    async execute(route, authHeader, item) {
      if (route === 'GET /v1/me') return callRpc('miku_get_me', authHeader, {})
      if (route === 'PUT /v1/me') {
        return callRpc('miku_update_profile', authHeader, {
          p_nickname: item.nickname, p_avatar_path: item.avatar_path
        })
      }
      if (route === 'GET /v1/favorites') return callRpc('miku_list_favorites', authHeader, {})
      if (route === 'PUT /v1/favorites') {
        return callRpc('miku_put_favorite', authHeader, {
          p_media_type: item[0], p_source: item[1], p_item_id: item[2]
        })
      }
      if (route === 'DELETE /v1/favorites') {
        return callRpc('miku_delete_favorite', authHeader, {
          p_media_type: item[0], p_source: item[1], p_item_id: item[2]
        })
      }
      if (route === 'GET /v1/playlists') {
        return callRpc('miku_get_heartbeat_playlist', authHeader, {})
      }
      if (route === 'PUT /v1/playlists') {
        return callRpc('miku_put_heartbeat_playlist', authHeader, {
          p_tracks: item
        })
      }
      if (route === 'GET /v1/recommendation-config') {
        return callRpc('miku_get_recommendation_config', authHeader, {})
      }
      if (route === 'PUT /v1/recommendation-config') {
        return callRpc('miku_put_recommendation_config', authHeader, {
          p_config: item
        })
      }
      throw new Failure(404, 'unknown_route')
    }
  }
}

async function input(req) {
  const bad = new Failure(400, 'invalid_favorite')
  if (req.headers['content-type']?.split(';')[0]?.trim().toLowerCase() !== 'application/json') throw bad
  let raw = ''
  for await (const chunk of req) {
    raw += chunk
    if (raw.length > 2048) throw bad
  }
  let data
  try { data = JSON.parse(raw) } catch { throw bad }
  if (!data || Object.keys(data).sort().join() !== 'item_id,media_type,source' ||
      !['music', 'video'].includes(data.media_type) || typeof data.source !== 'string' ||
      !/^[a-z0-9_-]{1,32}$/.test(data.source) || typeof data.item_id !== 'string' ||
      !/^[A-Za-z0-9_.:-]{1,128}$/.test(data.item_id)) throw bad
  return [data.media_type, data.source, data.item_id]
}

async function playlistInput(req) {
  const bad = new Failure(400, 'invalid_playlist')
  if (req.headers['content-type']?.split(';')[0]?.trim().toLowerCase() !== 'application/json') throw bad
  let raw = ''
  for await (const chunk of req) {
    raw += chunk
    if (raw.length > 262144) throw bad
  }
  let data
  try { data = JSON.parse(raw) } catch { throw bad }
  if (!data || typeof data !== 'object' || Array.isArray(data)) throw bad
  const keys = Object.keys(data)
  if (!keys.every(k => k === 'tracks' || k === 'name') || !Array.isArray(data.tracks) || data.tracks.length > 500) {
    throw bad
  }
  const allowedTrackKeys = new Set(['source', 'track_id', 'title', 'artist', 'cover_url', 'duration_sec'])
  const cleaned = []
  const seen = new Set()
  for (const t of data.tracks) {
    if (!t || typeof t !== 'object' || Array.isArray(t)) throw bad
    if (!Object.keys(t).every(k => allowedTrackKeys.has(k))) throw bad
    if (typeof t.source !== 'string' || !/^[a-z0-9_-]{1,32}$/.test(t.source)) throw bad
    if (typeof t.track_id !== 'string' || !/^[A-Za-z0-9_.:-]{1,128}$/.test(t.track_id)) throw bad
    const dedupKey = t.source + '|' + t.track_id
    if (seen.has(dedupKey)) continue
    seen.add(dedupKey)
    const dur = Number.isInteger(t.duration_sec) && t.duration_sec >= 0 ? Math.min(t.duration_sec, 86400) : 0
    cleaned.push({
      source: t.source,
      track_id: t.track_id,
      title: typeof t.title === 'string' ? t.title.slice(0, 200) : '',
      artist: typeof t.artist === 'string' ? t.artist.slice(0, 100) : '',
      cover_url: typeof t.cover_url === 'string' ? t.cover_url.slice(0, 500) : '',
      duration_sec: dur
    })
  }
  return cleaned
}

async function profileInput(req) {
  const bad = new Failure(400, 'invalid_profile')
  if (req.headers['content-type']?.split(';')[0]?.trim().toLowerCase() !== 'application/json') throw bad
  let raw = ''
  for await (const chunk of req) {
    raw += chunk
    if (raw.length > 65536) throw bad
  }
  let data
  try { data = JSON.parse(raw) } catch { throw bad }
  if (!data || typeof data !== 'object' || Array.isArray(data)) throw bad
  const keys = Object.keys(data)
  if (!keys.length || !keys.every(k => k === 'nickname' || k === 'avatar_path')) throw bad
  if (typeof data.nickname !== 'string') throw bad
  const nick = data.nickname.trim()
  if (nick.length < 1 || nick.length > 24 || /[\x00-\x1F\x7F]/.test(nick)) throw bad
  const avatar = typeof data.avatar_path === 'string' ? data.avatar_path : ''
  if (avatar !== '' &&
      !/^preset:(sakura|miku|star|note|cloud|cat)$/.test(avatar) &&
      !(avatar.length <= 48064 && /^data:image\/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+$/.test(avatar))) {
    throw bad
  }
  return { nickname: nick, avatar_path: avatar }
}

async function recommendationConfigInput(req) {
  const bad = new Failure(400, 'invalid_recommendation_config')
  if (req.headers['content-type']?.split(';')[0]?.trim().toLowerCase() !== 'application/json') throw bad
  let raw = ''
  for await (const chunk of req) {
    raw += chunk
    if (raw.length > 131072) throw bad
  }
  let data
  try { data = JSON.parse(raw) } catch { throw bad }
  if (!data || typeof data !== 'object' || Array.isArray(data)) throw bad
  const keys = Object.keys(data)
  if (keys.length !== 1 || keys[0] !== 'config') throw bad
  const cfg = data.config
  if (!cfg || typeof cfg !== 'object' || Array.isArray(cfg)) throw bad
  return cfg
}

function normalizeUrl(rawUrl) {
  const prefix = (process.env.ROUTE_PREFIX || '').replace(/\/+$/, '')
  if (prefix && rawUrl && rawUrl.startsWith(prefix + '/')) {
    return rawUrl.slice(prefix.length)
  }
  return rawUrl || ''
}

function server(backend, authenticate = verify) {
  let minute = 0, count = 0
  const isRpcBackend = backend && typeof backend.execute === 'function'
  return http.createServer(async (req, res) => {
    res.setHeader('Content-Type', 'application/json')
    res.setHeader('Cache-Control', 'no-store')
    try {
      const now = Math.floor(Date.now() / 60000)
      if (minute !== now) { minute = now; count = 0 }
      if (++count > 600) throw new Failure(429, 'rate_limit')
      const route = req.method + ' ' + normalizeUrl(req.url)
      if (![
        'GET /v1/me',
        'PUT /v1/me',
        'GET /v1/favorites',
        'PUT /v1/favorites',
        'DELETE /v1/favorites',
        'GET /v1/playlists',
        'PUT /v1/playlists',
        'GET /v1/recommendation-config',
        'PUT /v1/recommendation-config'
      ].includes(route))
        throw new Failure(404, 'unknown_route')
      const auth = req.headers.authorization
      if (!/^Bearer [^\s,]+$/.test(auth || '')) throw new Failure(401, 'missing_session')
      const sub = await authenticate(auth)
      if (typeof sub !== 'string' || !sub.trim()) throw new Failure(401, 'invalid_session')
      const item = req.method === 'GET'
        ? null
        : (route === 'PUT /v1/playlists'
            ? await playlistInput(req)
            : (route === 'PUT /v1/me'
                ? await profileInput(req)
                : (route === 'PUT /v1/recommendation-config'
                    ? await recommendationConfigInput(req)
                    : await input(req))))
      const value = isRpcBackend
        ? await backend.execute(route, auth, item)
        : await transaction(backend, sub, async (db, id) => {
            if (route === 'GET /v1/me') {
              const profile = await db.query('SELECT id,nickname FROM public.mikumiku_users WHERE id=$1', [id])
              if (!profile.rows.length) throw new Failure(403, 'missing_profile')
              return profile.rows[0]
            }
            if (!item) {
              const list = await db.query('SELECT media_type,source,item_id FROM public.mikumiku_favorites WHERE user_id=$1 ORDER BY created_at DESC,media_type,source,item_id LIMIT 501', [id])
              if (list.rows.length > 500) throw new Failure(409, 'pagination_required')
              return { items: list.rows }
            }
            if (req.method === 'PUT') {
              await db.query('INSERT INTO public.mikumiku_favorites(user_id,media_type,source,item_id) VALUES($1,$2,$3,$4) ON CONFLICT DO NOTHING', [id, ...item])
              const size = await db.query('SELECT count(*) AS n FROM public.mikumiku_favorites WHERE user_id=$1', [id])
              if (+size.rows[0].n > 500) throw new Failure(409, 'test_limit')
            } else {
              await db.query('DELETE FROM public.mikumiku_favorites WHERE user_id=$1 AND media_type=$2 AND source=$3 AND item_id=$4', [id, ...item])
            }
            return { ok: true }
          })
      res.end(JSON.stringify(value))
    } catch (e) {
      res.statusCode = e instanceof Failure ? e.status : 503
      res.end(JSON.stringify({ error: { code: e instanceof Failure ? e.message : 'service_unavailable' } }))
    }
  })
}

module.exports = { server, createRpcExecutor }

if (require.main === module) {
  const mode = process.env.MIKU_DB_MODE || 'rpc'
  let backend
  if (mode === 'pg') {
    const { Pool } = require('pg')
    if (!process.env.PGDATABASE || process.env.PGUSER !== 'miku_api' || !process.env.PGHOST)
      throw new Error('Configure restricted PG connection')
    const pool = new Pool({ max: 3, connectionTimeoutMillis: 5000, ssl: { rejectUnauthorized: true } })
    pool.on('error', () => console.error('Database connection interrupted'))
    backend = pool
  } else {
    backend = createRpcExecutor(gatewayBase)
  }
  server(backend).listen(Number(process.env.PORT || 9000), '0.0.0.0')
}
