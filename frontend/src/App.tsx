import { useCallback, useState } from 'react'
import DocumentList from './components/DocumentList'
import DocumentView from './components/DocumentView'
import UploadForm from './components/UploadForm'
import { useDocuments } from './hooks/useDocuments'

type OpenDocument = { id: string; fileName: string }

function App() {
  const { documents, error, reload } = useDocuments()
  const [open, setOpen] = useState<OpenDocument | null>(null)

  // useCallback: DocumentView uses this in a useEffect, so it must not be a new function on every render
  const handleStatusChange = useCallback(() => {
    void reload()
  }, [reload])

  function handleDeleted(id: string) {
    if (open?.id === id) setOpen(null)
    void reload()
  }

  return (
    <main className="min-h-screen bg-slate-50 p-6">
      <h1 className="mb-6 text-3xl font-bold text-slate-800">NeuralMap</h1>
      <div className="flex flex-col gap-6 lg:flex-row lg:items-start">
        <aside className="w-full shrink-0 space-y-4 lg:w-72">
          <UploadForm
            onUploaded={(uploaded) => {
              setOpen({ id: uploaded.id, fileName: uploaded.fileName })
              void reload()
            }}
          />
          <DocumentList
            documents={documents}
            openId={open?.id ?? null}
            onOpen={(document) => setOpen({ id: document.id, fileName: document.fileName })}
            onDeleted={handleDeleted}
          />
          {error && <p className="text-sm text-red-600">{error}</p>}
        </aside>
        <section className="min-w-0 flex-1">
          {open ? (
            <DocumentView
              key={open.id}
              documentId={open.id}
              fileName={open.fileName}
              onStatusChange={handleStatusChange}
            />
          ) : (
            <p className="text-slate-500">Upload a PDF or open a document from the list.</p>
          )}
        </section>
      </div>
    </main>
  )
}

export default App
