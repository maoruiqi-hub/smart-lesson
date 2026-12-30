// Run with the dry-run Worker bundle and Miniflare 5 in an isolated test directory.
import {Miniflare, convertV4MiniflareOptions} from 'miniflare'
import {createHash,randomBytes} from 'node:crypto'
import {mkdtempSync} from 'node:fs'
import {tmpdir} from 'node:os'
import {join} from 'node:path'
import assert from 'node:assert/strict'
import test from 'node:test'
import templates from './templates.json' with {type:'json'}

const grant='wc1_'+randomBytes(32).toString('hex')
const headers={authorization:'Bearer '+grant}
const base='https://course.example.net/v1'
const model='deepseek-flash'
const settings={
  modules:true, scriptPath:'bundle/worker.js', compatibilityDate:'2026-01-01',
  durableObjects:{BUDGET:{className:'CourseBudget',useSQLite:true}},
  bindings:{DEEPSEEK_API_KEY:'only-a-test-key', ENABLED:'true', GRANT_SHA256:createHash('sha256').update(grant).digest('hex'),
    EXPIRES_AT:'2099-01-01T00:00:00Z',PER_MINUTE:'3',PER_DAY:'50',TOTAL:'100'},
  outboundService:async request=>{
    assert.equal(request.headers.get('Authorization'),'Bearer only-a-test-key')
    return request.method==='GET' ? Response.json({id:model}) : Response.json({status:'completed',model,output:[]})
  }
}

for (const [limit,n] of [['PER_MINUTE',3],['PER_DAY',2],['TOTAL',1]]) {
  test('concurrency and restart '+limit,async()=>{
    const path=mkdtempSync(join(tmpdir(),'wenshu-test-'))
    const opts={...settings,bindings:{...settings.bindings,[limit]:String(n)}}
    for (const allowed of [n,0]){
      const mf=new Miniflare({...convertV4MiniflareOptions(opts),resourcePersistencePath:path})
      try {
        const status=await mf.dispatchFetch(base+'/models/'+model,{headers})
        assert.equal(status.status,allowed || limit==='PER_MINUTE'?200:429)
        const codes=await Promise.all(Array.from({length:6},async()=>{
          const response=await mf.dispatchFetch(base+'/responses',{headers,method:'POST',
            body:JSON.stringify({...templates[0].body,input:'测试'})})
          return response.status
        }))
        assert.equal(codes.filter(c=>c===200).length,allowed)
        assert.equal(codes.filter(c=>c===429).length,6-allowed)
      } finally {await mf.dispose()}
    }
  })
}
