import { useCallback, useEffect, useState } from 'react'
import DocumentList from './components/DocumentList'
import DocumentView from './components/DocumentView'
import UploadForm from './components/UploadForm'
import { useDocuments } from './hooks/useDocuments'

type OpenDocument = { id: string; fileName: string }

// The browser remembers the open document under this name, so a page reload shows it again.
const STORAGE_KEY = 'neuralmap.openDocument'

function loadRemembered(): OpenDocument | null {
  try {
    const value: unknown = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? 'null')
    // check the shape: localStorage can contain anything (old versions, manual edits)
    if (value && typeof value === 'object' && 'id' in value && 'fileName' in value
        && typeof value.id === 'string' && typeof value.fileName === 'string') {
      return { id: value.id, fileName: value.fileName }
    }
  } catch {
    // broken value: ignore it
  }
  return null
}

function App() {
  const { documents, loaded, error, reload } = useDocuments()
  // a function as starting value: React calls it only once, at the first render
  const [open, setOpen] = useState<OpenDocument | null>(loadRemembered)
  const [run, setRun] = useState(0) // increased by "Process again" to restart the DocumentView
  const [notice, setNotice] = useState<string | null>(null)

  // keep the browser's memory in sync with the open document
  useEffect(() => {
    if (open) localStorage.setItem(STORAGE_KEY, JSON.stringify(open))
    else localStorage.removeItem(STORAGE_KEY)
  }, [open])

  // a remembered document that was deleted in the meantime is not shown
  const current = open && loaded && !documents.some((d) => d.id === open.id) ? null : open

  // useCallback: DocumentView uses these in effects, so they must not be new functions on every render
  const handleStatusChange = useCallback(() => {
    void reload()
  }, [reload])

  const handleReprocessed = useCallback(() => {
    setRun((value) => value + 1)
    void reload()
  }, [reload])

  function openDocument(document: OpenDocument) {
    setOpen(document)
    setNotice(null)
  }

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
              openDocument({ id: uploaded.id, fileName: uploaded.fileName })
              if (uploaded.duplicate) setNotice('You already uploaded this file, so the saved document is shown.')
              void reload()
            }}
          />
          <DocumentList
            documents={documents}
            openId={current?.id ?? null}
            onOpen={(document) => openDocument({ id: document.id, fileName: document.fileName })}
            onDeleted={handleDeleted}
          />
          {error && <p className="text-sm text-red-600">{error}</p>}
        </aside>
        <section className="min-w-0 flex-1 space-y-4">
          {notice && (
            <p className="rounded border border-blue-200 bg-blue-50 px-3 py-2 text-sm text-blue-800">{notice}</p>
          )}
          {current ? (
            <DocumentView
              key={`${current.id}-${run}`}
              documentId={current.id}
              fileName={current.fileName}
              onStatusChange={handleStatusChange}
              onReprocessed={handleReprocessed}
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
