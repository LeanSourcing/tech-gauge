import { render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, test } from 'vitest'
import { jsonResponse, problemResponse } from '../../../test/fetchStub'
import { renderApp } from '../../../test/renderApp'
import { backend, CANCELLED, COMPLETED, DRAFT, IN_PROGRESS, SCHEDULED } from '../../interview/pages/interviewTestBackend'
import { formatScore, type EvaluationResults, type SubmittedEvaluation } from '../types'
import { EvaluationResults as ResultsSection } from './EvaluationResults'

const JAVA = 193
const SPRING = 196
const DATABASE = 197
const BERG = { id: 41, firstName: 'Jonas', lastName: 'Berg' }
const MARIN = { id: 43, firstName: 'Sofia', lastName: 'Marin' }
const NAIR = { id: 42, firstName: 'Priya', lastName: 'Nair' }

function evaluation(id: number, interviewer: typeof BERG, overrides: Partial<SubmittedEvaluation>): SubmittedEvaluation {
  return {
    id,
    interviewer,
    recommendation: 'YES',
    generalFeedback: 'Feedback.',
    strengths: null,
    weaknesses: null,
    scores: [],
    questions: [],
    overallScore: 3,
    submittedAt: '2026-12-18T12:30:00Z',
    ...overrides,
  }
}

/**
 * The seeded completed interview (changeset 016) as the backend scores it: Berg 3, 2, 4 (NO, 2.90) and Marin 5, 3, 4
 * (YES, 4.05); weights 40, 35, 25; Java and Spring mandatory with a minimum of 3.
 */
function seeded(interviewId: number): EvaluationResults {
  return {
    interviewId,
    complete: true,
    interviewers: [
      { ...BERG, progress: 'SUBMITTED', submittedAt: '2026-12-19T09:30:00Z' },
      { ...MARIN, progress: 'SUBMITTED', submittedAt: '2026-12-18T12:30:00Z' },
    ],
    evaluations: [
      evaluation(11, BERG, {
        recommendation: 'NO',
        generalFeedback: 'Solid Java basics, but Spring knowledge is below the level needed.',
        weaknesses: 'Transactions and Spring Boot configuration.',
        scores: [
          { competencyId: JAVA, score: 3, evidence: 'Knew the basics of garbage collection.' },
          { competencyId: SPRING, score: 2, evidence: 'Could not explain transaction propagation.' },
          { competencyId: DATABASE, score: 4, evidence: 'Good indexing strategy.' },
        ],
        overallScore: 2.9,
        submittedAt: '2026-12-19T09:30:00Z',
      }),
      evaluation(10, MARIN, {
        generalFeedback: 'Strong Java background.',
        strengths: 'Clear explanations.',
        scores: [
          { competencyId: JAVA, score: 5, evidence: 'Explained G1 regions.' },
          { competencyId: SPRING, score: 3, evidence: 'Knew dependency injection well.' },
          { competencyId: DATABASE, score: 4, evidence: null },
        ],
        overallScore: 4.05,
      }),
    ],
    competencies: [
      { competencyId: JAVA, name: 'Java and JVM', weight: 40, mandatory: true, minimumScore: 3, scores: [{ interviewerId: 41, score: 3 }, { interviewerId: 43, score: 5 }], combinedScore: 4, interviewersDisagree: true, thresholdMet: true, interviewersBelowMinimum: [] },
      { competencyId: SPRING, name: 'Spring Framework', weight: 35, mandatory: true, minimumScore: 3, scores: [{ interviewerId: 41, score: 2 }, { interviewerId: 43, score: 3 }], combinedScore: 2.5, interviewersDisagree: false, thresholdMet: false, interviewersBelowMinimum: [41] },
      { competencyId: DATABASE, name: 'Database Design', weight: 25, mandatory: false, minimumScore: null, scores: [{ interviewerId: 41, score: 4 }, { interviewerId: 43, score: 4 }], combinedScore: 4, interviewersDisagree: false, thresholdMet: null, interviewersBelowMinimum: [] },
    ],
    overallScore: 3.48,
    mandatoryThresholdsMet: false,
  }
}

const PATH = /^\/api\/v1\/interviews\/(\d+)\/evaluations$/

/** The HR interview backend, with `answer` giving the results of an interview (404 when it gives none). */
function resultsBackend(answer: (interviewId: number) => EvaluationResults | Response | Promise<Response> | undefined) {
  return backend(['HR'], (request) => {
    const match = PATH.exec(request.path)
    if (!match) {
      return undefined
    }
    const found = answer(Number(match[1]))
    if (found instanceof Response || found instanceof Promise) {
      return found
    }
    return found ? jsonResponse(200, found) : problemResponse(404, `Interview ${match[1]} was not found.`)
  })
}

/** Results without any submission (S4). */
function nothingSubmitted(interviewId: number, interviewers: EvaluationResults['interviewers']): EvaluationResults {
  return { interviewId, complete: false, interviewers, evaluations: [], competencies: [], overallScore: null, mandatoryThresholdsMet: null }
}

async function evaluations() {
  await screen.findByRole('heading', { name: /^Interview with/ })
  return screen.getByRole('region', { name: 'Evaluations' })
}

function rowTexts(table: HTMLElement): string[][] {
  return within(table)
    .getAllByRole('row')
    .map((row) => [...row.children].map((cell) => cell.textContent ?? ''))
}

describe('HR evaluation results', () => {
  test.each([DRAFT, SCHEDULED])('waits for the interview to start, without asking the backend (%i)', async (id) => {
    const { allRequests } = resultsBackend(() => undefined)
    renderApp(`/interviews/${id}`)

    expect(await evaluations()).toHaveTextContent('Evaluations start once the interview is in progress.')
    expect(allRequests.filter((request) => request.path.endsWith('/evaluations'))).toHaveLength(0)
  })

  test('shows conflicting evaluations next to each other with the separate results', async () => {
    resultsBackend((id) => (id === COMPLETED ? seeded(id) : undefined))
    const { user } = renderApp(`/interviews/${COMPLETED}`)

    const region = await evaluations()
    const progress = await within(region).findByRole('list', { name: 'Progress of the interviewers' })
    expect(within(progress).getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      expect.stringMatching(/^Jonas Berg: Submitted/),
      expect.stringMatching(/^Sofia Marin: Submitted/),
    ])
    expect(progress.querySelector('time[datetime="2026-12-19T09:30:00Z"]')).not.toBeNull()
    expect(region).toHaveTextContent('Interviewer feedback is confidential')
    expect(region).not.toHaveTextContent('Provisional')

    // Separate results, neither a decision
    expect(within(region).getByText('Overall score').nextElementSibling).toHaveTextContent('3.48 of 5')
    expect(within(region).getByText('Mandatory thresholds').nextElementSibling).toHaveTextContent('Not met Spring Framework')
    expect(within(region).getByText('Recommendations').nextElementSibling).toHaveTextContent('Jonas Berg: NoSofia Marin: Yes')
    expect(region).not.toHaveTextContent('They inform the hiring decision; people make it.')

    // The individual scores next to the combined ones, all with two decimals (K8)
    expect(within(region).getByText('Scores by competency')).toHaveClass('visually-hidden')
    expect(rowTexts(within(region).getByRole('table', { name: 'Scores by competency' }))).toEqual([
      ['Competency', 'Weight', 'Minimum score', 'Jonas Berg', 'Sofia Marin', 'Combined', 'Threshold', 'Notes'],
      ['Java and JVM', '40%', '3 (mandatory)', '3.00', '5.00', '4.00', 'Met', 'Interviewers disagree'],
      ['Spring Framework', '35%', '3 (mandatory)', '2.00', '3.00', '2.50', 'Not met', 'Below minimum: Jonas Berg'],
      ['Database Design', '25%', 'Not mandatory', '4.00', '4.00', '4.00', '–', '–'],
    ])
    expect(region).toHaveTextContent('Scores: 1 insufficient knowledge · 2 below expected level · 3 meets expected level')

    // One tab per submitted evaluation, the first one selected and shown alone
    const tabs = within(within(region).getByRole('navigation', { name: 'Submitted evaluations of the interviewers' })).getAllByRole('link')
    expect(tabs.map((tab) => tab.textContent)).toEqual([
      '1 Jonas Berg: Recommendation: No · 2.90 of 5',
      '2 Sofia Marin: Recommendation: Yes · 4.05 of 5',
    ])
    expect(tabs.map((tab) => tab.getAttribute('aria-current'))).toEqual(['true', null])
    expect(within(region).getAllByRole('article').map((article) => article.getAttribute('aria-labelledby'))).toEqual(['evaluation-11'])
    expect(within(region).queryByRole('article', { name: 'Sofia Marin' })).not.toBeInTheDocument()

    // Every submitted evaluation in full
    const berg = within(region).getByRole('article', { name: 'Jonas Berg' })
    expect(berg).toHaveTextContent('Recommendation: No · Own overall score: 2.90 of 5')
    expect(rowTexts(within(berg).getByRole('table'))[2]).toEqual(['Spring Framework', '2.00', 'Could not explain transaction propagation.'])
    expect(within(berg).getByText('Weaknesses').nextElementSibling).toHaveTextContent('Transactions and Spring Boot configuration.')
    expect(within(berg).getByText('Strengths').nextElementSibling).toHaveTextContent('None')

    // Switching shows the other evaluation instead
    await user.click(tabs[1])
    expect(within(region).queryByRole('article', { name: 'Jonas Berg' })).not.toBeInTheDocument()
    expect(tabs.map((tab) => tab.getAttribute('aria-current'))).toEqual([null, 'true'])
    const marin = within(region).getByRole('article', { name: 'Sofia Marin' })
    expect(marin).toHaveTextContent('Recommendation: Yes · Own overall score: 4.05 of 5')
    expect(rowTexts(within(marin).getByRole('table'))[3]).toEqual(['Database Design', '4.00', 'None'])
  })

  test('selects the evaluation from the address, the first one when it names none of them', async () => {
    resultsBackend((id) => (id === COMPLETED ? seeded(id) : undefined))
    renderApp(`/interviews/${COMPLETED}?evaluation=10`)

    const region = await evaluations()
    expect(await within(region).findByRole('article', { name: 'Sofia Marin' })).toBeInTheDocument()
    expect(within(region).queryByRole('article', { name: 'Jonas Berg' })).not.toBeInTheDocument()
    expect(within(region).getByRole('link', { name: /^2 Sofia Marin/ })).toHaveAttribute('aria-current', 'true')
  })

  test('falls back to the first evaluation for an unknown one', async () => {
    resultsBackend((id) => (id === COMPLETED ? seeded(id) : undefined))
    renderApp(`/interviews/${COMPLETED}?evaluation=999`)

    const region = await evaluations()
    expect(await within(region).findByRole('article', { name: 'Jonas Berg' })).toBeInTheDocument()
  })

  test("shows each evaluation's question notes, marked questions only (EVA-10)", async () => {
    resultsBackend((id) => {
      const results = seeded(id)
      const [berg, marin] = results.evaluations
      return {
        ...results,
        evaluations: [
          {
            ...berg,
            questions: [
              { questionId: 241, score: 3, notAsked: false, note: 'Knew the generations, not the regions.' },
              { questionId: 251, score: null, notAsked: true, note: null },
            ],
          },
          { ...marin, questions: [{ questionId: 241, score: null, notAsked: false, note: null }] },
        ],
      }
    })
    const { user } = renderApp(`/interviews/${COMPLETED}`)

    const region = await evaluations()
    const berg = await within(region).findByRole('article', { name: 'Jonas Berg' })
    const notes = within(berg).getByRole('table', { name: 'Question scores of Jonas Berg' })
    expect(within(notes).getByText('Question scores of Jonas Berg')).toHaveClass('visually-hidden')
    // Numbered in the interview's order; titles from the interview's questions, never their content
    expect(rowTexts(notes)).toEqual([
      ['Question', 'Score', 'Note'],
      ['1. Garbage collection', '3 – Meets expected level', 'Knew the generations, not the regions.'],
      ['2. Design a URL shortener', 'Not asked', '–'],
    ])
    await user.click(within(region).getByRole('link', { name: /^2 Sofia Marin/ }))
    const marin = within(region).getByRole('article', { name: 'Sofia Marin' })
    expect(within(marin).queryByRole('table', { name: /^Question scores/ })).not.toBeInTheDocument()
    expect(marin).toHaveTextContent('No question scores.')
    // The results as the backend sent them
    expect(within(region).getByText('Overall score').nextElementSibling).toHaveTextContent('3.48 of 5')
    // The same numbers as the page's questions
    const questions = screen.getByRole('table', { name: 'Questions of the interview, in interview order' })
    expect(within(questions).getAllByRole('rowheader').map((cell) => cell.textContent)).toEqual(['1. Garbage collection', '2. Design a URL shortener'])
  })

  test('marks partial results as provisional and never shows a draft', async () => {
    resultsBackend((id) => ({
      interviewId: id,
      complete: false,
      interviewers: [
        { ...NAIR, progress: 'SUBMITTED', submittedAt: '2026-12-22T09:00:00Z' },
        { ...BERG, progress: 'IN_PROGRESS', submittedAt: null },
        { ...MARIN, progress: 'NOT_STARTED', submittedAt: null },
      ],
      evaluations: [evaluation(20, NAIR, { scores: [{ competencyId: JAVA, score: 4, evidence: null }], overallScore: 4 })],
      competencies: [
        { competencyId: JAVA, name: 'Java and JVM', weight: 100, mandatory: true, minimumScore: null, scores: [{ interviewerId: 42, score: 4 }], combinedScore: 4, interviewersDisagree: false, thresholdMet: null, interviewersBelowMinimum: [] },
      ],
      overallScore: 4,
      mandatoryThresholdsMet: true,
    }))
    renderApp(`/interviews/${IN_PROGRESS}`)

    const region = await evaluations()
    expect(await within(region).findByText(/^Provisional/)).toHaveTextContent(
      'Provisional: 1 of 3 interviewers have submitted. The results use the submitted evaluations only.',
    )
    const progress = within(region).getByRole('list', { name: 'Progress of the interviewers' })
    expect(within(progress).getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      expect.stringMatching(/^Priya Nair: Submitted/),
      'Jonas Berg: In progress',
      'Sofia Marin: Not started',
    ])
    // Only the submitted evaluation: no article, column or score for the draft or the interviewer not started
    expect(within(region).getAllByRole('article').map((article) => article.getAttribute('aria-labelledby'))).toEqual(['evaluation-20'])
    const table = within(region).getByRole('table', { name: 'Scores by competency' })
    expect(rowTexts(table)[0]).toEqual(['Competency', 'Weight', 'Minimum score', 'Priya Nair', 'Combined', 'Threshold', 'Notes'])
    expect(rowTexts(table)[1]).toEqual(['Java and JVM', '100%', 'Mandatory, no minimum', '4.00', '4.00', '–', '–'])
    expect(region).not.toHaveTextContent('Jonas Berg:N')
    // The backend counts it as met, but nothing was checked
    expect(within(region).getByText('Mandatory thresholds').nextElementSibling).toHaveTextContent(/^No minimum set$/)
  })

  test('keeps the evaluations of a cancelled interview; names who is below a minimum that is met', async () => {
    const met = seeded(CANCELLED)
    met.competencies[1] = { ...met.competencies[1], scores: [{ interviewerId: 41, score: 2 }, { interviewerId: 43, score: 4 }], combinedScore: 3, thresholdMet: true }
    met.mandatoryThresholdsMet = true
    resultsBackend((id) => (id === CANCELLED ? met : undefined))
    renderApp(`/interviews/${CANCELLED}`)

    const region = await evaluations()
    expect(await within(region).findByText('The interview was cancelled. The evaluations submitted before are kept.')).toBeInTheDocument()
    expect(rowTexts(within(region).getByRole('table', { name: 'Scores by competency' }))[2]).toEqual([
      'Spring Framework', '35%', '3 (mandatory)', '2.00', '4.00', '3.00', 'Met', 'Below minimum: Jonas Berg',
    ])
    expect(within(region).getByText('Mandatory thresholds').nextElementSibling).toHaveTextContent(/^Met$/)
  })

  test('says when no evaluation has been submitted, without results', async () => {
    resultsBackend((id) => nothingSubmitted(id, [{ ...NAIR, progress: 'IN_PROGRESS', submittedAt: null }]))
    renderApp(`/interviews/${IN_PROGRESS}`)

    const region = await evaluations()
    expect(await within(region).findByText('No evaluation has been submitted yet.')).toBeInTheDocument()
    expect(within(region).queryByRole('table')).not.toBeInTheDocument()
    expect(region).not.toHaveTextContent('Overall score')
  })

  test('says when the results cannot be loaded, keeps the details, and loads them again', async () => {
    let failing = true
    resultsBackend((id) => (failing ? problemResponse(500, 'Internal details') : seeded(id)))
    const { user } = renderApp(`/interviews/${COMPLETED}`)

    const region = await evaluations()
    expect(await within(region).findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.queryByText('Internal details')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Competencies' })).toBeInTheDocument()
    failing = false
    await user.click(within(region).getByRole('button', { name: /try again/i }))

    expect(await within(region).findByText('3.48 of 5')).toBeInTheDocument()
  })

  test('loads the results again after HR completes the interview', async () => {
    const { allRequests } = resultsBackend((id) => seeded(id))
    const { user } = renderApp(`/interviews/${IN_PROGRESS}`)

    await within(await evaluations()).findByText('3.48 of 5')
    await user.click(screen.getByRole('button', { name: 'Complete' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Complete the interview' }))

    expect(await screen.findByText('The interview is now completed.')).toBeInTheDocument()
    await waitFor(() => expect(allRequests.filter((request) => request.path.endsWith('/evaluations'))).toHaveLength(2))
  })

  test('says when no interviewer is assigned', async () => {
    resultsBackend((id) => nothingSubmitted(id, []))
    renderApp(`/interviews/${CANCELLED}`)

    const region = await evaluations()
    expect(await within(region).findByText('No interviewers are assigned.')).toBeInTheDocument()
    expect(within(region).getByText('No evaluation has been submitted yet.')).toBeInTheDocument()
    expect(within(region).queryByRole('list', { name: 'Progress of the interviewers' })).not.toBeInTheDocument()
  })

  test('shows a dash for results the backend could not calculate, such as an interview without competencies', async () => {
    resultsBackend((id) => ({
      ...nothingSubmitted(id, [{ ...NAIR, progress: 'SUBMITTED', submittedAt: '2026-12-22T09:00:00Z' }]),
      complete: true,
      evaluations: [evaluation(20, NAIR, {})],
    }))
    renderApp(`/interviews/${IN_PROGRESS}`)

    const region = await evaluations()
    expect((await within(region).findByText('Overall score')).nextElementSibling).toHaveTextContent(/^–$/)
    expect(within(region).getByText('Mandatory thresholds').nextElementSibling).toHaveTextContent(/^–$/)
    expect(rowTexts(within(region).getByRole('table', { name: 'Scores by competency' }))).toHaveLength(1)
  })

  test('says when the interview no longer exists', async () => {
    resultsBackend(() => undefined)
    renderApp(`/interviews/${COMPLETED}`)

    const region = await evaluations()
    expect(await within(region).findByRole('alert')).toHaveTextContent('Interview 501 was not found.')
  })

  test("never shows one interview's results under another while the next ones load", async () => {
    let answer: (response: Response) => void = () => undefined
    const later = new Promise<Response>((resolve) => {
      answer = resolve
    })
    let navigate: (path: string) => void = () => undefined
    resultsBackend((id) => (id === COMPLETED ? seeded(id) : later))
    renderApp(`/interviews/${COMPLETED}`, { onNavigate: (to) => (navigate = to) })

    await within(await evaluations()).findByText('3.48 of 5')
    navigate(`/interviews/${IN_PROGRESS}`)

    await screen.findByRole('heading', { name: 'Interview with Emma Clarke' })
    const region = screen.getByRole('region', { name: 'Evaluations' })
    expect(within(region).getByText(/^Loading the evaluations/)).toBeInTheDocument()
    expect(region).not.toHaveTextContent('Jonas Berg')
    expect(region).not.toHaveTextContent('3.48')
    answer(jsonResponse(200, nothingSubmitted(IN_PROGRESS, [{ ...NAIR, progress: 'NOT_STARTED', submittedAt: null }])))

    expect(await within(region).findByText('No evaluation has been submitted yet.')).toBeInTheDocument()
    expect(region).not.toHaveTextContent('Jonas Berg')
  })

  test("keeps the previous interview's results out while the section, kept on the page, loads another's", async () => {
    // On the details page the section starts afresh for each interview; this covers it being kept, as a reused view would
    let answer: (response: Response) => void = () => undefined
    const later = new Promise<Response>((resolve) => {
      answer = resolve
    })
    resultsBackend((id) => (id === COMPLETED ? seeded(id) : later))
    const section = (interviewId: number) => (
      <MemoryRouter>
        <ResultsSection interviewId={interviewId} status="COMPLETED" questions={[]} />
      </MemoryRouter>
    )
    const { rerender } = render(section(COMPLETED))

    expect(await screen.findByText('3.48 of 5')).toBeInTheDocument()
    rerender(section(IN_PROGRESS))

    expect(await screen.findByText(/^Loading the evaluations/)).toBeInTheDocument()
    expect(screen.queryByText('3.48 of 5')).not.toBeInTheDocument()
    answer(jsonResponse(200, nothingSubmitted(IN_PROGRESS, [])))
    expect(await screen.findByText('No evaluation has been submitted yet.')).toBeInTheDocument()
  })

  test('formats the scores with two decimals, as the backend rounded them', () => {
    expect([2.9, 4.05, 4, 3.48].map(formatScore)).toEqual(['2.90', '4.05', '4.00', '3.48'])
  })
})
