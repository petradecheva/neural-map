import dagre from '@dagrejs/dagre'
import type { KnowledgeGraph } from '../types/api'

export type Position = { x: number; y: number }

// Size of a ConceptCard (w-52 = 208 px wide, about 80 px high)
const CARD_WIDTH = 208
const CARD_HEIGHT = 80
const GAP_X = 40
const GAP_Y = 90

/**
 * Places the concepts. Connected concepts are arranged in levels by dagre, with the more general or
 * basic concept above (the arrows point up to it: "Stack -> is a -> Data structure").
 * Concepts without any relationship go in a grid below, otherwise dagre would put them all in one long row.
 * Returns the top-left corner of each card, which is what React Flow expects.
 */
export function layoutGraph(graph: KnowledgeGraph): Map<string, Position> {
  const positions = new Map<string, Position>()
  const connected = new Set(graph.relationships.flatMap((r) => [r.source, r.target]))

  const g = new dagre.graphlib.Graph()
  g.setGraph({ rankdir: 'TB', nodesep: GAP_X, ranksep: GAP_Y })
  g.setDefaultEdgeLabel(() => ({}))
  for (const concept of graph.concepts) {
    if (connected.has(concept.id)) g.setNode(concept.id, { width: CARD_WIDTH, height: CARD_HEIGHT })
  }
  for (const r of graph.relationships) {
    g.setEdge(r.target, r.source) // target first = target is placed above the source
  }
  dagre.layout(g)

  let bottom = 0
  for (const id of g.nodes()) {
    const { x, y } = g.node(id) // dagre gives the centre of the card
    positions.set(id, { x: x - CARD_WIDTH / 2, y: y - CARD_HEIGHT / 2 })
    bottom = Math.max(bottom, y + CARD_HEIGHT / 2)
  }

  const loose = graph.concepts.filter((c) => !connected.has(c.id))
  const columns = Math.max(1, Math.ceil(Math.sqrt(loose.length)))
  const top = positions.size > 0 ? bottom + GAP_Y : 0
  loose.forEach((concept, index) => {
    positions.set(concept.id, {
      x: (index % columns) * (CARD_WIDTH + GAP_X),
      y: top + Math.floor(index / columns) * (CARD_HEIGHT + GAP_Y / 2),
    })
  })

  return positions
}
