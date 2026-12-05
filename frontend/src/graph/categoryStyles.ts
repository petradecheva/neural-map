import type { ConceptCategory } from '../types/api'

type CategoryStyle = {
  label: string // readable name shown on the card
  light: string // badge background
  accent: string // card border, badge text and minimap colour
}

export const CATEGORY_STYLES: Record<ConceptCategory, CategoryStyle> = {
  DEFINITION: { label: 'Definition', light: '#dbeafe', accent: '#2563eb' },
  THEORY: { label: 'Theory', light: '#ede9fe', accent: '#7c3aed' },
  ALGORITHM: { label: 'Algorithm', light: '#fee2e2', accent: '#dc2626' },
  MATHEMATICAL_CONCEPT: { label: 'Math concept', light: '#fef3c7', accent: '#d97706' },
  DATA_STRUCTURE: { label: 'Data structure', light: '#d1fae5', accent: '#059669' },
  TECHNOLOGY: { label: 'Technology', light: '#cffafe', accent: '#0891b2' },
  PRINCIPLE: { label: 'Principle', light: '#fce7f3', accent: '#db2777' },
  EXAMPLE: { label: 'Example', light: '#ecfccb', accent: '#65a30d' },
  METHOD: { label: 'Method', light: '#ffedd5', accent: '#ea580c' },
  OTHER: { label: 'Other', light: '#f1f5f9', accent: '#64748b' },
}
