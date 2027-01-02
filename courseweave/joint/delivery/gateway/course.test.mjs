import test from 'node:test'
import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import templates from './templates.json' with {type:'json'}
import {handle,teachingRequest} from './course.mjs'

const grant = 'wc1_'+'0'.repeat(64)
const authorization = 'Bearer '+grant
const env = {GRANT_SHA256:createHash('sha256').update(grant).digest('hex'), ENABLED:'true',
  DEEPSEEK_API_KEY:'synthetic-upstream', EXPIRES_AT:'2099-01-01T00:00:00Z', PER_MINUTE:'3', PER_DAY:'50', TOTAL:'100',
  BUDGET:{getByName:() => ({reserve:async()=>true})}}
const example = t => ({...t.body,input:t.body.input+'示例',instructions:t.body.instructions.replace('最适合的 0 道题。','最适合的 2 道题。')
  .replace('共 0 题。你只负责','共 1 题。你只负责').replace('恰好有 0 项，','恰好有 1 项，')
  .replace('完整数组。\n[]\n','完整数组。\n[{"questionId":17,"questionScore":2.50}]\n')})
const body = example(templates[0])
const request = (data, auth=authorization) => new Request('https://course.example.net/v1/responses',
  {method:'POST',headers:{authorization:auth},body:JSON.stringify(data)})

test('all seven scenes, both graph schemas, interactive grading and variable paper size',()=>{
  assert.equal(new Set(templates.map(t=>t.scene)).size,7)
  assert.equal(templates.length,16)
  for (const t of templates) {
    const data=example(t)
    assert.deepEqual(teachingRequest(data, templates),data)
    assert.equal(teachingRequest({...data,input:data.input+'X'.repeat(t.inputLimit)},templates),undefined)
    assert.equal(teachingRequest({...data,instructions:data.instructions+'!'},templates),undefined)
  }
})

test('reject revoked, expired, disabled, unbounded, incorrect or over-limit requests before upstream',async()=>{
  let count=0
  const invoke=(r,e={})=>handle(r,{...env,...e},templates,async()=>{count++})
  for (const change of [{ENABLED:'false'}, {EXPIRES_AT:'invalid'}, {EXPIRES_AT:'2020-01-01'}, {TOTAL:'0'}, {DEEPSEEK_API_KEY:''}])
    assert.equal((await invoke(request(body),change)).status,403)
  assert.equal((await invoke(request(body),{GRANT_SHA256:''})).status,401)
  assert.equal((await invoke(request(body,'Bearer wrong'))).status,401)
  assert.equal((await invoke(request(body),{BUDGET:{getByName:()=>({reserve:async()=>false})}})).status,429)
  for (const change of [{model:'other'},{tools:[]},{store:true},{max_output_tokens:5000},{input:'a'.repeat(200000)}])
    assert.equal((await invoke(request({...body,...change}))).status,400)
  assert.equal((await invoke(new Request('https://example.net/v1/files'))).status,404)
  assert.equal(count,0)
})

test('fixed upstream, no inherited headers, no tools, no error detail, one attempt',async()=>{
  let calls=0
  const r=await handle(request(body),env,templates,async (url,opt)=>{
    calls++
    assert.equal(url,'https://api.deepseek.com/v1/responses')
    assert.equal(opt.headers.Authorization,'Bearer '+env.DEEPSEEK_API_KEY)
    assert.deepEqual(JSON.parse(opt.body),body)
    return Response.json({model:body.model, status:'completed', output:[], debug:env.DEEPSEEK_API_KEY})
  })
  assert.equal(calls,1)
  assert.equal(r.status,200)
  assert.ok(!(await r.text()).includes(env.DEEPSEEK_API_KEY))
  const bad=await handle(request(body),env,templates,async()=>new Response(env.DEEPSEEK_API_KEY,{status:401}))
  assert.equal(bad.status,401)
  assert.ok(!(await bad.text()).includes(env.DEEPSEEK_API_KEY))
})

test('only inline homework images may be forwarded',()=>{
  const hw=example(templates.find(t=>t.scene==='HOMEWORK'))
  const image={type:'input_image',image_url:'data:image/png;base64,iVBORw0KGgoAAA=='}
  const attach=(t,x=image)=>({...t,input:[{role:'user',content:[{type:'input_text',text:t.input},x]}]})
  assert.deepEqual(teachingRequest(attach(hw),templates),attach(hw))
  assert.equal(teachingRequest(attach(body),templates),undefined)
  assert.equal(teachingRequest(attach(hw,{...image,image_url:'https://example.org/a.png'}),templates),undefined)
})

test('a secret is read only after authentication, validation and quota reservation', async()=>{
  let loaded=0
  const options={...env,DEEPSEEK_API_KEY:undefined,readKey:async()=>{loaded++;return 'private-test-value'}}
  const invoke=(req, settings=options)=>handle(req,settings,templates,async (_,opt)=>{
    assert.equal(opt.headers.Authorization,'Bearer private-test-value')
    return Response.json({model:body.model,status:'completed',output:[]})
  })
  assert.equal((await invoke(request(body,'Bearer wrong'))).status,401)
  assert.equal((await invoke(request({...body,tools:[]}))).status,400)
  assert.equal((await invoke(request(body),{...options,BUDGET:{getByName:()=>({reserve:async()=>false})}})).status,429)
  assert.equal(loaded,0)
  assert.equal((await invoke(request(body))).status,200)
  assert.equal(loaded,1)
})

test('four-dimensional grading guidance applies only after validating the original template',async()=>{
  const homework=example(templates.find(t=>t.scene==='HOMEWORK' && t.body.text?.format?.name==='course_grading'))
  let sent
  const upstream=async (_,options)=>{
    sent=JSON.parse(options.body)
    return Response.json({model:body.model,status:'completed',output:[]})
  }
  assert.equal((await handle(request(homework),env,templates,upstream)).status,200)
  assert.ok(sent.instructions.startsWith(homework.instructions))
  assert.match(sent.instructions,/非空短句/)
  assert.deepEqual({...sent,instructions:homework.instructions},homework)
  assert.equal((await handle(request(sent),env,templates,upstream)).status,400)
})

test('paper preview only accepts matching sizes and numeric question rows',()=>{
  const sample = example(templates.find(t=>t.scene==='PAPER' && t.body.instructions.includes('完整数组。')))
  for (const change of ['"questionId":"text"','"extra":1,"questionId":17']) {
    assert.equal(teachingRequest({...sample,instructions:sample.instructions.replace('"questionId":17',change)},templates),undefined)
  }
  assert.equal(teachingRequest({...sample,instructions:sample.instructions.replace('恰好有 1 项','恰好有 2 项')},templates),undefined)
})
