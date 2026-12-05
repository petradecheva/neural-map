import type { Node } from '@xyflow/react'
import type { Concept } from '../types/api'
import type { Position } from './layout'

// index = position in the list, used to make the cards fade in one after another
export type ConceptNodeData = { concept: Concept; index: number }
export type ConceptNode = Node<ConceptNodeData, 'concept'>

export function toNodes(concepts: Concept[], positions: Map<string, Position>): ConceptNode[] {
  return concepts.map((concept, index) => ({
    id: concept.id,
    type: 'concept', // drawn by ConceptCard (see nodeTypes in ConceptGraph)
    position: positions.get(concept.id) ?? { x: 0, y: 0 },
    data: { concept, index },
  }))
}
