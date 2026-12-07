export interface JobStarted {
  executionId: number
}

export interface ImportStatus {
  status: string
  readCount: number
  writeCount: number
  duplicateCount: number
  skipCount: number
}

export interface ImportError {
  lineNumber: number
  rawLine: string
  reason: string
}

export interface ExportStatus {
  status: string
  writeCount: number
}

export const POLL_INTERVAL_MS = 2000

export function isRunning(status: string) {
  return status === 'STARTING' || status === 'STARTED' || status === 'STOPPING'
}

const STATUS_LABELS: Record<string, string> = {
  STARTING: 'Запускається',
  STARTED: 'Виконується',
  COMPLETED: 'Завершено',
  FAILED: 'Помилка',
  STOPPING: 'Зупиняється',
  STOPPED: 'Зупинено',
}

export function statusLabel(status: string) {
  return STATUS_LABELS[status] ?? status
}

export function statusBadge(status: string) {
  if (status === 'COMPLETED') return 'badge badge--primary'
  if (status === 'FAILED' || status === 'STOPPED') return 'badge badge--danger'
  return 'badge badge--muted'
}
