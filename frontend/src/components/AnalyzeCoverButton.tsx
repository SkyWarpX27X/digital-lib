import { useState } from 'react'
import { ApiError } from '../api'
import { analyzeCover, type BookMetadataSuggestion, type CoverAnalysis } from '../coverAnalyses'

const LOW_CONFIDENCE = 0.6

interface Props {
  /** cover already chosen in the form; without it the button asks for a file */
  file?: File | null
  disabled?: boolean
  onSuggestion: (suggestion: BookMetadataSuggestion) => void
}

export default function AnalyzeCoverButton({ file, disabled, onSuggestion }: Props) {
  const [loading, setLoading] = useState(false)
  const [result, setResult] = useState<CoverAnalysis>()
  const [error, setError] = useState<string>()

  const analyze = async (image: File) => {
    setLoading(true)
    setError(undefined)
    setResult(undefined)
    try {
      const analysis = await analyzeCover(image)
      setResult(analysis)
      if (analysis.status === 'SUCCESS') onSuggestion(analysis.suggestion)
    } catch (e) {
      if (!(e instanceof ApiError)) throw e
      setError(e.status === 413 ? 'Файл завеликий' : e.detail)
    } finally {
      setLoading(false)
    }
  }

  const busy = loading || disabled
  const label = loading ? 'Розпізнаю…' : 'Розпізнати з обкладинки'
  const confidence = result?.suggestion.confidence

  return (
    <div className="field">
      {file ? (
        <button className="btn btn--secondary" type="button" disabled={busy} onClick={() => analyze(file)}>
          {label}
        </button>
      ) : (
        <label className="btn btn--secondary" aria-disabled={busy}>
          {label}
          <input type="file" accept="image/jpeg,image/png,image/webp" hidden disabled={busy}
                 onChange={e => {
                   const image = e.target.files?.[0]
                   e.target.value = '' // allow choosing the same file again
                   if (image) analyze(image)
                 }} />
        </label>
      )}
      <p className="field__hint">
        {file ? 'Буде розпізнано обрану обкладинку.' : 'Фото або скан обкладинки: JPEG, PNG чи WebP до 5 МБ.'}
        {' '}Заповнюються лише порожні поля — перевірте їх перед збереженням.
      </p>

      {error && <div className="alert alert--error" role="alert">{error}</div>}
      {result?.status === 'FALLBACK' && (
        <div className="alert alert--error" role="alert">Не вдалося розпізнати, заповніть поля вручну</div>
      )}
      {result?.status === 'SUCCESS' && (
        <div className={'alert ' + (confidence !== undefined && confidence < LOW_CONFIDENCE ? 'alert--error' : 'alert--info')}
             role="status">
          {confidence !== undefined && <>Упевненість: {Math.round(confidence * 100)}%. </>}
          {confidence !== undefined && confidence < LOW_CONFIDENCE && <strong>Низька впевненість — уважно перевірте заповнені поля. </strong>}
          {result.suggestion.notes}
        </div>
      )}
    </div>
  )
}
