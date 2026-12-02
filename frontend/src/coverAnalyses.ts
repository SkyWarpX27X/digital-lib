import { api } from './api'

export type AnalysisStatus = 'SUCCESS' | 'FALLBACK'

export interface BookMetadataSuggestion {
  name?: string
  authors: string[]
  topic?: string
  publishingYear?: number
  language?: string
  resourceType?: string
  confidence?: number
  notes?: string
}

export interface CoverAnalysis {
  id: string
  fileName: string
  contentType: string
  status: AnalysisStatus
  suggestion: BookMetadataSuggestion
  processingMs: number
  createdAt: string
  createdBy: string
  createdByName: string
}

// Spring Data PagedModel
export interface Page<T> {
  content: T[]
  page: { size: number; number: number; totalElements: number; totalPages: number }
}

export function analyzeCover(file: File) {
  const body = new FormData()
  body.append('file', file)
  return api<CoverAnalysis>('/api/v1/cover-analyses', { method: 'POST', body })
}

export function getCoverAnalyses({ page, size, status }: { page: number; size: number; status?: AnalysisStatus }) {
  const params = new URLSearchParams({ page: String(page), size: String(size) })
  if (status) params.set('status', status)
  return api<Page<CoverAnalysis>>(`/api/v1/cover-analyses?${params}`)
}

export type SuggestionField = 'name' | 'authors' | 'topic' | 'publishingYear' | 'language' | 'resourceType'

/** Values for the form fields that are still empty; what the user already typed is never overwritten. */
export function fillEmpty(form: Record<SuggestionField, string>, suggestion: BookMetadataSuggestion) {
  const values: Record<SuggestionField, string> = {
    name: suggestion.name ?? '',
    authors: suggestion.authors.join(', '),
    topic: suggestion.topic ?? '',
    publishingYear: suggestion.publishingYear?.toString() ?? '',
    language: suggestion.language ?? '',
    resourceType: suggestion.resourceType ?? '',
  }
  const filled = (Object.keys(values) as SuggestionField[])
    .filter(field => form[field].trim() === '' && values[field] !== '')
  const patch = Object.fromEntries(filled.map(field => [field, values[field]])) as Partial<Record<SuggestionField, string>>
  return { patch, filled }
}
