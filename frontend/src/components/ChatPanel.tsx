import { useEffect, useRef, useState, type FormEvent } from 'react'
import { askQuestion } from '../api/documents'
import type { Concept } from '../types/api'

type Props = {
  documentId: string
  concept: Concept | null // the selected concept, or null = question about the whole document
}

type Message =
  | { role: 'student'; text: string; about: string | null }
  | { role: 'ai'; text: string; supported: boolean; pages: number[] }

const SUGGESTIONS = [
  'Explain this concept in simpler terms.',
  'Give me an example.',
  'Why is this concept important?',
  'What should I understand before learning this?',
]

function ChatPanel({ documentId, concept }: Props) {
  const [messages, setMessages] = useState<Message[]>([])
  const [question, setQuestion] = useState('')
  const [asking, setAsking] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const endRef = useRef<HTMLDivElement>(null) // an invisible element at the end of the list, to scroll to

  // scroll to the newest message
  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
  }, [messages, asking])

  async function ask(text: string) {
    const trimmed = text.trim()
    if (!trimmed || asking) return
    setMessages((current) => [...current, { role: 'student', text: trimmed, about: concept?.name ?? null }])
    setQuestion('')
    setAsking(true)
    setError(null)
    try {
      const answer = await askQuestion(documentId, trimmed, concept?.id ?? null)
      setMessages((current) => [
        ...current,
        { role: 'ai', text: answer.answer, supported: answer.supported, pages: answer.pages },
      ])
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not get an answer.')
    } finally {
      setAsking(false)
    }
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    void ask(question)
  }

  return (
    <section className="rounded-lg border border-slate-200 bg-white p-4">
      <h3 className="font-semibold text-slate-800">Ask about this document</h3>
      <p className="text-sm text-slate-500">
        {concept ? (
          <>
            Questions are about <span className="font-medium text-slate-700">{concept.name}</span>. Click the empty
            background of the graph to ask about the whole document.
          </>
        ) : (
          'Questions are about the whole document. Click a concept to ask about it.'
        )}
      </p>

      {messages.length > 0 && (
        <ul className="mt-3 max-h-80 space-y-3 overflow-y-auto">
          {messages.map((message, index) =>
            message.role === 'student' ? (
              <li key={index} className="ml-auto max-w-[80%] rounded-lg bg-blue-600 px-3 py-2 text-sm text-white">
                {message.about && <span className="block text-xs text-blue-100">About {message.about}</span>}
                {message.text}
              </li>
            ) : (
              <li key={index} className="max-w-[80%] rounded-lg bg-slate-100 px-3 py-2 text-sm text-slate-800">
                <span className="block text-xs font-medium text-slate-500">AI answer</span>
                <p className="whitespace-pre-line">{message.text}</p>
                {message.supported ? (
                  <p className="mt-1 text-xs text-slate-500">
                    Based on the document, {message.pages.length === 1 ? 'page' : 'pages'} {message.pages.join(', ')}
                  </p>
                ) : (
                  <p className="mt-1 text-xs text-amber-700">Not found in the document: don't treat this as source content.</p>
                )}
              </li>
            ),
          )}
          {asking && (
            <li className="max-w-[80%] rounded-lg bg-slate-100 px-3 py-2 text-sm text-slate-500">
              Thinking… (on this computer an answer can take 1–2 minutes)
            </li>
          )}
          <div ref={endRef} />
        </ul>
      )}

      {concept && messages.length === 0 && (
        <div className="mt-3 flex flex-wrap gap-2">
          {SUGGESTIONS.map((suggestion) => (
            <button
              key={suggestion}
              type="button"
              onClick={() => void ask(suggestion)}
              disabled={asking}
              className="rounded-full border border-slate-300 px-3 py-1 text-xs text-slate-700 hover:bg-slate-100 disabled:text-slate-300"
            >
              {suggestion}
            </button>
          ))}
        </div>
      )}

      <form onSubmit={handleSubmit} className="mt-3 flex gap-2">
        <input
          value={question}
          onChange={(event) => setQuestion(event.target.value)}
          maxLength={500}
          placeholder={concept ? `Ask about ${concept.name}…` : 'Ask a question…'}
          className="min-w-0 flex-1 rounded border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
        />
        <button
          type="submit"
          disabled={!question.trim() || asking}
          className="rounded bg-blue-600 px-4 py-2 text-sm text-white disabled:bg-slate-300"
        >
          Ask
        </button>
      </form>
      {error && <p className="mt-2 text-sm text-red-600">{error}</p>}
    </section>
  )
}

export default ChatPanel
