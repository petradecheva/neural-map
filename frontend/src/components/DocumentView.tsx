import { useEffect, useState } from 'react'
import { reprocessDocument } from '../api/documents'
import { useGraph } from '../hooks/useGraph'
import { useProcessingStatus } from '../hooks/useProcessingStatus'
import type { ProcessingStatus } from '../types/api'
import ChatPanel from './ChatPanel'
import ConceptGraph from './ConceptGraph'
import ProcessingProgress from './ProcessingProgress'

type Props = {
  documentId: string
  fileName: string
  onStatusChange: (status: ProcessingStatus) => void
  onReprocessed: () => void
}

// Everything about one opened document: progress while it is processed, then the graph.
// App gives it a key, so opening another document (or processing again) starts with fresh state.
function DocumentView({ documentId, fileName, onStatusChange, onReprocessed }: Props) {
  const { state, error } = useProcessingStatus(documentId)
  const { graph, error: graphError } = useGraph(documentId, state?.status)
  const [starting, setStarting] = useState(false)
  const [reprocessError, setReprocessError] = useState<string | null>(null)
  const [selectedConceptId, setSelectedConceptId] = useState<string | null>(null)
  const status = state?.status

  // tell App, so it can refresh the document list (e.g. "Processing" -> "Ready")
  useEffect(() => {
    if (status) onStatusChange(status)
  }, [status, onStatusChange])

  const selectedConcept = graph?.concepts.find((concept) => concept.id === selectedConceptId) ?? null

  const canReprocess = status === 'DONE' || status === 'FAILED' || status === 'NOT_STARTED'
  // suggest it strongly when the document has no usable graph (failed, never processed, or no relationships)
  const suggested = status === 'FAILED' || status === 'NOT_STARTED' || graph?.relationships.length === 0

  async function handleProcessAgain() {
    const hasGraph = graph !== null && graph.relationships.length > 0
    if (hasGraph && !window.confirm('Process this document again? It takes several minutes and replaces the current graph.')) {
      return
    }
    setStarting(true)
    setReprocessError(null)
    try {
      await reprocessDocument(documentId)
      onReprocessed() // App gives this view a new key: polling starts again from QUEUED
    } catch (e) {
      setReprocessError(e instanceof Error ? e.message : 'Could not start processing.')
      setStarting(false)
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="min-w-0 truncate text-xl font-semibold text-slate-800" title={fileName}>
          {fileName}
        </h2>
        {canReprocess && (
          <button
            type="button"
            onClick={() => void handleProcessAgain()}
            disabled={starting}
            className={
              suggested
                ? 'rounded bg-blue-600 px-3 py-1.5 text-sm text-white hover:bg-blue-700 disabled:bg-slate-300'
                : 'rounded border border-slate-300 px-3 py-1.5 text-sm text-slate-700 hover:bg-slate-100 disabled:text-slate-300'
            }
          >
            {starting ? 'Starting…' : 'Process again'}
          </button>
        )}
      </div>
      {reprocessError && <p className="text-sm text-red-600">{reprocessError}</p>}

      {status !== 'DONE' && <ProcessingProgress fileName={fileName} state={state} error={error} />}
      {graphError && <p className="text-red-600">{graphError}</p>}
      {graph?.concepts.length === 0 && <p className="text-slate-600">No concepts were found in this document.</p>}
      {graph && graph.concepts.length > 0 && (
        <section>
          <p className="mb-2 text-sm text-slate-600">
            {graph.concepts.length} concepts, {graph.relationships.length} relationships. Click a concept or a line
            for details. Dashed line = no supporting quote found in the PDF.
            {graph.relationships.length === 0 && ' This document was processed before relationships existed: use "Process again" to find them.'}
          </p>
          <ConceptGraph graph={graph} onConceptSelected={setSelectedConceptId} />
        </section>
      )}
      {graph && graph.concepts.length > 0 && <ChatPanel documentId={documentId} concept={selectedConcept} />}
    </div>
  )
}

export default DocumentView
