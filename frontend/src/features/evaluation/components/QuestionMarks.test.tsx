import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import { problemResponse, type RecordedRequest } from '../../../test/fetchStub'
import { renderApp } from '../../../test/renderApp'
import { STARTED, UPCOMING } from '../../interview/pages/workspaceTestBackend'
import type { InterviewWorkspace } from '../../interview/types'
import { scoreLabel, type Evaluation, type QuestionAssessment } from '../types'
import { emptyEvaluation, evaluationBackend } from './evaluationTestBackend'

/** The interviewer's optional question marks in the workspace (Step 40, EVA-10, R1-R8). */

const JAVA = 193
// In the interview's order: 1. Design a URL shortener (System Design), 2. Garbage collection and 3. Streams (Java)
const URL_SHORTENER = 251
const GC = 241
const STREAMS = 243

function draft(workspace: InterviewWorkspace, marks: Partial<Record<number, Partial<QuestionAssessment>>> = {}): Evaluation {
  const empty = emptyEvaluation(workspace)
  return {
    ...empty,
    questions: empty.questions.map((question) => ({ ...question, ...marks[question.questionId] })),
    version: 1,
  }
}

const puts = (requests: RecordedRequest[]) => requests.filter((request) => request.method === 'PUT')
const sentMarks = (request: RecordedRequest) => (request.body as { questions: QuestionAssessment[] }).questions

function box(number: number) {
  return screen.getByRole('region', { name: `Your score for question ${number}` })
}

function markGroup(number: number) {
  return within(box(number)).getByRole('group', { name: `Score for question ${number}` })
}

async function javaStep() {
  await screen.findByRole('heading', { level: 2, name: 'Java and JVM' })
  return screen.findByRole('region', { name: 'Your score for question 2' })
}

/** The text of a step's link in the stepper, by its number: "2 Java and JVM: 1 of 2 marked". */
function stepLink(number: number) {
  return within(screen.getByRole('navigation', { name: 'Interview steps' })).getAllByRole('link')[number - 1].textContent
}

function saveBar() {
  return screen.getByRole('region', { name: 'Saving your evaluation' })
}

describe('before the evaluation', () => {
  test('shows no notes under the questions before HR starts the interview, nor before the evaluation starts', async () => {
    evaluationBackend()
    const { unmount } = renderApp(`/my-interviews/${UPCOMING}?step=${JAVA}`)

    expect(await screen.findByRole('heading', { level: 3, name: '2. Garbage collection' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: /^Your score for question/ })).not.toBeInTheDocument()
    unmount()

    renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)
    expect(await screen.findByText('Start your evaluation in the overview to score this competency.')).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: /^Your score for question/ })).not.toBeInTheDocument()
  })
})

describe('marking the questions', () => {
  test('marks a score, "Not asked" and a note under each question, and saves them on a change of step', async () => {
    const { requests, evaluations } = evaluationBackend({ evaluations: { [STARTED]: (workspace) => draft(workspace) } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await javaStep()
    expect(within(markGroup(2)).getAllByRole('radio').map((radio) => radio.parentElement?.textContent?.trim())).toEqual([
      'Not scored yet',
      'Not asked',
      '1 – Insufficient knowledge',
      '2 – Below expected level',
      '3 – Meets expected level',
      '4 – Above expected level',
      '5 – Excellent / expert level',
    ])
    expect(within(markGroup(2)).getByRole('radio', { name: 'Not scored yet' })).toBeChecked()
    expect(within(box(2)).getByText(/Score it against the rubric above, or choose Not asked\. The scores of a competency's questions give its score: their\s+mean\./)).toBeInTheDocument()
    await user.click(within(markGroup(2)).getByRole('radio', { name: scoreLabel(4) }))
    await user.type(within(box(2)).getByRole('textbox', { name: 'Note on question 2' }), '  Explained G1 regions.  ')
    await user.click(within(markGroup(3)).getByRole('radio', { name: 'Not asked' }))
    expect(within(saveBar()).getByText('Unsaved changes')).toBeInTheDocument()

    // A reminder next to the competency's score, which the backend calculates when the draft is saved
    const own = screen.getByRole('region', { name: 'Your score for Java and JVM' })
    expect(own).toHaveTextContent('Your question scores: 2. Garbage collection: 4 · 3. Streams: not asked.')
    expect(own).toHaveTextContent('Score: none yet.')
    // Changed since the last save: calculated again when saved (K4), announced
    await waitFor(() => expect(within(own).getByRole('status')).toHaveTextContent('Your question scores changed: the score is calculated again when your draft is saved'))
    expect(within(own).queryByRole('radio')).toBeNull()

    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))
    await waitFor(() => expect(puts(requests)).toHaveLength(1))
    // Only the marked questions, in the interview's order, with the note stripped
    expect(sentMarks(puts(requests)[0])).toEqual([
      { questionId: GC, score: 4, notAsked: false, note: 'Explained G1 regions.' },
      { questionId: STREAMS, score: null, notAsked: true, note: null },
    ])
    await waitFor(() => expect(evaluations.get(9001)?.version).toBe(2))
    // No competency score is sent for a competency with questions (D10): the backend calculates it, "Not asked" left out
    expect((puts(requests)[0].body as { scores: { score: number | null }[] }).scores.every((score) => score.score === null)).toBe(true)
    await user.click(screen.getByRole('link', { name: 'Previous: Java and JVM' }))
    expect(await screen.findByRole('region', { name: 'Your score for Java and JVM' })).toHaveTextContent(
      'Score: 4.00, the mean of 1 scored question.',
    )
  })

  test('shows the calculated score with two decimals, and sends a score only for a competency without questions', async () => {
    const { requests } = evaluationBackend({ evaluations: { [STARTED]: (workspace) => draft(workspace) } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await javaStep()
    await user.click(within(markGroup(2)).getByRole('radio', { name: scoreLabel(4) }))
    await user.click(within(markGroup(3)).getByRole('radio', { name: scoreLabel(3) }))
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))
    await user.click(screen.getByRole('link', { name: 'Next: Leadership' }))
    // Leadership has no questions: scored by hand
    await user.click(within(await screen.findByRole('group', { name: 'Score for Leadership' })).getByRole('radio', { name: scoreLabel(2) }))
    await user.click(screen.getByRole('link', { name: 'Next: Summary' }))

    await waitFor(() => expect(puts(requests)).toHaveLength(2))
    expect((puts(requests)[1].body as { scores: unknown }).scores).toEqual([
      { competencyId: JAVA, score: null, evidence: null },
      { competencyId: 194, score: null, evidence: null },
      { competencyId: 195, score: 2, evidence: null },
    ])
    // (4 + 3) / 2, as the backend calculated it
    const scores = await screen.findByRole('table', { name: 'Your scores' })
    await waitFor(() => expect(within(scores).getAllByRole('row')[1]).toHaveTextContent('Java and JVM3.50'))
    expect(within(scores).getAllByRole('row')[3]).toHaveTextContent(`Leadership${scoreLabel(2)}`)
  })

    test('"Not asked" removes the score, and a score removes "Not asked"', async () => {
    const { requests } = evaluationBackend({ evaluations: { [STARTED]: (workspace) => draft(workspace) } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await javaStep()
    await user.click(within(markGroup(2)).getByRole('radio', { name: scoreLabel(4) }))
    await user.click(within(markGroup(2)).getByRole('radio', { name: 'Not asked' }))
    expect(within(markGroup(2)).getByRole('radio', { name: scoreLabel(4) })).not.toBeChecked()
    await user.click(within(saveBar()).getByRole('button', { name: 'Save draft' }))
    await waitFor(() => expect(puts(requests)).toHaveLength(1))
    expect(sentMarks(puts(requests)[0])).toEqual([{ questionId: GC, score: null, notAsked: true, note: null }])

    await user.click(within(markGroup(2)).getByRole('radio', { name: scoreLabel(2) }))
    await user.click(within(saveBar()).getByRole('button', { name: 'Save draft' }))
    await waitFor(() => expect(puts(requests)).toHaveLength(2))
    expect(sentMarks(puts(requests)[1])).toEqual([{ questionId: GC, score: 2, notAsked: false, note: null }])
  })

  test('shows the saved marks and sends a cleared mark as cleared', async () => {
    const { requests, evaluations } = evaluationBackend({
      evaluations: { [STARTED]: (workspace) => draft(workspace, { [GC]: { score: 3, note: 'Knew the generations.' }, [URL_SHORTENER]: { notAsked: true } }) },
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await javaStep()
    expect(within(markGroup(2)).getByRole('radio', { name: scoreLabel(3) })).toBeChecked()
    const note = within(box(2)).getByRole('textbox', { name: 'Note on question 2' })
    expect(note).toHaveValue('Knew the generations.')
    await user.click(within(markGroup(2)).getByRole('radio', { name: 'Not scored yet' }))
    await user.clear(note)
    await user.click(screen.getByRole('link', { name: 'Previous: Overview' }))

    await waitFor(() => expect(puts(requests)).toHaveLength(1))
    // The mark of another step's question is kept
    expect(sentMarks(puts(requests)[0])).toEqual([{ questionId: URL_SHORTENER, score: null, notAsked: true, note: null }])
    await waitFor(() => expect(evaluations.get(9001)?.questions.find((question) => question.questionId === GC)).toEqual({ questionId: GC, score: null, notAsked: false, note: null }))
  })

  test("shows a refused mark next to its question, and links the save bar to the question's step", async () => {
    evaluationBackend({ evaluations: { [STARTED]: (workspace) => draft(workspace, { [URL_SHORTENER]: { score: 4 } }) } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await javaStep()
    // Over the limit, as another client could send it: the backend's field error comes back
    const note = within(box(3)).getByRole('textbox', { name: 'Note on question 3' })
    expect(note).toHaveAttribute('maxlength', '2000')
    note.removeAttribute('maxlength')
    await user.click(note)
    await user.paste('x'.repeat(2001))
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))

    const alert = await within(saveBar()).findByRole('alert')
    expect(alert).toHaveTextContent('Your draft was not saved. Correct the marked fields and save again.')
    // The second marked question sent is question 3
    expect(within(alert).getAllByRole('link').map((link) => link.textContent)).toEqual(['Java and JVM'])
    await user.click(within(alert).getByRole('link', { name: 'Java and JVM' }))
    await javaStep()
    const refused = within(box(3)).getByRole('textbox', { name: 'Note on question 3' })
    expect(refused).toHaveAttribute('aria-invalid', 'true')
    expect(refused).toHaveAccessibleDescription(expect.stringContaining('size must be between 0 and 2000'))
    // questions[1] counts the marked questions as sent: question 2, unmarked, sits between them and has no error
    expect(within(box(2)).getByRole('textbox', { name: 'Note on question 2' })).not.toHaveAttribute('aria-invalid')
  })

  test('sends a note on its own as a mark, and a note of spaces as none', async () => {
    const { requests } = evaluationBackend({ evaluations: { [STARTED]: (workspace) => draft(workspace) } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await javaStep()
    await user.type(within(box(2)).getByRole('textbox', { name: 'Note on question 2' }), '   ')
    await user.type(within(box(3)).getByRole('textbox', { name: 'Note on question 3' }), 'Ran out of time. ')
    await user.click(within(saveBar()).getByRole('button', { name: 'Save draft' }))

    await waitFor(() => expect(puts(requests)).toHaveLength(1))
    expect(sentMarks(puts(requests)[0])).toEqual([{ questionId: STREAMS, score: null, notAsked: false, note: 'Ran out of time.' }])
  })

  test('shows a refused score next to the mark of its question', async () => {
    evaluationBackend({
      override: (request) =>
        request.method === 'PUT'
          ? problemResponse(400, 'Invalid request.', [{ field: 'questions[0].score', message: 'must be empty for a question that was not asked' }])
          : undefined,
      evaluations: { [STARTED]: (workspace) => draft(workspace) },
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await javaStep()
    await user.click(within(markGroup(2)).getByRole('radio', { name: scoreLabel(4) }))
    await user.click(within(saveBar()).getByRole('button', { name: 'Save draft' }))

    await within(saveBar()).findByRole('alert')
    expect(box(2)).toHaveTextContent('must be empty for a question that was not asked')
    expect(box(3)).not.toHaveTextContent('must be empty')
  })

  test('links a refused mark of a question outside the listed competencies to "Other questions"', async () => {
    const backend = evaluationBackend({
      override: (request) =>
        request.method === 'PUT' ? problemResponse(400, 'Invalid request.', [{ field: 'questions[0].note', message: 'must not contain control characters' }]) : undefined,
    })
    const current = backend.stored.get(STARTED) as InterviewWorkspace
    const workspace = { ...current, questions: [...current.questions, { ...current.questions[1], questionId: 999, competencyId: 777, title: 'Orphan' }] }
    backend.stored.set(STARTED, workspace)
    backend.evaluations.set(9001, draft(workspace))
    const { user } = renderApp(`/my-interviews/${STARTED}?step=others`)

    await screen.findByRole('heading', { level: 2, name: 'Other questions' })
    await user.type(await within(await screen.findByRole('region', { name: 'Your score for question 4' })).findByRole('textbox', { name: 'Note on question 4' }), 'Odd.')
    await user.click(within(saveBar()).getByRole('button', { name: 'Save draft' }))

    const alert = await within(saveBar()).findByRole('alert')
    expect(within(alert).getByRole('link', { name: 'Other questions' })).toHaveAttribute('href', `/my-interviews/${STARTED}?step=others`)
    expect(within(box(4)).getByRole('textbox', { name: 'Note on question 4' })).toHaveAttribute('aria-invalid', 'true')
  })
})

describe('the calculated score and what is missing (Step 42, EVA-12)', () => {
  test('counts the scored questions, says when they changed since the save, and shows the new score once saved', async () => {
    evaluationBackend({ evaluations: { [STARTED]: (workspace) => draft(workspace) } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await javaStep()
    const own = screen.getByRole('region', { name: 'Your score for Java and JVM' })
    const note = within(own).getByRole('status')
    // Neither "Not asked" for an unscored question nor a note changes a score: no note (K4)
    await user.click(within(markGroup(2)).getByRole('radio', { name: 'Not asked' }))
    await user.type(within(box(3)).getByRole('textbox', { name: 'Note on question 3' }), 'Short answer.')
    await new Promise((resolve) => setTimeout(resolve, 100))
    expect(note).toHaveTextContent(/^$/)
    expect(stepLink(2)).toBe('2 Java and JVM: 1 of 2 marked')
    await user.click(within(markGroup(2)).getByRole('radio', { name: scoreLabel(4) }))
    await user.click(within(markGroup(3)).getByRole('radio', { name: scoreLabel(3) }))
    // The draft's marks count at once; the score waits for the backend (K4, K5)
    expect(stepLink(2)).toBe('2 Java and JVM: 2 of 2 marked')
    expect(own).toHaveTextContent('Score: none yet.')
    await waitFor(() => expect(note).toHaveTextContent('Your question scores changed: the score is calculated again when your draft is saved'))

    await user.click(within(saveBar()).getByRole('button', { name: 'Save draft' }))
    await waitFor(() => expect(own).toHaveTextContent('Score: 3.50, the mean of 2 scored questions.'))
    await waitFor(() => expect(note).toHaveTextContent(/^$/))
    expect(stepLink(2)).toBe('2 Java and JVM: 2 of 2 marked, score 3.50')

    // "Not asked" for a scored question changes the mean: the note, and no outdated score in the stepper until saved
    await user.click(within(markGroup(3)).getByRole('radio', { name: 'Not asked' }))
    await waitFor(() => expect(note).toHaveTextContent('Your question scores changed'))
    expect(stepLink(2)).toBe('2 Java and JVM: 2 of 2 marked')
    await user.click(within(saveBar()).getByRole('button', { name: 'Save draft' }))
    await waitFor(() => expect(own).toHaveTextContent('Score: 4.00, the mean of 1 scored question.'))
    expect(stepLink(2)).toBe('2 Java and JVM: 2 of 2 marked, score 4.00')
  })

  test('lists a competency whose questions are all "Not asked", and the unmarked other questions, with links', async () => {
    const backend = evaluationBackend()
    const current = backend.stored.get(STARTED) as InterviewWorkspace
    const workspace = { ...current, questions: [...current.questions, { ...current.questions[1], questionId: 999, competencyId: 777, title: 'Orphan' }] }
    backend.stored.set(STARTED, workspace)
    backend.evaluations.set(
      9001,
      draft(workspace, { [GC]: { notAsked: true }, [STREAMS]: { notAsked: true }, [URL_SHORTENER]: { score: 3 } }),
    )
    const { user } = renderApp(`/my-interviews/${STARTED}?step=summary`)

    await user.click(await screen.findByRole('button', { name: 'Submit evaluation' }))
    const alert = await screen.findByRole('alert')
    expect(within(alert).getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      'a scored question for Java and JVM',
      'a score for Leadership',
      'a score or "Not asked" for 1 question among the other questions',
      'a recommendation',
      'general feedback',
    ])
    expect(within(alert).getByRole('link', { name: 'a scored question for Java and JVM' })).toHaveAttribute('href', `/my-interviews/${STARTED}?step=${JAVA}`)
    expect(within(alert).getByRole('link', { name: /among the other questions/ })).toHaveAttribute('href', `/my-interviews/${STARTED}?step=others`)
    expect(stepLink(2)).toBe('2 Java and JVM: 2 of 2 marked')
    expect(stepLink(6)).toBe('6 Summary: 5 items missing')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})

describe('after the submission', () => {
  test('shows the marks read-only under the questions and in the summary', async () => {
    evaluationBackend({
      evaluations: {
        [STARTED]: (workspace) => ({
          ...draft(workspace, { [GC]: { score: 4, note: 'Explained G1 regions.' }, [STREAMS]: { notAsked: true } }),
          status: 'SUBMITTED',
          recommendation: 'YES',
          generalFeedback: 'Solid.',
          scores: workspace.competencies.map(({ competencyId }) => ({ competencyId, score: 4, evidence: null })),
          submittedAt: '2026-12-22T10:00:00Z',
          version: 3,
        }),
      },
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    const gc = await javaStep()
    expect(within(gc).getByText('Score').nextElementSibling).toHaveTextContent(scoreLabel(4))
    expect(within(gc).getByText('Note').nextElementSibling).toHaveTextContent('Explained G1 regions.')
    expect(within(box(3)).getByText('Score').nextElementSibling).toHaveTextContent('Not asked')
    expect(within(gc).queryByRole('radio')).toBeNull()
    expect(within(gc).queryByRole('textbox')).toBeNull()

    await user.click(screen.getByRole('link', { name: /Summary/ }))
    const notes = await screen.findByRole('table', { name: 'Your question scores' })
    // Only the marked questions, in the interview's order
    expect(within(notes).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
      `2. Garbage collection${scoreLabel(4)}Explained G1 regions.`,
      '3. StreamsNot asked–',
    ])
  })
})
