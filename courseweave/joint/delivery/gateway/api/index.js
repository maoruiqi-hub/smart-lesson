import {get,put} from '@vercel/blob'
import {handle} from '../course.mjs'
import {ledger} from '../ledger.mjs'
import templates from '../templates.json' with {type:'json'}

const budget=ledger({get,put})
export default {
  fetch(request) {
    const {DEEPSEEK_API_KEY,GRANT_SHA256,EXPIRES_AT,ENABLED}=process.env
    return handle(request, {
      DEEPSEEK_API_KEY, GRANT_SHA256, EXPIRES_AT, ENABLED,
      PER_MINUTE:'3', PER_DAY:'50', TOTAL:'100', BUDGET:{getByName:()=>budget}
    }, templates, fetch)
  }
}
