import { useEffect, useState } from 'react'
import { getStatus } from '../api/documents'
import type { ProcessingState } from '../types/api'

const POLL_MS = 2000

// Asks the backend for the processing status every 2 seconds until it is DONE or FAILED.
export function useProcessingStatus(documentId: string | null) {
  const [state, setState] = useState<ProcessingState | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!documentId) return
    const id = documentId
    let stopped = false

    async function poll() {
      try {
        const next = await getStatus(id)
        if (stopped) return
        setState(next)
        setError(null)
        if (next.status === 'DONE' || next.status === 'FAILED') {
          stop()
        }
      } catch (e) {
        if (!stopped) setError(e instanceof Error ? e.message : 'Could not get the status.')
      }
    }

    function stop() {
      stopped = true
      window.clearInterval(timer)
    }

    const timer = window.setInterval(poll, POLL_MS)
    void poll() // ask once right away, don't wait 2 seconds for the first answer
    return stop // React calls this "cleanup" when the component disappears or documentId changes
  }, [documentId])

  return { state, error }
}
