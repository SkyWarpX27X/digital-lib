import { useEffect, useState } from 'react'
import Layout from '../components/Layout'
import { getCoverAnalyses, type AnalysisStatus, type CoverAnalysis, type Page } from '../coverAnalyses'
import { useTitle } from '../useTitle'

const PAGE_SIZE = 20

export default function CoverAnalysesPage() {
  useTitle('Аналізи обкладинок')
  const [status, setStatus] = useState<AnalysisStatus | ''>('')
  const [page, setPage] = useState(0)
  const [data, setData] = useState<Page<CoverAnalysis> | null>(null)

  useEffect(() => {
    getCoverAnalyses({ page, size: PAGE_SIZE, status: status || undefined }).then(setData)
  }, [page, status])

  const totalPages = data?.page.totalPages ?? 0

  return (
    <Layout>
      <div className="page-header">
        <div>
          <h1 className="page-title">Аналізи обкладинок</h1>
          {data && <p className="page-subtitle">Усього: {data.page.totalElements}</p>}
        </div>
      </div>

      <div className="filters">
        <select className="input filters__select" aria-label="Статус" value={status}
                onChange={e => { setStatus(e.target.value as AnalysisStatus | ''); setPage(0) }}>
          <option value="">Усі статуси</option>
          <option value="SUCCESS">Розпізнано</option>
          <option value="FALLBACK">Не розпізнано</option>
        </select>
      </div>

      <div className="card">
        <table className="table">
          <thead>
          <tr>
            <th>Час</th>
            <th>Файл</th>
            <th>Хто</th>
            <th>Статус</th>
            <th>Пропозиція</th>
            <th>Обробка</th>
          </tr>
          </thead>
          <tbody>
          {data?.content.map(analysis => (
            <tr key={analysis.id}>
              <td>{new Date(analysis.createdAt).toLocaleString('uk-UA')}</td>
              <td>{analysis.fileName}</td>
              <td>{analysis.createdByName}</td>
              <td>
                <span className={'badge ' + (analysis.status === 'SUCCESS' ? 'badge--primary' : 'badge--danger')}>
                  {analysis.status === 'SUCCESS' ? 'Розпізнано' : 'Не розпізнано'}
                </span>
              </td>
              <td>
                <div className="table__primary">{analysis.suggestion.name ?? '—'}</div>
                {analysis.suggestion.authors.length > 0 &&
                  <div className="field__hint">{analysis.suggestion.authors.join(', ')}</div>}
              </td>
              <td>{analysis.processingMs} мс</td>
            </tr>
          ))}
          {data && data.content.length === 0 && (
            <tr className="table__empty">
              <td colSpan={6}>Аналізів немає</td>
            </tr>
          )}
          </tbody>
        </table>
      </div>

      {totalPages > 1 && (
        <div className="filters">
          <button className="btn btn--secondary" type="button" disabled={page === 0} onClick={() => setPage(page - 1)}>
            ← Попередня
          </button>
          <span className="field__hint">Сторінка {page + 1} з {totalPages}</span>
          <button className="btn btn--secondary" type="button" disabled={page + 1 >= totalPages}
                  onClick={() => setPage(page + 1)}>
            Наступна →
          </button>
        </div>
      )}
    </Layout>
  )
}
