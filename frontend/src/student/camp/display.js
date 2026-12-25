import {ref} from 'vue'

// Presentation choices stay on this device. They never change a student's run.
function preference(key) {
  try {return localStorage.getItem('camp.'+key)==='1'} catch {return false}
}
export const quiet=ref(preference('quiet'))
export const larger=ref(preference('larger'))
export function display(key, value) {
  const target=key==='quiet'?quiet:larger
  target.value=!!value
  document.documentElement.classList.toggle('camp-'+key, target.value)
  try {localStorage.setItem('camp.'+key, target.value?'1':'0')} catch { /* tab only */ }
}
if (typeof document!=='undefined') {
  document.documentElement.classList.toggle('camp-quiet',quiet.value)
  document.documentElement.classList.toggle('camp-larger',larger.value)
}
