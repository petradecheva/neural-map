import { useState, type FormEvent } from 'react'
import { uploadDocument } from '../api/documents'
import type { UploadResponse } from '../types/api'

type Props = {
  onUploaded: (uploaded: UploadResponse) => void
}

function UploadForm({ onUploaded }: Props) {
  const [file, setFile] = useState<File | null>(null)
  const [uploading, setUploading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault() // stop the browser's default: reloading the page
    if (!file) return
    setUploading(true)
    setError(null)
    try {
      const uploaded = await uploadDocument(file)
      onUploaded(uploaded)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Upload failed.')
    } finally {
      setUploading(false)
    }
  }

  return (
    <form onSubmit={handleSubmit} className="flex flex-col gap-3 rounded-lg border border-slate-200 bg-white p-6">
      <input
        type="file"
        accept="application/pdf"
        onChange={(event) => setFile(event.target.files?.[0] ?? null)}
        className="text-sm text-slate-600 file:mr-3 file:cursor-pointer file:rounded file:border file:border-slate-300 file:bg-slate-100 file:px-3 file:py-1.5 file:text-slate-700 hover:file:bg-slate-200"
      />
      <button
        type="submit"
        disabled={!file || uploading}
        className="rounded bg-blue-600 px-4 py-2 text-white disabled:bg-slate-300"
      >
        {uploading ? 'Uploading…' : 'Upload PDF'}
      </button>
      {error && <p className="text-sm text-red-600">{error}</p>}
    </form>
  )
}
export default UploadForm