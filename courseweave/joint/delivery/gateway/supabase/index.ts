import postgres from 'npm:postgres@3.4.7'
import {handle} from './course.mjs'
import templates from './templates.json' with {type:'json'}
import settings from './demo.json' with {type:'json'}

const sql = postgres(Deno.env.get('SUPABASE_DB_URL')!, {
  max:1, prepare:false, idle_timeout:10, connect_timeout:5
})
const budget = {
  async reserve(_grant:string, limits:{minute:number,day:number,total:number}, check:boolean) {
    const [row] = await sql`select wenshu_private.reserve(${check},${limits.minute},${limits.day},${limits.total}) allowed`
    return row?.allowed === true
  }
}
const env = {
  ...settings,
  BUDGET: { getByName:()=>budget },
  async readKey(){
    const [row] = await sql`select decrypted_secret from vault.decrypted_secrets where name='wenshu_deepseek'`
    return row?.decrypted_secret
  }
}

// The function authenticates the course grant itself, before making any database calls.
Deno.serve((request:Request)=>{
  const url = new URL(request.url)
  if (!/^\/(?:functions\/v1\/)?wenshu\/v1\/(?:models\/deepseek-flash|responses)$/.test(url.pathname))
    return new Response(null,{status:404})
  url.pathname=url.pathname.slice(url.pathname.indexOf('/wenshu/')+7)
  return handle(new Request(url,request),env,templates,fetch)
})
