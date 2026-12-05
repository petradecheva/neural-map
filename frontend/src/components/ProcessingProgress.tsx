import type { ProcessingState } from '../types/api'

type Props = {
  fileName: string
  state: ProcessingState | null
  error: string | null
}

const LABELS: Record<ProcessingState['status'], string> = {
  NOT_STARTED: 'Not processed',
  QUEUED: 'Waiting for its turn…',
  PROCESSING: 'Finding concepts and relationships…',
  DONE: 'Done',
  FAILED: 'Failed',
}

function ProcessingProgress({ fileName, state, error }: Props) {
  const percent = state && state.chunksTotal > 0
    ? Math.round((state.chunksDone / state.chunksTotal) * 100)
    : 0

  return (
    <div className="rounded-lg border border-slate-200 bg-white p-6">
      <p className="font-medium text-slate-800">{fileName}</p>
      <p className="mt-1 text-sm text-slate-600">{state ? LABELS[state.status] : 'Starting…'}</p>

      {state?.status === 'PROCESSING' && (
        <>
          <div className="mt-3 h-2 w-full rounded bg-slate-200">
            <div className="h-2 rounded bg-blue-600" style={{ width: `${percent}%` }} />
          </div>
          <p className="mt-1 text-xs text-slate-500">
            {state.chunksDone} of {state.chunksTotal} parts done
          </p>
        </>
      )}

      {state?.status === 'FAILED' && <p className="mt-2 text-sm text-red-600">{state.error}</p>}
      {error && <p className="mt-2 text-sm text-red-600">{error}</p>}
    </div>
  )
}

export default ProcessingProgress