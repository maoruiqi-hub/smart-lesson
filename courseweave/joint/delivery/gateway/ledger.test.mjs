import test from 'node:test'
import assert from 'node:assert/strict'
import {ledger} from './ledger.mjs'
test('no overbooking on simultaneous first writes, later conflicts or restart',async()=>{
  let value, rev=0
  const db={
    async get(){return rev?{statusCode:200,blob:{etag:String(rev)},stream:value}:null},
    async put(path,s,opt){
      if(rev && (!opt.allowOverwrite || opt.ifMatch!==String(rev)))throw Error('conflict')
      value=s; rev++
    }
  }
  const call=check=>ledger(db).reserve('a',{minute:3,day:2,total:2},check)
  assert.equal(await call(true),true)
  assert.equal(rev,0)
  for (let n=1;n<=2;n++) {
    const results=await Promise.allSettled([call(false),call(false),call(false)])
    assert.equal(results.filter(x=>x.value).length,1)
    assert.equal(rev,n)
  }
  assert.equal(await call(false),false)
  assert.equal(await call(true),false)
  assert.equal(JSON.parse(value).length,2)
})
