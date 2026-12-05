import { useEffect, useState } from 'react'
import { getGraph } from '../api/documents'
import type { KnowledgeGraph, ProcessingStatus } from '../types/api'

// Loads the knowledge graph once, when processing is DONE.
export function useGraph(documentId: string | null, status: ProcessingStatus | undefined) {
  const [graph, setGraph] = useState<KnowledgeGraph | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!documentId || status !== 'DONE') return
    let cancelled = false

    getGraph(documentId)
      .then((result) => {
        if (!cancelled) setGraph(result)
      })
      .catch((e: unknown) => {
        if (!cancelled) setError(e instanceof Error ? e.message : 'Could not load the knowledge graph.')
      })

    return () => {
      cancelled = true
    }
  }, [documentId, status])

  return { graph, error }
}
