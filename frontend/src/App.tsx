import { useState } from 'react'
import ProcessingProgress from './components/ProcessingProgress'
import UploadForm from './components/UploadForm'
import { useProcessingStatus } from './hooks/useProcessingStatus'
import type { UploadResponse } from './types/api'

function App() {
  const [uploaded, setUploaded] = useState<UploadResponse | null>(null)
  const { state, error } = useProcessingStatus(uploaded?.id ?? null)

  return (
    <main className="min-h-screen bg-slate-50 p-8">
      <div className="mx-auto max-w-xl space-y-6">
        <h1 className="text-3xl font-bold text-slate-800">NeuralMap</h1>
        {uploaded === null ? (
          <UploadForm onUploaded={setUploaded} />
        ) : (
          <ProcessingProgress fileName={uploaded.fileName} state={state} error={error} />
        )}
      </div>
    </main>
  )
}
export default App