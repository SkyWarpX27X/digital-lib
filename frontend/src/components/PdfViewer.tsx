import { useEffect, useRef, useState } from 'react'
import { getDocument, GlobalWorkerOptions, type PDFDocumentProxy } from 'pdfjs-dist'
import { api, tokenStore } from '../api'
import workerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?url'

GlobalWorkerOptions.workerSrc = workerUrl

const MIN_ZOOM = 50
const MAX_ZOOM = 300
const ZOOM_STEP = 25

interface Props {
  url: string
  // name of the downloaded file, without extension
  fileName?: string
  initialPage?: number
  // bookmark controls are shown only when onSaveBookmark is passed
  bookmarkPage?: number | null
  onSaveBookmark?: (page: number) => void
  onRemoveBookmark?: () => void
}

export default function PdfViewer({ url, fileName = 'book', initialPage = 1, bookmarkPage, onSaveBookmark, onRemoveBookmark }: Props) {
  const containerRef = useRef<HTMLDivElement>(null)
  const canvasRef = useRef<HTMLCanvasElement>(null)
  const [pdf, setPdf] = useState<PDFDocumentProxy | null>(null)
  const [error, setError] = useState(false)
  const [page, setPage] = useState(1)
  const [pageInput, setPageInput] = useState('1')
  const [zoom, setZoom] = useState(100)

  useEffect(() => {
    setPdf(null)
    setError(false)
    setPage(1)
    const token = tokenStore.get()
    const task = getDocument({ url, httpHeaders: token ? { Authorization: `Bearer ${token}` } : undefined })
    task.promise.then(doc => {
      setPdf(doc)
      setPage(Math.min(Math.max(1, Math.floor(initialPage) || 1), doc.numPages))
    }, () => setError(true))
    return () => { task.destroy() }
  }, [url, initialPage])

  useEffect(() => {
    if (!pdf || !canvasRef.current) return
    const canvas = canvasRef.current
    let cancelled = false
    let renderTask: ReturnType<Awaited<ReturnType<PDFDocumentProxy['getPage']>>['render']> | null = null

    pdf.getPage(page).then(pdfPage => {
      if (cancelled) return
      const viewport = pdfPage.getViewport({ scale: zoom / 100 })
      const ratio = window.devicePixelRatio || 1
      canvas.width = viewport.width * ratio
      canvas.height = viewport.height * ratio
      canvas.style.width = `${viewport.width}px`
      canvas.style.height = `${viewport.height}px`
      renderTask = pdfPage.render({
        canvasContext: canvas.getContext('2d')!,
        viewport,
        transform: ratio === 1 ? undefined : [ratio, 0, 0, ratio, 0, 0],
      })
      renderTask.promise.catch(() => {})
    }).catch(() => setError(true))
    return () => {
      cancelled = true
      renderTask?.cancel()
    }
  }, [pdf, page, zoom])

  useEffect(() => setPageInput(String(page)), [page])

  const total = pdf?.numPages ?? 0
  const goTo = (target: number) => {
    if (target >= 1 && target <= total) setPage(target)
    else setPageInput(String(page))
  }

  // a plain <a download> would go without the token and get 401 for copyrighted books
  const download = async () => {
    const link = document.createElement('a')
    link.href = URL.createObjectURL(await api<Blob>(url))
    link.download = `${fileName}.pdf`
    link.click()
    URL.revokeObjectURL(link.href)
  }

  if (error) return <div className="alert alert--error">Не вдалося завантажити файл книги.</div>

  return (
    <div className="card pdf" ref={containerRef}>
      <div className="pdf__toolbar">
        <div className="pdf__group">
          <button className="icon-btn" type="button" onClick={() => goTo(page - 1)} disabled={page <= 1}
                  aria-label="Попередня сторінка">‹</button>
          <input className="input pdf__page" value={pageInput} inputMode="numeric" aria-label="Сторінка"
                 onChange={e => setPageInput(e.target.value)}
                 onBlur={() => goTo(Number(pageInput))}
                 onKeyDown={e => { if (e.key === 'Enter') goTo(Number(pageInput)) }} />
          <span className="pdf__total">з {total || '…'}</span>
          <button className="icon-btn" type="button" onClick={() => goTo(page + 1)} disabled={page >= total}
                  aria-label="Наступна сторінка">›</button>
        </div>
        {onSaveBookmark && (
          <div className="pdf__group">
            <button className="btn btn--secondary" type="button" onClick={() => onSaveBookmark(page)} disabled={!pdf}>
              🔖 Зберегти закладку
            </button>
            {bookmarkPage != null && (
              <>
                <button className="btn btn--secondary" type="button" onClick={() => goTo(bookmarkPage)} disabled={!pdf}>
                  До закладки (стор. {bookmarkPage})
                </button>
                {onRemoveBookmark && (
                  <button className="btn btn--secondary" type="button" onClick={onRemoveBookmark}>
                    ✕ Видалити закладку
                  </button>
                )}
              </>
            )}
          </div>
        )}
        <div className="pdf__group">
          <button className="icon-btn" type="button" onClick={() => setZoom(Math.max(MIN_ZOOM, zoom - ZOOM_STEP))}
                  disabled={zoom <= MIN_ZOOM} aria-label="Зменшити">−</button>
          <span className="pdf__zoom">{zoom}%</span>
          <button className="icon-btn" type="button" onClick={() => setZoom(Math.min(MAX_ZOOM, zoom + ZOOM_STEP))}
                  disabled={zoom >= MAX_ZOOM} aria-label="Збільшити">+</button>
          <button className="icon-btn" type="button" onClick={() => containerRef.current?.requestFullscreen()}
                  aria-label="На весь екран">⛶</button>
          <button className="icon-btn" type="button" onClick={download} disabled={!pdf}
                  aria-label="Завантажити PDF" title="Завантажити PDF">⤓</button>
        </div>
      </div>
      <div className="pdf__stage">
        {pdf ? <canvas ref={canvasRef} className="pdf__canvas" /> : <span className="pdf__loading">Завантаження…</span>}
      </div>
    </div>
  )
}