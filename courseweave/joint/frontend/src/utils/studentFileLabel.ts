// Keep original names for searching and downloads. Suppress storage IDs in the UI.
export function showStudentFileName(name?: string | null, title?: string | null) {
  if (!name || name === title) return false
  const stem = name.replace(/\.[^.]+$/, '')
  if (stem === title) return false
  return !/^(?:[a-f0-9]{32}|[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12})$/i.test(stem)
}
