import type { RelationshipType } from '../types/api'

// Readable text on the line. Read as "source <label> target", e.g. "Stack is a Data structure".
export const RELATIONSHIP_LABELS: Record<RelationshipType, string> = {
  RELATED_TO: 'related to',
  DEPENDS_ON: 'depends on',
  IS_A: 'is a',
  PART_OF: 'part of',
  EXAMPLE_OF: 'example of',
  USED_BY: 'used by',
  PRODUCES: 'produces',
  IMPLEMENTS: 'implements',
}

// RELATED_TO has no direction, so it gets no arrow.
export function isDirected(type: RelationshipType): boolean {
  return type !== 'RELATED_TO'
}
