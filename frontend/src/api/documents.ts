import type { ChatAnswer, DocumentSummary, ErrorResponse, KnowledgeGraph, ProcessingState, UploadResponse } from '../types/api'

// Throws an Error with the backend's message if the request failed.
async function throwIfFailed(response: Response): Promise<void> {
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
}

async function readJson<T>(response: Response): Promise<T> {
  await throwIfFailed(response)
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

// Concepts and relationships together (only when processing is DONE, otherwise 409)
export async function getGraph(id: string): Promise<KnowledgeGraph> {
  const response = await fetch(`/api/documents/${id}/graph`)
  return readJson<KnowledgeGraph>(response)
}

export async function listDocuments(): Promise<DocumentSummary[]> {
  const response = await fetch('/api/documents')
  return readJson<DocumentSummary[]>(response)
}

// The backend answers 204 No Content: there is no JSON to read.
export async function deleteDocument(id: string): Promise<void> {
  const response = await fetch(`/api/documents/${id}`, { method: 'DELETE' })
  await throwIfFailed(response)
}

// Runs the AI again on a saved document. The backend answers 202 with the new state (QUEUED).
export async function reprocessDocument(id: string): Promise<ProcessingState> {
  const response = await fetch(`/api/documents/${id}/process`, { method: 'POST' })
  return readJson<ProcessingState>(response)
}

// Asks the AI a question about the document, optionally about one concept. Takes about 30 s to 2 min on a CPU.
export async function askQuestion(id: string, question: string, conceptId: string | null): Promise<ChatAnswer> {
  const response = await fetch(`/api/documents/${id}/chat`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ question, conceptId }),
  })
  return readJson<ChatAnswer>(response)
}
