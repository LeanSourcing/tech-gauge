import { useId, useState, type FormEvent, type Ref } from 'react'
import { PagedList } from '../../../shared/components/PagedList'
import { DIFFICULTY_LABELS, TYPE_LABELS } from '../../../shared/domain/questionMetadata'
import { useAsync } from '../../../shared/hooks/useAsync'
import styles from '../../../shared/styles/pages.module.css'
import { listQuestionCandidates } from '../api'
import type { InterviewTemplate, QuestionCandidate, QuestionCandidateQuery } from '../types'

interface QuestionPickerProps {
  template: InterviewTemplate
  /** Questions already in the edited list. */
  addedIds: ReadonlySet<number>
  /** The list has reached its limit. */
  full: boolean
  onAdd: (question: QuestionCandidate) => void
  /** Receives the focus after a question is removed from the list. */
  headingRef: Ref<HTMLHeadingElement>
}

/** The first competency without questions, where a question is most likely needed; otherwise the first one. */
function defaultCompetencyId(template: InterviewTemplate): string {
  const item = template.competencies.find((competency) => competency.questionCount === 0) ?? template.competencies[0]
  return String(item.competency.id)
}

/**
 * Active questions of one of the template's saved competencies, by default only those suitable for the template's
 * seniority level. The question bank filters by one competency at a time, so a competency is always chosen.
 */
export function QuestionPicker({ template, addedIds, full, onAdd, headingRef }: QuestionPickerProps) {
  const id = useId()
  return (
    <section aria-labelledby={`${id}-heading`}>
      <h2 id={`${id}-heading`} ref={headingRef} tabIndex={-1}>
        Add questions
      </h2>
      {template.competencies.length === 0 ? (
        <p className={styles.muted}>The template has no competencies yet. Add them on the competencies page first.</p>
      ) : (
        <Candidates template={template} addedIds={addedIds} full={full} onAdd={onAdd} />
      )}
    </section>
  )
}

/** The filters and the results; only for a template with competencies. */
function Candidates({ template, addedIds, full, onAdd }: Omit<QuestionPickerProps, 'headingRef'>) {
  const id = useId()
  const [competencyId, setCompetencyId] = useState(() => defaultCompetencyId(template))
  const [forLevel, setForLevel] = useState(true)
  const [searchInput, setSearchInput] = useState('')
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)

  const query: QuestionCandidateQuery = {
    competencyId: Number(competencyId),
    seniorityLevelId: forLevel ? template.seniorityLevel.id : undefined,
    search: search || undefined,
    page,
  }
  const candidates = useAsync((signal) => listQuestionCandidates(query, signal), JSON.stringify(query))

  function applySearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setSearch(searchInput.trim())
    setPage(0)
  }

  return (
    <>
      <p className={styles.muted}>
        Active questions of the template's saved competencies. Each question is added with its current version.
      </p>
      <form role="search" aria-label="Questions to add" className={styles.filters} onSubmit={applySearch}>
        <div className={styles.filter}>
          <label htmlFor={`${id}-competency`}>Competency</label>
          <select
            id={`${id}-competency`}
            value={competencyId}
            onChange={(event) => {
              setCompetencyId(event.target.value)
              setPage(0)
            }}
          >
            {template.competencies.map(({ competency, questionCount }) => (
              <option key={competency.id} value={competency.id}>
                {`${competency.name}${competency.active ? '' : ' (inactive)'}${questionCount === 0 ? ' – no questions yet' : ''}`}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor={`${id}-search`}>Title</label>
          <input id={`${id}-search`} type="search" value={searchInput} onChange={(event) => setSearchInput(event.target.value)} />
        </div>
        <label>
          <input
            type="checkbox"
            checked={forLevel}
            onChange={(event) => {
              setForLevel(event.target.checked)
              setPage(0)
            }}
          />{' '}
          Only questions for {template.seniorityLevel.name}
        </label>
        <button type="submit" className="secondary">
          Search
        </button>
      </form>
      {full && <p className={styles.muted}>The list is full. Remove a question to add another.</p>}
      <PagedList
        result={candidates}
        label="questions"
        filtered={search !== '' || forLevel}
        emptyMessage="This competency has no active questions."
        noMatchMessage="No active questions match. Try another title or all seniority levels."
        onPage={setPage}
      >
        {(result) => (
          <table>
            <caption className="visually-hidden">Active questions to add, sorted by title</caption>
            <thead>
              <tr>
                <th scope="col">Question</th>
                <th scope="col">Type</th>
                <th scope="col">Difficulty</th>
                <th scope="col">Estimated minutes</th>
                <th scope="col">Version</th>
                <th scope="col">
                  <span className="visually-hidden">Add</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {result.content.map((question) => {
                const added = addedIds.has(question.id)
                return (
                  <tr key={question.id}>
                    <th scope="row">{question.title}</th>
                    <td>{TYPE_LABELS[question.type]}</td>
                    <td>{DIFFICULTY_LABELS[question.difficulty]}</td>
                    <td>{question.estimatedDurationMinutes}</td>
                    <td>Version {question.currentVersionNumber}</td>
                    <td>
                      {/* aria-disabled keeps the focus on the button once the question is added */}
                      <button
                        type="button"
                        className="secondary"
                        aria-label={added ? `${question.title} added` : `Add ${question.title}`}
                        aria-disabled={added || full ? true : undefined}
                        onClick={() => {
                          if (!added && !full) {
                            onAdd(question)
                          }
                        }}
                      >
                        {added ? 'Added' : 'Add'}
                      </button>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        )}
      </PagedList>
    </>
  )
}
