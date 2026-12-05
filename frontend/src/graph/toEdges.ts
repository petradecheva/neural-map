import { MarkerType, type Edge } from '@xyflow/react'
import type { Relationship } from '../types/api'
import { isDirected, RELATIONSHIP_LABELS } from './relationshipStyles'
import type { Selection } from './selection'

export type RelationshipEdge = Edge<{ relationship: Relationship }>

const COLOR = '#94a3b8' // slate-400
const HIGHLIGHT = '#334155' // slate-700

/**
 * One line per relationship. The selected line, or the lines of the selected concept, are darker and animated.
 * A dashed line means the AI's quote was not found in the PDF: the relationship is only inferred.
 */
export function toEdges(relationships: Relationship[], selection: Selection): RelationshipEdge[] {
  return relationships.map((relationship) => {
    const highlighted =
      selection?.kind === 'relationship'
        ? relationship.id === selection.id
        : selection?.kind === 'concept' && (relationship.source === selection.id || relationship.target === selection.id)
    const color = highlighted ? HIGHLIGHT : COLOR
    return {
      id: relationship.id,
      source: relationship.source,
      target: relationship.target,
      label: RELATIONSHIP_LABELS[relationship.type],
      data: { relationship },
      animated: highlighted,
      markerEnd: isDirected(relationship.type) ? { type: MarkerType.ArrowClosed, color } : undefined,
      style: {
        stroke: color,
        strokeWidth: highlighted ? 2 : 1.5,
        strokeDasharray: relationship.evidence === null ? '6 4' : undefined,
      },
      labelStyle: { fontSize: 11, fill: '#475569' },
      zIndex: highlighted ? 1 : 0,
    }
  })
}
