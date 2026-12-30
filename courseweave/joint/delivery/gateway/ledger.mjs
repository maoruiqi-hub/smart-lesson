// One private object per demo. Store timestamps only, never prompts, replies or tokens.
export function ledger({get,put}, path='demo/calls.json') {
  return {
    async reserve(_id, limits, check) {
      const file = await get(path,{access:'private',useCache:false})
      if (file && (file.statusCode !== 200 || !file.blob.etag)) return false
      const calls = file ? await new Response(file.stream).json() : []
      if (!Array.isArray(calls) || !calls.every(Number.isSafeInteger)) return false
      const now = Date.now()
      const day = t => Math.floor((t + 8*3600000) / 86400000)
      if (calls.length >= limits.total || calls.filter(t=>day(t)===day(now)).length >= limits.day) return false
      if (check) return true
      if (calls.filter(t=>t>now-60000).length >= limits.minute) return false
      // Atomic create or compare-and-swap. On conflicts do not send a paid request.
      await put(path, JSON.stringify([...calls,now]), {
        access:'private',addRandomSuffix:false,contentType:'application/json',
        ...(file ? {allowOverwrite:true,ifMatch:file.blob.etag} : {allowOverwrite:false})
      })
      return true
    }
  }
}
