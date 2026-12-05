import { CATEGORY_STYLES } from '../graph/categoryStyles'
import { RELATIONSHIP_LABELS } from '../graph/relationshipStyles'
import type { Selection } from '../graph/selection'
import type { Concept, KnowledgeGraph, Relationship } from '../types/api'

type Props = {
  graph: KnowledgeGraph
  selection: Selection
  onSelect: (selection: Selection) => void
}

function pages(start: number, end: number) {
  return start === end ? `page ${start}` : `pages ${start}–${end}`
}

// Text from the PDF and text written by the AI must never look the same (PRD: source attribution).
function Source({ evidence, startPage, endPage, missingText }: {
  evidence: string | null
  startPage: number
  endPage: number
  missingText: string
}) {
  if (evidence === null) {
    return (
      <p className="text-sm text-amber-700">
        {missingText} ({pages(startPage, endPage)})
      </p>
    )
  }
  return (
    <figure>
      <blockquote className="border-l-4 border-slate-300 pl-3 text-sm italic text-slate-700">“{evidence}”</blockquote>
      <figcaption className="mt-1 text-xs text-slate-500">Quote from the PDF, {pages(startPage, endPage)}</figcaption>
    </figure>
  )
}

function Heading({ children }: { children: string }) {
  return <h3 className="mb-1 mt-4 text-xs font-semibold uppercase tracking-wide text-slate-500">{children}</h3>
}

function ConceptLink({ concept, onSelect }: { concept: Concept | undefined; onSelect: Props['onSelect'] }) {
  if (!concept) return <span>?</span>
  return (
    <button
      type="button"
      onClick={() => onSelect({ kind: 'concept', id: concept.id })}
      className="font-medium text-blue-700 hover:underline"
    >
      {concept.name}
    </button>
  )
}

// One relationship as a sentence, e.g. "Stack is a Data Structure"; the concept names can be clicked.
function Sentence({ relationship, byId, onSelect }: {
  relationship: Relationship
  byId: Map<string, Concept>
  onSelect: Props['onSelect']
}) {
  return (
    <>
      <ConceptLink concept={byId.get(relationship.source)} onSelect={onSelect} />{' '}
      <button
        type="button"
        onClick={() => onSelect({ kind: 'relationship', id: relationship.id })}
        className="text-slate-600 hover:underline"
      >
        {RELATIONSHIP_LABELS[relationship.type]}
      </button>{' '}
      <ConceptLink concept={byId.get(relationship.target)} onSelect={onSelect} />
    </>
  )
}

function DetailsPanel({ graph, selection, onSelect }: Props) {
  const byId = new Map(graph.concepts.map((concept) => [concept.id, concept]))

  let content
  if (selection?.kind === 'concept') {
    const concept = byId.get(selection.id)
    if (!concept) return null
    const style = CATEGORY_STYLES[concept.category]
    const connections = graph.relationships.filter((r) => r.source === concept.id || r.target === concept.id)
    content = (
      <>
        <span
          className="inline-block rounded-full px-2 py-0.5 text-xs font-medium"
          style={{ background: style.light, color: style.accent }}
        >
          {style.label}
        </span>
        <h2 className="mt-1 text-lg font-semibold text-slate-800">{concept.name}</h2>

        <Heading>Summary (written by AI)</Heading>
        <p className="text-sm text-slate-700">{concept.definition}</p>

        <Heading>Source</Heading>
        <Source
          evidence={concept.evidence}
          startPage={concept.startPage}
          endPage={concept.endPage}
          missingText="No matching quote was found in the PDF. The concept comes from"
        />

        <Heading>{`Connections (${connections.length})`}</Heading>
        {connections.length === 0 && <p className="text-sm text-slate-500">No relationships found.</p>}
        <ul className="space-y-1 text-sm">
          {connections.map((r) => (
            <li key={r.id}>
              <Sentence relationship={r} byId={byId} onSelect={onSelect} />
            </li>
          ))}
        </ul>
      </>
    )
  } else if (selection?.kind === 'relationship') {
    const relationship = graph.relationships.find((r) => r.id === selection.id)
    if (!relationship) return null
    content = (
      <>
        <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Relationship</p>
        <p className="mt-1 text-base">
          <Sentence relationship={relationship} byId={byId} onSelect={onSelect} />
        </p>

        <Heading>Explanation (written by AI)</Heading>
        <p className="text-sm text-slate-700">{relationship.explanation}</p>

        <Heading>Source</Heading>
        <Source
          evidence={relationship.evidence}
          startPage={relationship.startPage}
          endPage={relationship.endPage}
          missingText="No matching quote was found, so this connection is only inferred by the AI. Text from"
        />
      </>
    )
  } else {
    return null
  }

  return (
    <aside className="relative h-[70vh] w-80 shrink-0 overflow-y-auto rounded-lg border border-slate-200 bg-white p-4">
      <button
        type="button"
        onClick={() => onSelect(null)}
        aria-label="Close details"
        className="absolute right-2 top-2 rounded px-2 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
      >
        ×
      </button>
      {content}
    </aside>
  )
}

export default DetailsPanel
