import type { ErrorResponse, ProcessingState, UploadResponse } from '../types/api'
async function readJson<T>(response: Response): Promise<T> {
  if (!response.ok) {
    let message = `Request failed (${response.status})`
    try {
      const body = (await response.json()) as ErrorResponse
      if (body.message) message = body.message
    } catch {
      // no JSON body: keep the general message
    }
    throw new Error(message)
  }
  return (await response.json()) as T
}

export async function uploadDocument(file: File): Promise<UploadResponse> {
  const form = new FormData()
  form.append('file', file) // the backend expects the field name "file"
  const response = await fetch('/api/documents', { method: 'POST', body: form })
  return readJson<UploadResponse>(response)
}

export async function getStatus(id: string): Promise<ProcessingState> {
  const response = await fetch(`/api/documents/${id}/status`)
  return readJson<ProcessingState>(response)
}