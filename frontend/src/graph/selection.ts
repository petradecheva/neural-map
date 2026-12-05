// What the user clicked in the graph: a concept (node), a relationship (line), or nothing.
export type Selection = { kind: 'concept'; id: string } | { kind: 'relationship'; id: string } | null
