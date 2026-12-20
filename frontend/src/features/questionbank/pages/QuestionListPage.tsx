import { Link } from 'react-router'
import { PagedList } from '../../../shared/components/PagedList'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { useAsync } from '../../../shared/hooks/useAsync'
import { isId } from '../../../shared/hooks/useIdParam'
import { useListParams } from '../../../shared/hooks/useListParams'
import styles from '../../../shared/styles/pages.module.css'
import { listCompetencyOptions, listQuestions, listSeniorityLevelOptions } from '../api'
import {
  DIFFICULTIES,
  DIFFICULTY_LABELS,
  QUESTION_STATUSES,
  QUESTION_TYPES,
  STATUS_LABELS,
  STATUS_TONES,
  TAG_MAX_LENGTH,
  TYPE_LABELS,
  type QuestionDifficulty,
  type QuestionStatus,
  type QuestionType,
} from '../types'

const FILTERS = {
  competencyId: isId,
  seniorityLevelId: isId,
  type: QUESTION_TYPES,
  difficulty: DIFFICULTIES,
  status: QUESTION_STATUSES,
  tag: (value: string) => value.length <= TAG_MAX_LENGTH,
} as const

const INACTIVE = ' (inactive)'

/** Technical administrators only. Filters, search and page are kept in the address; the list has no content. */
export function QuestionListPage() {
  const list = useListParams(FILTERS, ['tag'])
  const competencies = useAsync((signal) => listCompetencyOptions(undefined, signal), 'all-competencies')
  const levels = useAsync((signal) => listSeniorityLevelOptions(undefined, signal), 'all-levels')
  const { competencyId, seniorityLevelId, type, difficulty, status, tag } = list.filters
  const query = {
    search: list.search || undefined,
    competencyId: competencyId ?? undefined,
    seniorityLevelId: seniorityLevelId ?? undefined,
    type: (type as QuestionType | null) ?? undefined,
    difficulty: (difficulty as QuestionDifficulty | null) ?? undefined,
    status: (status as QuestionStatus | null) ?? undefined,
    tag: tag ?? undefined,
    page: list.page,
  }
  const questions = useAsync((signal) => listQuestions(query, signal), JSON.stringify(query))
  const truncated = competencies.data?.truncated || levels.data?.truncated

  return (
    <>
      <div className={styles.heading}>
        <h1 tabIndex={-1}>Question bank</h1>
        <Link to="new" className="secondary">
          New question
        </Link>
      </div>
      <form role="search" aria-label="Questions" className={styles.filters} onSubmit={list.submitSearch}>
        <div className={styles.filter}>
          <label htmlFor="question-search">Search titles</label>
          <input
            id="question-search"
            type="search"
            value={list.searchInput}
            onChange={(event) => list.setSearchInput(event.target.value)}
          />
        </div>
        <div className={styles.filter}>
          <label htmlFor="question-tag">Tag</label>
          <input
            id="question-tag"
            type="search"
            maxLength={TAG_MAX_LENGTH}
            value={list.textInput('tag')}
            onChange={(event) => list.setTextInput('tag', event.target.value)}
          />
        </div>
        <button type="submit">Search</button>
        <div className={styles.filter}>
          <label htmlFor="question-competency">Competency</label>
          <select
            id="question-competency"
            value={competencyId ?? ''}
            onChange={(event) => list.filter('competencyId', event.target.value)}
          >
            <option value="">All</option>
            {competencyId && !competencies.data?.items.some((item) => String(item.id) === competencyId) && (
              <option value={competencyId}>{competencies.data ? 'Unknown competency' : 'Loading…'}</option>
            )}
            {competencies.data?.items.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name}
                {!item.active && INACTIVE}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="question-level">Seniority level</label>
          <select
            id="question-level"
            value={seniorityLevelId ?? ''}
            onChange={(event) => list.filter('seniorityLevelId', event.target.value)}
          >
            <option value="">All</option>
            {seniorityLevelId && !levels.data?.items.some((item) => String(item.id) === seniorityLevelId) && (
              <option value={seniorityLevelId}>{levels.data ? 'Unknown level' : 'Loading…'}</option>
            )}
            {levels.data?.items.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name}
                {!item.active && INACTIVE}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="question-type">Type</label>
          <select id="question-type" value={type ?? ''} onChange={(event) => list.filter('type', event.target.value)}>
            <option value="">All</option>
            {QUESTION_TYPES.map((value) => (
              <option key={value} value={value}>
                {TYPE_LABELS[value]}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="question-difficulty">Difficulty</label>
          <select id="question-difficulty" value={difficulty ?? ''} onChange={(event) => list.filter('difficulty', event.target.value)}>
            <option value="">All</option>
            {DIFFICULTIES.map((value) => (
              <option key={value} value={value}>
                {DIFFICULTY_LABELS[value]}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="question-status">Status</label>
          <select id="question-status" value={status ?? ''} onChange={(event) => list.filter('status', event.target.value)}>
            <option value="">All</option>
            {QUESTION_STATUSES.map((value) => (
              <option key={value} value={value}>
                {STATUS_LABELS[value]}
              </option>
            ))}
          </select>
        </div>
      </form>
      {truncated && <p className={styles.muted}>Only the first 100 competencies and seniority levels are listed in the filters.</p>}
      <PagedList
        result={questions}
        label="questions"
        filtered={list.filtered}
        emptyMessage="There are no questions yet."
        noMatchMessage="No questions match the search."
        onPage={list.goToPage}
      >
        {(page) => (
          <table aria-busy={questions.status === 'loading'}>
            <caption className="visually-hidden">Questions, {page.totalElements} in total</caption>
            <thead>
              <tr>
                <th scope="col">Title</th>
                <th scope="col">Competency</th>
                <th scope="col">Type</th>
                <th scope="col">Difficulty</th>
                <th scope="col">Seniority levels</th>
                <th scope="col">Tags</th>
                <th scope="col">Status</th>
                <th scope="col">Version</th>
              </tr>
            </thead>
            <tbody>
              {page.content.map((question) => (
                <tr key={question.id}>
                  <th scope="row">
                    <Link to={String(question.id)}>{question.title}</Link>
                  </th>
                  <td>
                    {question.competency.name}
                    {!question.competency.active && <span className={styles.muted}>{INACTIVE}</span>}
                  </td>
                  <td>{TYPE_LABELS[question.type]}</td>
                  <td>{DIFFICULTY_LABELS[question.difficulty]}</td>
                  <td>
                    {question.seniorityLevels.map((level, index) => (
                      <span key={level.id}>
                        {index > 0 && ', '}
                        {level.name}
                        {!level.active && <span className={styles.muted}>{INACTIVE}</span>}
                      </span>
                    ))}
                  </td>
                  <td>{question.tags.join(', ')}</td>
                  <td>
                    <StatusBadge tone={STATUS_TONES[question.status]}>{STATUS_LABELS[question.status]}</StatusBadge>
                  </td>
                  <td>{question.currentVersionNumber}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </PagedList>
    </>
  )
}
