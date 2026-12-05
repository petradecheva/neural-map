import { Handle, Position, type NodeProps } from '@xyflow/react'
import { CATEGORY_STYLES } from '../graph/categoryStyles'
import type { ConceptNode } from '../graph/toNodes'

const FADE_STEP_MS = 60

// How one concept looks in the graph.
export default function ConceptCard({ data, selected }: NodeProps<ConceptNode>) {
  const { concept, index } = data
  const style = CATEGORY_STYLES[concept.category]

  return (
    <div
      title={concept.definition}
      className={`w-52 rounded-xl border-l-4 bg-white px-3 py-2 shadow-sm transition duration-200 hover:-translate-y-0.5 hover:shadow-lg motion-safe:animate-fade-in ${
        selected ? 'ring-2 ring-slate-400' : ''
      }`}
      style={{ borderLeftColor: style.accent, animationDelay: `${index * FADE_STEP_MS}ms` }}
    >
      {/* Invisible connection points for the lines. Arrows leave from the top and arrive at the bottom,
          because the more general concept is placed above (see layout.ts). */}
      <Handle type="source" position={Position.Top} className="opacity-0" />

      <span
        className="inline-block rounded-full px-2 py-0.5 text-xs font-medium"
        style={{ background: style.light, color: style.accent }}
      >
        {style.label}
      </span>
      <p className="mt-1 text-sm font-semibold leading-snug text-slate-800">{concept.name}</p>

      <Handle type="target" position={Position.Bottom} className="opacity-0" />
    </div>
  )
}
