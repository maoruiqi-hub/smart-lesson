const model = 'deepseek-flash'
const metadata = '/v1/models/' + model
const generate = '/v1/responses'
const reply = (status, data = {error: 'course_ai_unavailable'}) =>
  Response.json(data, {status, headers: {'Cache-Control': 'no-store'}})

async function boundedJson(message, limit) {
  if (!message.body || Number(message.headers.get('content-length')) > limit) throw Error()
  const reader = message.body.getReader()
  const data = new Uint8Array(limit)
  let length = 0
  for (;;) {
    const {done, value} = await reader.read()
    if (done) break
    if (length + value.length > limit) {
      await reader.cancel()
      throw Error()
    }
    data.set(value, length)
    length += value.length
  }
  return JSON.parse(new TextDecoder('utf-8', {fatal:true}).decode(data.subarray(0, length)))
}

// The preview template has two identical counts and a server-generated numeric
// question/mark array. Accept no other fields, text or substitutions.
function paperTemplate(instructions) {
  const fixed = instructions.replace(/最适合的 (?:[1-9][0-9]?|100) 道题。/, '最适合的 0 道题。')
  if (fixed === instructions && fixed.includes('最适合的 0 道题。')) return
  if (!fixed.includes('下方为本次 questions 的完整数组。')) return fixed
  const size = fixed.match(/共 ([1-9][0-9]?|100) 题。你只负责选择教学内容。返回的 questions 必须恰好有 \1 项，/)
  const line = fixed.match(/下方为本次 questions 的完整数组。\n(\[[^\n]*\])\n/)
  if (!size || !line || line[1].length > 8000) return
  const rows = line[1].slice(1,-1).split('},{')
  if (rows.length !== Number(size[1]) || !/^\[\{.*\}\]$/.test(line[1])) return
  if (!line[1].slice(2,-2).split('},{').every(row =>
    /^"questionId":[1-9]\d{0,18},"questionScore":(?:0|[1-9]\d{0,5})(?:\.\d{1,2})?$/.test(row))) return
  return fixed.replace(size[0], '共 0 题。你只负责选择教学内容。返回的 questions 必须恰好有 0 项，')
    .replace(line[0], '下方为本次 questions 的完整数组。\n[]\n')
}

export function teachingRequest(raw, templates) {
  if (Array.isArray(raw?.input)) {
    const [message] = raw.input
    if (raw.input.length!==1 || message?.role!=='user' || !Array.isArray(message.content) || message.content.length!==2) return
    const [text,img] = message.content
    if (text?.type!=='input_text' || typeof text.text!=='string' || img?.type!=='input_image' ||
        typeof img.image_url!=='string' || img.image_url.length>2796227 ||
        !/^data:image\/(?:jpeg;base64,\/9j\/|png;base64,iVBORw0KGgo)[A-Za-z0-9+/]*={0,2}$/.test(img.image_url)) return
    const safe = teachingRequest({...raw,input:text.text},templates.filter(t=>t.scene==='HOMEWORK'))
    if (!safe) return
    safe.input=[{role:'user',content:[{type:'input_text',text:safe.input},{type:'input_image',image_url:img.image_url}]}]
    return safe
  }
  if (typeof raw?.input !== 'string' || typeof raw.instructions !== 'string' ||
      raw.model !== model || raw.store !== false || !Number.isSafeInteger(raw.max_output_tokens)) return
  const fixed = paperTemplate(raw.instructions)
  const template = templates.find(t => t.body.instructions === fixed)
  if (!template) return
  const {body, inputLimit} = template
  if (Object.keys(raw).some(k => !Object.hasOwn(body,k)) ||
      raw.max_output_tokens < 1 || raw.max_output_tokens > body.max_output_tokens ||
      !raw.input.startsWith(body.input) || !raw.input.slice(body.input.length).trim() ||
      raw.input.length > body.input.length + inputLimit) return
  return {...body, instructions:raw.instructions, input:raw.input, max_output_tokens:raw.max_output_tokens}
}

export async function handle(req, env, templates, upstream) {
  try {
    const url = new URL(req.url)
    const check = url.pathname === metadata && req.method === 'GET'
    if (url.search || (!check && !(url.pathname === generate && req.method === 'POST'))) return reply(404)
    const limits = {minute:Number(env.PER_MINUTE), day:Number(env.PER_DAY), total:Number(env.TOTAL)}
    if (env.ENABLED !== 'true' || (!env.DEEPSEEK_API_KEY && !env.readKey) || !(Date.parse(env.EXPIRES_AT) > Date.now()) ||
        !Object.values(limits).every(n => Number.isSafeInteger(n) && n > 0 && n <= 100)) return reply(403)
    const grant = /^Bearer (wc1_[a-f0-9]{64})$/.exec(req.headers.get('authorization'))?.[1]
    if (!grant) return reply(401)
    const hash = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(grant))
    const id = Array.from(new Uint8Array(hash), n => n.toString(16).padStart(2,'0')).join('')
    if (!env.GRANT_SHA256?.split(',').includes(id)) return reply(401)
    const options = {method:req.method, redirect:'manual', headers:{
      'Content-Type':'application/json'
    }, signal:AbortSignal.timeout(check ? 6500 : 170000)}
    if (!check) {
      let body
      try { body = teachingRequest(await boundedJson(req, 3 * 1024 * 1024), templates) }
      catch { return reply(400) }
      if (!body) return reply(400)
      // Match the stricter non-blank fields required by GradingRules after template validation.
      if (body.text?.format?.name === 'course_grading' && body.text.format.schema.properties.dimensions) {
        body.instructions += '\n最终检查：R、L、K、I 各出现一次。每维 reason、strengths、issues、improvement 都要有非空短句，确实没有时填写“无”。每条知识点的 suggestion 必须有内容。列表中不能有空字符串或重复项，没有内容用 []。四维 evidence 必须逐字取自学生提交。'
      }
      options.body = JSON.stringify(body)
    }
    if (!(Date.parse(env.EXPIRES_AT) > Date.now())) return reply(403)
    if (!await env.BUDGET.getByName('course').reserve(id, limits, check)) return reply(429)
    if (!(Date.parse(env.EXPIRES_AT) > Date.now())) return reply(403)
    const key = env.readKey ? await env.readKey() : env.DEEPSEEK_API_KEY
    if (!key || !(Date.parse(env.EXPIRES_AT) > Date.now())) return reply(403)
    options.headers.Authorization = 'Bearer ' + key
    const response = await upstream('https://api.deepseek.com' + url.pathname, options)
    if (!response.ok) return reply([400,401,403,404,429].includes(response.status) ? response.status : 502)
    const data = await boundedJson(response, 2 * 1024 * 1024)
    if (check) return data.id === model ? reply(200,{id:model}) : reply(502)
    if (data.status !== 'completed' || !(data.model === model || data.model?.startsWith(model+'-'))) return reply(502)
    const output = data.output.filter(x => x.type === 'message').map(x => ({
      type:'message', content:x.content.map(c => c.type === 'output_text' ? {type:c.type, text:c.text} : {type:'refusal'})
    }))
    const usage = data.usage ?? {}
    const result = {model:data.model, status:data.status, output, usage:{
      input_tokens:usage.input_tokens, output_tokens:usage.output_tokens, total_tokens:usage.total_tokens,
      output_tokens_details:{reasoning_tokens:usage.output_tokens_details?.reasoning_tokens}
    }}
    if (JSON.stringify(result).includes(key)) return reply(502)
    return reply(200,result)
  } catch { return reply(502) }
}
