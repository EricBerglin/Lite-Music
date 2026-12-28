import fs from 'node:fs'
import {createHash} from 'node:crypto'
const read = name => JSON.parse(fs.readFileSync('config/'+name+'.json','utf8'))
const r=read('release'), c=read('changelog')
if(!r.published || !r.lite || !r.versionCode) throw Error('Incomplete release')
for(const e of c.releases) e.latest=e.version===r.tagName
if(!c.releases.some(e=>e.latest)){
  const date=r.publishedAt.slice(0,10)
  c.updatedAt=date
  c.releases.unshift({version:r.tagName,versionName:r.versionName,versionCode:r.versionCode,date,
    title:'MikuMiku '+r.tagName,summary:r.releaseNotes||'详见 GitHub Releases',latest:true,released:true,
    experimental:false,releaseUrl:r.releaseUrl,groups:[]})
}
fs.writeFileSync('config/changelog.json', JSON.stringify(c,null,2)+'\n')
const hash=createHash('sha256').update(JSON.stringify(r)).digest('hex')
fs.writeFileSync('public/release-id.txt',hash+'\n')
