import { useCallback, useEffect, useState } from 'react'
import { listDocuments } from '../api/documents'
import type { DocumentSummary } from '../types/api'

// Loads the document list once at the start. reload() asks again, e.g. after an upload or a delete.
export function useDocuments() {
  const [documents, setDocuments] = useState<DocumentSummary[]>([])
  const [error, setError] = useState<string | null>(null)
  const [loaded, setLoaded] = useState(false) // false until the first list has arrived

  function show(result: DocumentSummary[]) {
    setDocuments(result)
    setError(null)
    setLoaded(true)
  }

  function showError(e: unknown) {
    setError(e instanceof Error ? e.message : 'Could not load the documents.')
  }

  useEffect(() => {
    let cancelled = false
    listDocuments()
      .then((result) => {
        if (!cancelled) show(result)
      })
      .catch((e: unknown) => {
        if (!cancelled) showError(e)
      })
    return () => {
      cancelled = true
    }
  }, [])

  // useCallback: the same function on every render, so App can pass it on without causing extra effects
  const reload = useCallback(async () => {
    try {
      show(await listDocuments())
    } catch (e) {
      showError(e)
    }
  }, [])

  return { documents, loaded, error, reload }
}
