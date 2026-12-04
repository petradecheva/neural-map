import { useEffect, useState } from 'react'

function App() {
  const [backend, setBackend] = useState<string>('checking...')

  useEffect(() => {
    fetch('/actuator/health')
      .then((res) => res.json())
      .then((data: { status: string }) => setBackend(data.status))
      .catch(() => setBackend('not reachable'))
  }, [])

  return (
    <main className="min-h-screen bg-slate-50 p-8">
      <h1 className="text-3xl font-bold text-slate-800">NeuralMap</h1>
      <p className="mt-2 text-slate-600">Backend: {backend}</p>
    </main>
  )
}

export default App