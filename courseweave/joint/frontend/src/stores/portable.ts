import {ref} from 'vue'

export const portable=typeof document!=='undefined' && !!document.querySelector('meta[name="wenshu-portable"]')
export const showConnection=ref(false)

export const sceneStatus=ref<Record<string,boolean>>()
