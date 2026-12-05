import { useEffect } from 'react'
import { useGraph } from '../hooks/useGraph'
import { useProcessingStatus } from '../hooks/useProcessingStatus'
import type { ProcessingStatus } from '../types/api'
import ConceptGraph from './ConceptGraph'
import ProcessingProgress from './ProcessingProgress'

type Props = {
  documentId: string
  fileName: string
  onStatusChange: (status: ProcessingStatus) => void
}

// Everything about one opened document: progress while it is processed, then the graph.
// App gives it key={documentId}, so opening another document starts with fresh state.
function DocumentView({ documentId, fileName, onStatusChange }: Props) {
  const { state, error } = useProcessingStatus(documentId)
  const { graph, error: graphError } = useGraph(documentId, state?.status)
  const status = state?.status

  // tell App, so it can refresh the document list (e.g. "Processing" -> "Ready")
  useEffect(() => {
    if (status) onStatusChange(status)
  }, [status, onStatusChange])

  return (
    <div className="space-y-4">
      {status !== 'DONE' && <ProcessingProgress fileName={fileName} state={state} error={error} />}
      {graphError && <p className="text-red-600">{graphError}</p>}
      {graph?.concepts.length === 0 && <p className="text-slate-600">No concepts were found in this document.</p>}
      {graph && graph.concepts.length > 0 && (
        <section>
          <h2 className="text-xl font-semibold text-slate-800">{fileName}</h2>
          <p className="mb-2 text-sm text-slate-600">
            {graph.concepts.length} concepts, {graph.relationships.length} relationships. Click a concept or a line
            for details. Dashed line = no supporting quote found in the PDF.
          </p>
          <ConceptGraph graph={graph} />
        </section>
      )}
    </div>
  )
}

export default DocumentView
