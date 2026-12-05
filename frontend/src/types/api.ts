export type UploadResponse = {
  id: string
  fileName: string
  sizeBytes: number
  pageCount: number
  duplicate: boolean // true = this file was uploaded before; this is the existing document
}

export type ProcessingStatus = 'NOT_STARTED' | 'QUEUED' | 'PROCESSING' | 'DONE' | 'FAILED'

export type ProcessingState = {
  status: ProcessingStatus
  chunksDone: number
  chunksTotal: number
  error: string | null
}

export type ErrorResponse = {
  status: number
  error: string
  message: string
}

export type ConceptCategory =
  | 'DEFINITION' | 'THEORY' | 'ALGORITHM' | 'MATHEMATICAL_CONCEPT' | 'DATA_STRUCTURE'
  | 'TECHNOLOGY' | 'PRINCIPLE' | 'EXAMPLE' | 'METHOD' | 'OTHER'

export type Concept = {
  id: string
  name: string
  definition: string
  category: ConceptCategory
  evidence: string | null   // null = the AI's quote was not found in the PDF
  startPage: number
  endPage: number
}

export type RelationshipType =
  | 'RELATED_TO' | 'DEPENDS_ON' | 'IS_A' | 'PART_OF'
  | 'EXAMPLE_OF' | 'USED_BY' | 'PRODUCES' | 'IMPLEMENTS'

export type Relationship = {
  id: string
  source: string // concept id
  target: string // concept id
  type: RelationshipType
  explanation: string // written by the AI, not a quote
  evidence: string | null // null = only inferred by the AI, the quote was not found in the PDF
  startPage: number
  endPage: number
}

export type KnowledgeGraph = {
  concepts: Concept[]
  relationships: Relationship[]
}

export type DocumentSummary = {
  id: string
  fileName: string
  sizeBytes: number
  pageCount: number
  status: ProcessingStatus
}

export type ChatAnswer = {
  answer: string // written by the AI, never a quote
  supported: boolean // false = the document does not cover the question
  pages: number[] // pages the answer is based on (only pages that were really sent to the AI)
}
