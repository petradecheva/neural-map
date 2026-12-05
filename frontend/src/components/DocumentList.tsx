import { useState } from 'react'
import { deleteDocument } from '../api/documents'
import type { DocumentSummary, ProcessingStatus } from '../types/api'

type Props = {
  documents: DocumentSummary[]
  openId: string | null
  onOpen: (document: DocumentSummary) => void
  onDeleted: (id: string) => void
}

const STATUS_LABELS: Record<ProcessingStatus, string> = {
  NOT_STARTED: 'Not processed',
  QUEUED: 'Waiting',
  PROCESSING: 'Processing',
  DONE: 'Ready',
  FAILED: 'Failed',
}

function isBusy(status: ProcessingStatus) {
  return status === 'QUEUED' || status === 'PROCESSING'
}

function DocumentList({ documents, openId, onOpen, onDeleted }: Props) {
  const [error, setError] = useState<string | null>(null)

  async function handleDelete(document: DocumentSummary) {
    // the browser's own yes/no dialog: deleting can't be undone
    if (!window.confirm(`Delete "${document.fileName}" and its knowledge graph?`)) return
    try {
      await deleteDocument(document.id)
      setError(null)
      onDeleted(document.id)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not delete the document.')
    }
  }

  return (
    <div className="rounded-lg border border-slate-200 bg-white p-4">
      <h2 className="mb-2 font-semibold text-slate-800">Your documents</h2>
      {documents.length === 0 && <p className="text-sm text-slate-500">No documents yet.</p>}
      <ul className="space-y-1">
        {documents.map((document) => (
          <li
            key={document.id}
            className={`flex items-center gap-2 rounded px-2 py-1.5 ${document.id === openId ? 'bg-blue-50' : ''}`}
          >
            <button
              type="button"
              onClick={() => onOpen(document)}
              className="min-w-0 flex-1 text-left"
              title={document.fileName}
            >
              <span className="block truncate text-sm font-medium text-slate-800">{document.fileName}</span>
              <span className="text-xs text-slate-500">
                {document.pageCount} pages · {STATUS_LABELS[document.status]}
              </span>
            </button>
            <button
              type="button"
              onClick={() => void handleDelete(document)}
              disabled={isBusy(document.status)}
              title={isBusy(document.status) ? 'Wait until processing is finished' : 'Delete'}
              className="rounded px-2 py-1 text-xs text-red-600 hover:bg-red-50 disabled:text-slate-300 disabled:hover:bg-transparent"
            >
              Delete
            </button>
          </li>
        ))}
      </ul>
      {error && <p className="mt-2 text-sm text-red-600">{error}</p>}
    </div>
  )
}

export default DocumentList
