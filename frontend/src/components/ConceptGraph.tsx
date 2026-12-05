import { useMemo, useState } from 'react'
import {
  Background,
  Controls,
  MiniMap,
  ReactFlow,
  useNodesState,
  type NodeTypes,
  type ReactFlowInstance,
} from '@xyflow/react'
import '@xyflow/react/style.css'
import { CATEGORY_STYLES } from '../graph/categoryStyles'
import { layoutGraph } from '../graph/layout'
import type { Selection } from '../graph/selection'
import { toEdges, type RelationshipEdge } from '../graph/toEdges'
import { toNodes, type ConceptNode } from '../graph/toNodes'
import type { KnowledgeGraph } from '../types/api'
import ConceptCard from './ConceptCard'
import DetailsPanel from './DetailsPanel'

// Outside the component on purpose: a new object on every render makes React Flow redraw all nodes.
const nodeTypes: NodeTypes = { concept: ConceptCard }

type Props = {
  graph: KnowledgeGraph
  onConceptSelected: (conceptId: string | null) => void // e.g. so the chat knows which concept is meant
}

export default function ConceptGraph({ graph, onConceptSelected }: Props) {
  const [nodes, setNodes, onNodesChange] = useNodesState(toNodes(graph.concepts, layoutGraph(graph)))
  const [selection, setSelection] = useState<Selection>(null)
  // React Flow gives us its "instance" once it is ready; we use it to zoom to a concept.
  const [flow, setFlow] = useState<ReactFlowInstance<ConceptNode, RelationshipEdge> | null>(null)

  // useMemo: only rebuild the lines when the selection changes, not on every drag movement
  const edges = useMemo(() => toEdges(graph.relationships, selection), [graph.relationships, selection])

  // Selects in our state and marks the card as selected in React Flow (the ring around it).
  function select(next: Selection) {
    setSelection(next)
    onConceptSelected(next?.kind === 'concept' ? next.id : null)
    setNodes((current) =>
      current.map((node) => ({ ...node, selected: next?.kind === 'concept' && node.id === next.id })),
    )
  }

  // Clicking a concept name in the panel: select it and move the view there smoothly.
  function selectFromPanel(next: Selection) {
    select(next)
    if (next?.kind === 'concept') {
      void flow?.fitView({ nodes: [{ id: next.id }], duration: 500, maxZoom: 1.2 })
    }
  }

  return (
    <div className="flex gap-4">
      <div className="h-[70vh] min-w-0 flex-1 rounded-lg border border-slate-200 bg-white">
        <ReactFlow
          nodes={nodes}
          edges={edges}
          onNodesChange={onNodesChange}
          onNodeClick={(_, node) => select({ kind: 'concept', id: node.id })}
          onEdgeClick={(_, edge) => select({ kind: 'relationship', id: edge.id })}
          onPaneClick={() => select(null)}
          onInit={setFlow}
          nodeTypes={nodeTypes}
          forceColorMode="light"
          fitView
        >
          <Background />
          <Controls />
          <MiniMap
            nodeColor={(node: ConceptNode) => CATEGORY_STYLES[node.data.concept.category].accent}
            pannable
            zoomable
          />
        </ReactFlow>
      </div>
      <DetailsPanel graph={graph} selection={selection} onSelect={selectFromPanel} />
    </div>
  )
}
