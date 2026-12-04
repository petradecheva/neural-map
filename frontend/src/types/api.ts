export type UploadResponse = {
  id: string
  fileName: string
  sizeBytes: number
  pageCount: number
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