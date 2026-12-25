import { screen, waitFor, within } from '@testing-library/react'
import type { NavigateFunction } from 'react-router'
import { describe, expect, test } from 'vitest'
import { jsonResponse, problemResponse, staleVersionResponse, type RecordedRequest } from '../../../test/fetchStub'
import { renderApp } from '../../../test/renderApp'
import { DONE, STARTED, UPCOMING } from '../../interview/pages/workspaceTestBackend'
import type { InterviewWorkspace } from '../../interview/types'
import { scoreLabel, type Evaluation } from '../types'
import { emptyEvaluation, evaluationBackend } from './evaluationTestBackend'

/** The interviewer's evaluation in the workspace's steps (Step 38, W1-W10), on the in-memory backend's rules. */

const JAVA = 193
const DESIGN = 194
const LEADERSHIP = 195
// The questions in the interview's order: 1. URL shortener (System Design), 2. Garbage collection and 3. Streams (Java)
const URL_SHORTENER = 251
const GC = 241
const STREAMS = 243

/**
 * A draft with the garbage collection question scored 4, so Java 4 as the backend calculated it, and a start of the
 * feedback, as the seeded one of Priya Nair (EVA V1).
 */
function draft(workspace: InterviewWorkspace): Evaluation {
  const empty = emptyEvaluation(workspace)
  return {
    ...empty,
    generalFeedback: 'Good start on the JVM questions.',
    scores: empty.scores.map((score) => (score.competencyId === JAVA ? { ...score, score: 4, evidence: 'Explained G1 regions.' } : score)),
    questions: empty.questions.map((question) => (question.questionId === GC ? { ...question, score: 4 } : question)),
    version: 1,
  }
}

/**
 * A draft with everything that a submission needs: every question scored (URL shortener 4, both Java questions 3), so
 * Java 3 and System Design 4 as calculated, and Leadership, without questions, scored 3 by hand.
 */
function complete(workspace: InterviewWorkspace): Evaluation {
  const empty = emptyEvaluation(workspace)
  return {
    ...empty,
    recommendation: 'YES',
    generalFeedback: 'Solid on Java, good design instincts.',
    strengths: 'Clear explanations.',
    weaknesses: null,
    scores: empty.scores.map((score, index) => ({ ...score, score: 3 + (index % 2), evidence: index === 0 ? 'Explained G1 regions.' : null })),
    questions: empty.questions.map((question) => ({ ...question, score: question.questionId === URL_SHORTENER ? 4 : 3 })),
    version: 2,
  }
}

function submitted(workspace: InterviewWorkspace): Evaluation {
  return { ...complete(workspace), status: 'SUBMITTED', submittedAt: '2026-12-19T10:30:00Z', version: 3 }
}

function beforeUnload(): boolean {
  const event = new Event('beforeunload', { cancelable: true })
  window.dispatchEvent(event)
  return event.defaultPrevented
}

/** A request held by the backend until `release` is called. */
function gate() {
  let release: () => void = () => undefined
  const held = new Promise<void>((resolve) => {
    release = resolve
  })
  return { held, release }
}

const puts = (requests: RecordedRequest[]) => requests.filter((request) => request.method === 'PUT')

async function stepHeading(name: string) {
  return screen.findByRole('heading', { level: 2, name })
}

function stepLinks(): string[] {
  return within(screen.getByRole('navigation', { name: 'Interview steps' }))
    .getAllByRole('link')
    .map((link) => link.textContent ?? '')
}

function stepLink(name: RegExp) {
  return within(screen.getByRole('navigation', { name: 'Interview steps' })).getByRole('link', { name })
}

function saveBar() {
  return screen.getByRole('region', { name: 'Saving your evaluation' })
}

function scoreGroup(name: string) {
  return screen.getByRole('group', { name: `Score for ${name}` })
}

/** The mark of a question, by its number in the interview. */
function markGroup(number: number) {
  return screen.getByRole('group', { name: `Score for question ${number}` })
}

/** Waits for the workspace and the draft: the step's evidence can be changed. */
async function draftStep(name: string) {
  await stepHeading(name)
  return screen.findByRole('textbox', { name: `Evidence for ${name}` })
}

describe('before the evaluation', () => {
  test('waits for HR to start the interview, in every step, and asks the backend nothing', async () => {
    const { requests } = evaluationBackend()
    const { user } = renderApp(`/my-interviews/${UPCOMING}`)

    expect(await screen.findByRole('region', { name: 'Your evaluation' })).toHaveTextContent('You can evaluate once HR starts the interview.')
    await user.click(stepLink(/Java and JVM/))
    expect(screen.getByText('You can score this competency once HR starts the interview.')).toBeInTheDocument()
    await user.click(stepLink(/Summary/))
    expect(screen.getByText(/You can evaluate once HR starts the interview\./)).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Saving your evaluation' })).not.toBeInTheDocument()
    expect(requests).toHaveLength(0)
  })

  test('starts an empty draft in the overview; the steps then show what is scored', async () => {
    const { calls } = evaluationBackend()
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    const status = await screen.findByRole('region', { name: 'Your evaluation' })
    await waitFor(() => expect(status).toHaveTextContent('Not started.'))
    await user.click(screen.getByRole('link', { name: 'Next: Java and JVM' }))
    expect(screen.getByText('Start your evaluation in the overview to score this competency.')).toBeInTheDocument()
    await user.click(stepLink(/Overview/))
    await user.click(within(screen.getByRole('region', { name: 'Your evaluation' })).getByRole('button', { name: 'Start evaluation' }))

    await waitFor(() => expect(screen.getByRole('region', { name: 'Your evaluation' })).toHaveTextContent('Draft, not saved yet.'))
    expect(calls()).toEqual([`GET /api/v1/interviews/${STARTED}/evaluations/mine`, `POST /api/v1/interviews/${STARTED}/evaluations`])
    expect(screen.getByRole('heading', { level: 2, name: 'Overview' })).toHaveFocus()
    await waitFor(() => expect(screen.getByRole('region', { name: 'Your evaluation' })).toHaveTextContent('Your evaluation has started.'))
    expect(stepLinks()).toEqual([
      '1 Overview',
      // How many questions are marked where there are questions (K5); Leadership has none
      '2 Java and JVM: 0 of 2 marked',
      '3 System Design: 0 of 1 marked',
      '4 Leadership: no score yet',
      '5 Summary: 5 items missing',
    ])
    expect(saveBar()).toBeInTheDocument()

    await user.click(stepLink(/Java and JVM/))
    // Java has questions: its score is calculated from them (D1)
    expect(screen.getByRole('region', { name: 'Your score for Java and JVM' })).toHaveTextContent(
      'Score: none yet. It is the mean of the scored questions above.',
    )
    expect(screen.queryByRole('group', { name: 'Score for Java and JVM' })).not.toBeInTheDocument()
    expect(screen.getByRole('textbox', { name: 'Evidence for Java and JVM' })).toHaveAttribute('maxlength', '2000')
    // Leadership has none: scored by hand (D6)
    await user.click(stepLink(/Leadership/))
    expect(within(scoreGroup('Leadership')).getAllByRole('radio').map((radio) => radio.parentElement?.textContent?.trim())).toEqual([
      'No score yet',
      '1 – Insufficient knowledge',
      '2 – Below expected level',
      '3 – Meets expected level',
      '4 – Above expected level',
      '5 – Excellent / expert level',
    ])
    expect(within(scoreGroup('Leadership')).getByRole('radio', { name: 'No score yet' })).toBeChecked()
  })

  test('shows the draft started meanwhile in another tab instead of a second one', async () => {
    let started = false
    const backend = evaluationBackend({
      override: (request) => {
        if (request.method === 'POST' && request.path.endsWith(`${STARTED}/evaluations`)) {
          started = true
          return problemResponse(409, 'You have already started an evaluation of this interview.')
        }
        if (started && request.path.endsWith('/evaluations/mine')) {
          const workspace = backend.stored.get(STARTED) as InterviewWorkspace
          return jsonResponse(200, { ...emptyEvaluation(workspace), generalFeedback: 'From the other tab.', version: 1 })
        }
        return undefined
      },
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=summary`)

    await user.click(await screen.findByRole('link', { name: 'Go to the overview' }))
    await user.click(await screen.findByRole('button', { name: 'Start evaluation' }))

    await waitFor(() => expect(screen.getByRole('region', { name: 'Your evaluation' })).toHaveTextContent(/Draft, last saved/))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    await user.click(stepLink(/Summary/))
    expect(screen.getByRole('textbox', { name: 'General feedback' })).toHaveValue('From the other tab.')
  })

  test("gives the backend's reason when a start is refused and no evaluation exists, or when starting fails", async () => {
    let failure = problemResponse(409, 'An evaluation can be started once the interview is in progress.')
    evaluationBackend({ override: (request) => (request.method === 'POST' ? failure : undefined) })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await user.click(await screen.findByRole('button', { name: 'Start evaluation' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('An evaluation can be started once the interview is in progress.')
    failure = problemResponse(500, 'Internal details')
    await user.click(screen.getByRole('button', { name: 'Start evaluation' }))
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.'))
    expect(screen.queryByText('Internal details')).not.toBeInTheDocument()
  })

  test('starts an evaluation of a completed interview', async () => {
    const { calls } = evaluationBackend()
    const { user } = renderApp(`/my-interviews/${DONE}`)

    await user.click(await screen.findByRole('button', { name: 'Start evaluation' }))

    await waitFor(() => expect(screen.getByRole('region', { name: 'Your evaluation' })).toHaveTextContent('Draft, not saved yet.'))
    expect(calls()).toContain(`POST /api/v1/interviews/${DONE}/evaluations`)
  })

  test('says when the evaluation cannot be loaded, and loads it again', async () => {
    let failing = true
    evaluationBackend({
      evaluations: { [STARTED]: draft },
      override: (request) => (failing && request.path.endsWith('/mine') ? problemResponse(500, 'Internal details') : undefined),
    })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    const status = await screen.findByRole('region', { name: 'Your evaluation' })
    expect(await within(status).findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    failing = false
    await user.click(within(status).getByRole('button', { name: /try again/i }))

    await waitFor(() => expect(screen.getByRole('region', { name: 'Your evaluation' })).toHaveTextContent(/Draft, last saved/))
  })
})

describe('saving the draft', () => {
  test('saves when the step changes and on request, the whole content with the version', async () => {
    const { requests, evaluations } = evaluationBackend({ evaluations: { [STARTED]: draft } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await draftStep('Java and JVM')
    // Calculated, so with two decimals rather than a meaning
    expect(screen.getByRole('region', { name: 'Your score for Java and JVM' })).toHaveTextContent('Score: 4.00, the mean of 1 scored question.')
    expect(within(markGroup(2)).getByRole('radio', { name: scoreLabel(4) })).toBeChecked()
    expect(screen.getByRole('textbox', { name: 'Evidence for Java and JVM' })).toHaveValue('Explained G1 regions.')
    await user.click(within(markGroup(2)).getByRole('radio', { name: 'Not scored yet' }))
    expect(within(saveBar()).getByText('Unsaved changes')).toBeInTheDocument()
    expect(beforeUnload()).toBe(true)

    // Moving on saves in the background
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))
    await waitFor(() => expect(within(saveBar()).getByRole('status')).toHaveTextContent('Draft saved.'))
    expect(puts(requests)[0].body).toEqual({
      recommendation: null,
      generalFeedback: 'Good start on the JVM questions.',
      strengths: null,
      weaknesses: null,
      scores: [
        { competencyId: JAVA, score: null, evidence: 'Explained G1 regions.' },
        { competencyId: DESIGN, score: null, evidence: null },
        { competencyId: LEADERSHIP, score: null, evidence: null },
      ],
      questions: [],
      version: 1,
    })
    expect(stepLinks()[1]).toBe('2 Java and JVM: 0 of 2 marked')

    // Saving within a step, on request; the backend calculates System Design from its question
    await user.click(within(markGroup(1)).getByRole('radio', { name: scoreLabel(2) }))
    await user.type(screen.getByRole('textbox', { name: 'Evidence for System Design' }), '  No caching.  ')
    await user.click(within(saveBar()).getByRole('button', { name: 'Save draft' }))
    await waitFor(() => expect(puts(requests)).toHaveLength(2))
    expect(puts(requests)[1].body).toMatchObject({
      scores: [{}, { competencyId: DESIGN, score: null, evidence: 'No caching.' }, {}],
      questions: [{ questionId: URL_SHORTENER, score: 2 }],
      version: 2,
    })
    await waitFor(() => expect(screen.getByRole('textbox', { name: 'Evidence for System Design' })).toHaveValue('No caching.'))
    expect(evaluations.get(9001)?.version).toBe(3)
    expect(stepLinks()[2]).toBe('3 System Design: 1 of 1 marked, score 2.00')
    expect(beforeUnload()).toBe(false)
  })

  test('sends the saved question marks back unchanged, so that saving keeps them (EVA-09)', async () => {
    const { requests, evaluations } = evaluationBackend({
      evaluations: {
        [STARTED]: (workspace) => ({
          ...draft(workspace),
          questions: workspace.questions.map(({ questionId }, index) =>
            index === 0 ? { questionId, score: 4, notAsked: false, note: 'Covered caching.' } : { questionId, score: null, notAsked: false, note: null },
          ),
        }),
      },
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await draftStep('Java and JVM')
    await user.click(within(markGroup(3)).getByRole('radio', { name: scoreLabel(2) }))
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))

    await waitFor(() => expect(puts(requests)).toHaveLength(1))
    expect((puts(requests)[0].body as { questions: unknown }).questions).toEqual([
      { questionId: 251, score: 4, notAsked: false, note: 'Covered caching.' },
      { questionId: STREAMS, score: 2, notAsked: false, note: null },
    ])
    await waitFor(() => expect(evaluations.get(9001)?.version).toBe(2))
    expect(evaluations.get(9001)?.questions[0]).toEqual({ questionId: 251, score: 4, notAsked: false, note: 'Covered caching.' })
  })

  test('sends nothing when the step changes without changes, and does not warn before leaving', async () => {
    const { requests } = evaluationBackend({ evaluations: { [STARTED]: draft } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await draftStep('Java and JVM')
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))
    await user.click(stepLink(/Summary/))
    await user.click(within(saveBar()).getByRole('button', { name: 'Save draft' }))

    await waitFor(() => expect(within(saveBar()).getByRole('status')).toHaveTextContent('Draft saved.'))
    expect(puts(requests)).toHaveLength(0)
    expect(beforeUnload()).toBe(false)
  })

  test('keeps what is typed while a background save runs, and saves it next with the new version', async () => {
    const { held, release } = gate()
    let first = true
    const { requests } = evaluationBackend({
      evaluations: { [STARTED]: draft },
      delay: (request) => {
        if (request.method === 'PUT' && first) {
          first = false
          return held
        }
        return undefined
      },
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await draftStep('Java and JVM')
    await user.click(within(markGroup(2)).getByRole('radio', { name: scoreLabel(5) }))
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))
    await waitFor(() => expect(within(saveBar()).getByRole('status')).toHaveTextContent('Saving…'))
    // The fields stay editable while the save runs
    const evidence = screen.getByRole('textbox', { name: 'Evidence for System Design' })
    await user.type(evidence, 'Typed while saving.')
    release()

    // Never "Draft saved." next to "Unsaved changes"
    await waitFor(() => expect(within(saveBar()).getByText('Unsaved changes')).toBeInTheDocument())
    await new Promise((resolve) => setTimeout(resolve, 100))
    expect(within(saveBar()).getByRole('status')).toHaveTextContent(/^$/)
    expect(evidence).toHaveValue('Typed while saving.')
    // The typing stays unsaved, next to the score the backend calculated from the saved mark
    expect(stepLinks()[1]).toBe('2 Java and JVM: 1 of 2 marked, score 5.00')
    await user.click(stepLink(/Leadership/))
    await waitFor(() => expect(puts(requests)).toHaveLength(2))
    expect(puts(requests)[1].body).toMatchObject({
      scores: [{}, { evidence: 'Typed while saving.' }, {}],
      questions: [{ questionId: GC, score: 5 }],
      version: 2,
    })
  })

  test('saves once more after a running save when the step changes again meanwhile', async () => {
    const { held, release } = gate()
    let first = true
    const { requests } = evaluationBackend({
      evaluations: { [STARTED]: draft },
      delay: (request) => {
        if (request.method === 'PUT' && first) {
          first = false
          return held
        }
        return undefined
      },
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await draftStep('Java and JVM')
    await user.click(within(markGroup(2)).getByRole('radio', { name: scoreLabel(5) }))
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))
    await user.click(within(markGroup(1)).getByRole('radio', { name: scoreLabel(3) }))
    await user.click(screen.getByRole('link', { name: 'Next: Leadership' }))
    // One at a time: the second waits for the first
    expect(puts(requests)).toHaveLength(1)
    release()

    await waitFor(() => expect(puts(requests)).toHaveLength(2))
    expect(puts(requests).map((request) => (request.body as { version: number }).version)).toEqual([1, 2])
    expect(puts(requests)[1].body).toMatchObject({ questions: [{ questionId: URL_SHORTENER, score: 3 }, { questionId: GC, score: 5 }] })
    await waitFor(() => expect(within(saveBar()).queryByText('Unsaved changes')).not.toBeInTheDocument())
  })

  test('saves when the browser goes back to the previous step', async () => {
    let navigate: NavigateFunction = () => undefined
    const { requests } = evaluationBackend({ evaluations: { [STARTED]: draft } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`, { onNavigate: (to) => (navigate = to) })

    await draftStep('Java and JVM')
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))
    await user.click(within(markGroup(1)).getByRole('radio', { name: scoreLabel(3) }))
    navigate(-1)

    // The heading can be there before the effect that focuses it has run: wait for the focus
    const heading = await stepHeading('Java and JVM')
    await waitFor(() => expect(heading).toHaveFocus())
    await waitFor(() => expect(puts(requests)).toHaveLength(1))
    expect(puts(requests)[0].body).toMatchObject({ questions: [{ questionId: URL_SHORTENER, score: 3 }, { questionId: GC, score: 4 }] })
  })

  test('shows a failed background save with links to the steps whose fields it marks, and does not send it again unchanged', async () => {
    const { requests } = evaluationBackend({
      evaluations: { [STARTED]: draft },
      override: (request) =>
        request.method === 'PUT'
          ? problemResponse(400, 'Invalid request.', [
              { field: 'scores[0].evidence', message: 'must not contain control characters' },
              { field: 'weaknesses', message: 'size must be between 0 and 2000' },
            ])
          : undefined,
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await draftStep('Java and JVM')
    await user.type(screen.getByRole('textbox', { name: 'Evidence for Java and JVM' }), ' More.')
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))

    const alert = await within(saveBar()).findByRole('alert')
    expect(alert).toHaveTextContent('Your draft was not saved. Correct the marked fields and save again.')
    expect(within(alert).getAllByRole('link').map((link) => link.textContent)).toEqual(['Java and JVM', 'Summary'])
    await user.click(within(alert).getByRole('link', { name: 'Java and JVM' }))
    const evidence = await screen.findByRole('textbox', { name: 'Evidence for Java and JVM' })
    expect(evidence).toHaveAttribute('aria-invalid', 'true')
    expect(evidence).toHaveAccessibleDescription(expect.stringContaining('must not contain control characters'))
    expect(beforeUnload()).toBe(true)
    // Moving to the marked step sent the refused content again neither, and kept the errors
    expect(puts(requests)).toHaveLength(1)
    expect(within(saveBar()).getByRole('alert')).toHaveTextContent('Your draft was not saved.')

    // A correction is sent on the next change of step
    await user.clear(evidence)
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))
    await waitFor(() => expect(puts(requests)).toHaveLength(2))
  })

  test('offers the latest version when the draft was saved elsewhere, and saves nothing more until then', async () => {
    const { evaluations, requests } = evaluationBackend({ evaluations: { [STARTED]: draft } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await draftStep('Java and JVM')
    const current = evaluations.get(9001) as Evaluation
    evaluations.set(9001, { ...current, generalFeedback: 'Saved in another tab.', version: 2 })
    await user.click(within(markGroup(2)).getByRole('radio', { name: scoreLabel(2) }))
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))

    expect(await within(saveBar()).findByRole('alert')).toHaveTextContent('Someone else changed this item while you were editing it.')
    await user.click(stepLink(/Leadership/))
    expect(puts(requests)).toHaveLength(1)
    await user.click(within(saveBar()).getByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(stepLinks()[1]).toBe('2 Java and JVM: 1 of 2 marked, score 4.00'))
    await user.click(stepLink(/Summary/))
    expect(screen.getByRole('textbox', { name: 'General feedback' })).toHaveValue('Saved in another tab.')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  test('after loading the latest version, neither moves the focus nor announces the start again', async () => {
    const { evaluations } = evaluationBackend()
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await user.click(await screen.findByRole('button', { name: 'Start evaluation' }))
    await waitFor(() => expect(screen.getByRole('region', { name: 'Your evaluation' })).toHaveTextContent('Your evaluation has started.'))
    await user.click(screen.getByRole('link', { name: 'Next: Java and JVM' }))
    // Started here as the backend's first new evaluation
    const current = evaluations.get(9101) as Evaluation
    evaluations.set(9101, { ...current, generalFeedback: 'Saved in another tab.', version: 1 })
    await user.click(within(await screen.findByRole('group', { name: 'Score for question 2' })).getByRole('radio', { name: scoreLabel(3) }))
    await user.click(screen.getByRole('link', { name: 'Next: System Design' }))
    await user.click(await within(saveBar()).findByRole('button', { name: 'Load the latest version' }))

    await draftStep('System Design')
    expect(screen.getByRole('heading', { level: 2 })).not.toHaveFocus()
    await user.click(stepLink(/Overview/))
    const status = screen.getByRole('region', { name: 'Your evaluation' })
    expect(status).toHaveTextContent(/Draft, last saved/)
    await new Promise((resolve) => setTimeout(resolve, 100))
    expect(status).not.toHaveTextContent('Your evaluation has started.')
  })

  test('says when the evaluation is no longer available, for example after the interview was cancelled', async () => {
    evaluationBackend({
      evaluations: { [STARTED]: draft },
      override: (request) => (request.method === 'PUT' ? problemResponse(404, 'Evaluation 9001 was not found.') : undefined),
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=summary`)

    await user.type(await screen.findByRole('textbox', { name: 'Weaknesses' }), 'Scaling.')
    await user.click(within(saveBar()).getByRole('button', { name: 'Save draft' }))

    expect(await within(saveBar()).findByRole('alert')).toHaveTextContent('This evaluation is no longer available to you, for example because the interview was cancelled.')
    expect(screen.queryByText(/9001/)).not.toBeInTheDocument()
  })
})

describe('the summary and submitting', () => {
  test('shows the scores at a glance and lists what is missing, with links to the steps; the list follows the draft', async () => {
    const { requests } = evaluationBackend({ evaluations: { [STARTED]: draft } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=summary`)

    const scores = await screen.findByRole('table', { name: 'Your scores' })
    expect(within(scores).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
      'Java and JVM4.00',
      'System DesignNo score yet',
      'LeadershipNo score yet',
    ])
    expect(within(scores).getByRole('link', { name: 'System Design' })).toHaveAttribute('href', `/my-interviews/${STARTED}?step=${DESIGN}`)
    expect(stepLinks()[4]).toBe('5 Summary: 4 items missing')
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))

    // The unmarked questions by competency, as the backend checks them (K6)
    const alert = await screen.findByRole('alert')
    expect(within(alert).getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      'a score or "Not asked" for 1 question of Java and JVM',
      'a score or "Not asked" for 1 question of System Design',
      'a score for Leadership',
      'a recommendation',
    ])
    expect(within(alert).getByRole('link', { name: /of Java and JVM/ })).toHaveAttribute('href', `/my-interviews/${STARTED}?step=${JAVA}`)
    expect(within(alert).getByRole('link', { name: 'a score for Leadership' })).toHaveAttribute('href', `/my-interviews/${STARTED}?step=${LEADERSHIP}`)
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await user.selectOptions(screen.getByRole('combobox', { name: 'Recommendation' }), 'Yes')
    expect(within(alert).getAllByRole('listitem')).toHaveLength(3)
    expect(requests.filter((request) => request.method !== 'GET')).toHaveLength(0)
  })

  test('asks to confirm; keeping on editing sends nothing', async () => {
    const { requests } = evaluationBackend({ evaluations: { [STARTED]: complete } })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=summary`)

    await waitFor(() => expect(stepLinks()[4]).toBe('5 Summary: ready to submit'))
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))
    const dialog = await screen.findByRole('dialog', { name: 'Submit your evaluation?' })
    expect(dialog).toHaveTextContent('A submitted evaluation is final: you cannot change it afterwards. HR will see it.')
    await user.click(within(dialog).getByRole('button', { name: 'Keep editing' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(requests.filter((request) => request.method !== 'GET')).toHaveLength(0)
  })

  test('saves unsaved changes first, submits with the new version, and shows every step read-only', async () => {
    const { calls, requests } = evaluationBackend({ evaluations: { [DONE]: complete } })
    const { user } = renderApp(`/my-interviews/${DONE}?step=summary`)

    await user.type(await screen.findByRole('textbox', { name: 'Weaknesses' }), 'Scaling.')
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))
    const dialog = await screen.findByRole('dialog')
    expect(dialog).toHaveTextContent('Your unsaved changes are saved first.')
    await user.click(within(dialog).getByRole('button', { name: 'Submit evaluation' }))

    const scores = await screen.findByRole('table', { name: 'Your scores' })
    expect(calls().slice(1)).toEqual(['PUT /api/v1/evaluations/9001', 'POST /api/v1/evaluations/9001/submit'])
    expect(requests[2].body).toEqual({ version: 3 })
    expect(within(scores).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
      'Java and JVM3.00Explained G1 regions.',
      'System Design4.00None',
      'Leadership3.00None',
    ])
    expect(screen.getByText('Weaknesses').nextElementSibling).toHaveTextContent('Scaling.')
    expect(screen.getByText(/A submitted evaluation is final and cannot be changed\./)).toBeInTheDocument()
    expect(await stepHeading('Summary')).toHaveFocus()
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Evaluation submitted.'))
    expect(stepLinks()).toEqual([
      '1 Overview',
      '2 Java and JVM: 2 of 2 marked, score 3.00',
      '3 System Design: 1 of 1 marked, score 4.00',
      '4 Leadership: score 3',
      '5 Summary: submitted',
    ])
    expect(screen.queryByRole('region', { name: 'Saving your evaluation' })).not.toBeInTheDocument()
    expect(within(screen.getByRole('main')).queryByRole('button')).toBeNull()
    expect(beforeUnload()).toBe(false)

    await user.click(stepLink(/Java and JVM/))
    const own = screen.getByRole('region', { name: 'Your score for Java and JVM' })
    expect(within(own).getByText('Score').nextElementSibling).toHaveTextContent(/^3\.00$/)
    expect(within(own).queryByRole('radio')).toBeNull()
  })

  test('submitting while a background save runs waits for it, saves what was typed since, and submits the newest version', async () => {
    const { held, release } = gate()
    let first = true
    const { calls, requests } = evaluationBackend({
      evaluations: { [STARTED]: complete },
      delay: (request) => {
        if (request.method === 'PUT' && first) {
          first = false
          return held
        }
        return undefined
      },
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`)

    await draftStep('Java and JVM')
    await user.click(within(markGroup(2)).getByRole('radio', { name: scoreLabel(5) }))
    await user.click(stepLink(/Summary/))
    await user.type(await screen.findByRole('textbox', { name: 'Weaknesses' }), 'Scaling.')
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Submit evaluation' }))
    expect(puts(requests)).toHaveLength(1)
    release()

    expect(await screen.findByText(/A submitted evaluation is final and cannot be changed\./)).toBeInTheDocument()
    expect(calls().slice(1)).toEqual(['PUT /api/v1/evaluations/9001', 'PUT /api/v1/evaluations/9001', 'POST /api/v1/evaluations/9001/submit'])
    expect(puts(requests).map((request) => (request.body as { version: number }).version)).toEqual([2, 3])
    expect(puts(requests)[1].body).toMatchObject({ weaknesses: 'Scaling.', questions: [{ score: 4 }, { questionId: GC, score: 5 }, { score: 3 }] })
    expect(requests[requests.length - 1].body).toEqual({ version: 4 })
  })

  test('saves nothing in the background while the submission runs, for example after going back', async () => {
    let navigate: NavigateFunction = () => undefined
    const { held, release } = gate()
    const { calls } = evaluationBackend({
      evaluations: { [STARTED]: complete },
      delay: (request) => (request.method === 'PUT' ? held : undefined),
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=${JAVA}`, { onNavigate: (to) => (navigate = to) })

    await draftStep('Java and JVM')
    await user.click(stepLink(/Summary/))
    await user.type(await screen.findByRole('textbox', { name: 'Weaknesses' }), 'Scaling.')
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Submit evaluation' }))
    navigate(-1)
    await stepHeading('Java and JVM')
    release()

    await waitFor(() => expect(calls()).toContain('POST /api/v1/evaluations/9001/submit'))
    expect(calls().filter((call) => call.startsWith('PUT'))).toHaveLength(1)
  })

  test('submits nothing when saving the changes first fails', async () => {
    const { calls } = evaluationBackend({
      evaluations: { [STARTED]: complete },
      override: (request) => (request.method === 'PUT' ? staleVersionResponse() : undefined),
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=summary`)

    await user.type(await screen.findByRole('textbox', { name: 'Strengths' }), ' More.')
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Submit evaluation' }))

    expect(await within(saveBar()).findByRole('button', { name: 'Load the latest version' })).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(calls().filter((call) => call.endsWith('/submit'))).toHaveLength(0)
  })

  test("shows the backend's reason when it refuses the submission, and keeps the draft and the reason", async () => {
    evaluationBackend({
      evaluations: { [STARTED]: complete },
      override: (request) =>
        request.path.endsWith('/submit')
          ? problemResponse(409, 'Before it can be submitted, the evaluation needs a score for every competency (1 missing). Save them first.')
          : undefined,
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=summary`)

    await user.click(await screen.findByRole('button', { name: 'Submit evaluation' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Submit evaluation' }))

    expect(await within(saveBar()).findByRole('alert')).toHaveTextContent('Before it can be submitted, the evaluation needs a score for every competency (1 missing).')
    expect(screen.getByRole('form', { name: 'Evaluation form' })).toBeInTheDocument()
    // Moving to another step without changes saves nothing and keeps the reason
    await user.click(stepLink(/Java and JVM/))
    await stepHeading('Java and JVM')
    expect(within(saveBar()).getByRole('alert')).toHaveTextContent('Before it can be submitted')
  })

  test('offers the latest version when the evaluation changed elsewhere just before the submission', async () => {
    const { calls } = evaluationBackend({
      evaluations: { [STARTED]: complete },
      override: (request) => (request.path.endsWith('/submit') ? staleVersionResponse() : undefined),
    })
    const { user } = renderApp(`/my-interviews/${STARTED}?step=summary`)

    await user.click(await screen.findByRole('button', { name: 'Submit evaluation' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Submit evaluation' }))

    expect(await within(saveBar()).findByRole('button', { name: 'Load the latest version' })).toBeInTheDocument()
    expect(calls().filter((call) => call.endsWith('/submit'))).toHaveLength(1)
  })

  test('shows a submitted evaluation read-only in every step, without any action', async () => {
    const { requests } = evaluationBackend({ evaluations: { [DONE]: submitted } })
    const { user } = renderApp(`/my-interviews/${DONE}`)

    const status = await screen.findByRole('region', { name: 'Your evaluation' })
    await waitFor(() => expect(status).toHaveTextContent('A submitted evaluation is final and cannot be changed.'))
    expect(status.querySelector('time[datetime="2026-12-19T10:30:00Z"]')).not.toBeNull()
    expect(stepLinks()[4]).toBe('5 Summary: submitted')
    await user.click(within(status).getByRole('link', { name: 'See it in the summary' }))
    expect(await screen.findByRole('table', { name: 'Your scores' })).toBeInTheDocument()
    expect(screen.queryByRole('form', { name: 'Evaluation form' })).not.toBeInTheDocument()
    expect(within(screen.getByRole('main')).queryByRole('button')).toBeNull()
    expect(requests).toHaveLength(1)
  })
})
