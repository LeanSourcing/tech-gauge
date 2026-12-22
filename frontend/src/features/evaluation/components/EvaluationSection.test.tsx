import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import { jsonResponse, problemResponse, staleVersionResponse } from '../../../test/fetchStub'
import { renderApp } from '../../../test/renderApp'
import { DONE, STARTED, UPCOMING } from '../../interview/pages/workspaceTestBackend'
import type { InterviewWorkspace } from '../../interview/types'
import { scoreLabel, type Evaluation } from '../types'
import { emptyEvaluation, evaluationBackend } from './evaluationTestBackend'

const JAVA = 193
const DESIGN = 194
const LEADERSHIP = 195

/** A draft with Java scored and a start of the feedback, as the seeded one of Priya Nair (EVA V1). */
function draft(workspace: InterviewWorkspace): Evaluation {
  const empty = emptyEvaluation(workspace)
  return {
    ...empty,
    generalFeedback: 'Good start on the JVM questions.',
    scores: empty.scores.map((score) => (score.competencyId === JAVA ? { ...score, score: 4, evidence: 'Explained G1 regions.' } : score)),
    version: 1,
  }
}

/** A draft with everything that a submission needs. */
function complete(workspace: InterviewWorkspace): Evaluation {
  const empty = emptyEvaluation(workspace)
  return {
    ...empty,
    recommendation: 'YES',
    generalFeedback: 'Solid on Java, good design instincts.',
    strengths: 'Clear explanations.',
    weaknesses: null,
    scores: empty.scores.map((score, index) => ({ ...score, score: 3 + (index % 2), evidence: index === 0 ? 'Explained G1 regions.' : null })),
    version: 2,
  }
}

function beforeUnload(): boolean {
  const event = new Event('beforeunload', { cancelable: true })
  window.dispatchEvent(event)
  return event.defaultPrevented
}

async function section() {
  await screen.findByRole('heading', { name: /^Interview with/ })
  return screen.getByRole('region', { name: 'Your evaluation' })
}

async function evaluationForm() {
  return screen.findByRole('form', { name: 'Evaluation form' })
}

function scoreGroup(name: string) {
  return screen.getByRole('group', { name: `Score for ${name}` })
}

describe('before the evaluation', () => {
  test('says that the evaluation waits for HR to start the interview, and asks the backend nothing', async () => {
    const { requests } = evaluationBackend()
    renderApp(`/my-interviews/${UPCOMING}`)

    const region = await section()
    expect(region).toHaveTextContent('You can evaluate once HR starts the interview.')
    expect(within(region).queryByRole('button')).toBeNull()
    expect(requests).toHaveLength(0)
    expect(screen.getByRole('link', { name: 'Go to your evaluation' })).toHaveAttribute('href', '#your-evaluation')
  })

  test('starts an empty draft of an interview in progress', async () => {
    const { calls } = evaluationBackend()
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    const region = await section()
    await user.click(await within(region).findByRole('button', { name: 'Start evaluation' }))

    const form = await evaluationForm()
    expect(calls()).toEqual([`GET /api/v1/interviews/${STARTED}/evaluations/mine`, `POST /api/v1/interviews/${STARTED}/evaluations`])
    expect(within(form).getAllByRole('heading', { level: 3 }).map((heading) => heading.textContent)).toEqual(['Java and JVM', 'System Design', 'Leadership'])
    for (const name of ['Java and JVM', 'System Design', 'Leadership']) {
      expect(within(scoreGroup(name)).getByRole('radio', { name: 'No score yet' })).toBeChecked()
      expect(within(scoreGroup(name)).getAllByRole('radio').map((radio) => radio.getAttribute('value'))).toEqual(['', '1', '2', '3', '4', '5'])
      // With their meanings (requirements §4.8)
      expect(within(scoreGroup(name)).getAllByRole('radio').map((radio) => radio.parentElement?.textContent?.trim())).toEqual([
        'No score yet',
        '1 – Insufficient knowledge',
        '2 – Below expected level',
        '3 – Meets expected level',
        '4 – Above expected level',
        '5 – Excellent / expert level',
      ])
    }
    expect(within(form).getByText('Backend · weight 50% · mandatory, minimum score 3')).toBeInTheDocument()
    expect(within(form).getAllByText(/^Score each competency from 1/)).toHaveLength(1)
    expect(within(scoreGroup('Java and JVM')).getByRole('radio', { name: scoreLabel(3) })).not.toHaveAccessibleDescription()
    expect(screen.getByRole('combobox', { name: 'Recommendation' })).toHaveValue('')
    expect(screen.getByRole('textbox', { name: 'General feedback' })).toHaveAttribute('maxlength', '4000')
    expect(screen.getByRole('textbox', { name: 'Evidence for Java and JVM' })).toHaveAttribute('maxlength', '2000')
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
    const { calls } = backend
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await user.click(await within(await section()).findByRole('button', { name: 'Start evaluation' }))

    expect(await screen.findByRole('textbox', { name: 'General feedback' })).toHaveValue('From the other tab.')
    expect(calls().filter((call) => call.endsWith('/mine'))).toHaveLength(2)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getAllByRole('group', { name: /^Score for/ })).toHaveLength(3)
  })

  test("gives the backend's reason when a start is refused and no evaluation exists", async () => {
    evaluationBackend({
      override: (request) =>
        request.method === 'POST' ? problemResponse(409, 'An evaluation can be started once the interview is in progress.') : undefined,
    })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await user.click(await within(await section()).findByRole('button', { name: 'Start evaluation' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('An evaluation can be started once the interview is in progress.')
    expect(screen.getByRole('button', { name: 'Start evaluation' })).toBeEnabled()
  })

  test('says when starting fails, without the server\'s text', async () => {
    evaluationBackend({ override: (request) => (request.method === 'POST' ? problemResponse(500, 'Internal details') : undefined) })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await user.click(await within(await section()).findByRole('button', { name: 'Start evaluation' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.queryByText('Internal details')).not.toBeInTheDocument()
  })

  test('starts an evaluation of a completed interview, not saved yet', async () => {
    const { calls } = evaluationBackend()
    const { user } = renderApp(`/my-interviews/${DONE}`)

    await user.click(await within(await section()).findByRole('button', { name: 'Start evaluation' }))

    expect(await evaluationForm()).toHaveTextContent('Draft, not saved yet.')
    expect(calls()).toContain(`POST /api/v1/interviews/${DONE}/evaluations`)
  })

  test('says when the evaluation cannot be loaded, and loads it again', async () => {
    let failing = true
    evaluationBackend({
      evaluations: { [STARTED]: draft },
      override: (request) => (failing && request.path.endsWith('/mine') ? problemResponse(500, 'Internal details') : undefined),
    })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    const region = await section()
    expect(await within(region).findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.queryByText('Internal details')).not.toBeInTheDocument()
    failing = false
    await user.click(within(region).getByRole('button', { name: /try again/i }))

    expect(await screen.findByRole('textbox', { name: 'General feedback' })).toHaveValue('Good start on the JVM questions.')
  })
})

describe('the draft', () => {
  test('shows what was saved and saves the whole content, a cleared score included, with the version', async () => {
    const { requests, evaluations } = evaluationBackend({ evaluations: { [STARTED]: draft } })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await evaluationForm()
    expect(within(scoreGroup('Java and JVM')).getByRole('radio', { name: scoreLabel(4) })).toBeChecked()
    expect(screen.getByRole('textbox', { name: 'Evidence for Java and JVM' })).toHaveValue('Explained G1 regions.')
    expect(screen.getByText(/Only you can see it/)).toBeInTheDocument()

    await user.click(within(scoreGroup('Java and JVM')).getByRole('radio', { name: 'No score yet' }))
    await user.click(within(scoreGroup('System Design')).getByRole('radio', { name: scoreLabel(2) }))
    await user.type(screen.getByRole('textbox', { name: 'Evidence for System Design' }), '  No caching.  ')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Recommendation' }), 'Mixed')
    await user.type(screen.getByRole('textbox', { name: 'Weaknesses' }), 'Scaling.')
    expect(beforeUnload()).toBe(true)
    await user.click(screen.getByRole('button', { name: 'Save draft' }))

    await waitFor(() => expect(screen.getByText('Draft saved.')).toBeInTheDocument())
    const put = requests.find((request) => request.method === 'PUT')
    expect(put?.path).toBe('/api/v1/evaluations/9001')
    expect(put?.body).toEqual({
      recommendation: 'MIXED',
      generalFeedback: 'Good start on the JVM questions.',
      strengths: null,
      weaknesses: 'Scaling.',
      scores: [
        { competencyId: JAVA, score: null, evidence: 'Explained G1 regions.' },
        { competencyId: DESIGN, score: 2, evidence: 'No caching.' },
        { competencyId: LEADERSHIP, score: null, evidence: null },
      ],
      version: 1,
    })
    expect(evaluations.get(9001)?.version).toBe(2)
    // Shown as stored, and no longer unsaved
    expect(screen.getByRole('textbox', { name: 'Evidence for System Design' })).toHaveValue('No caching.')
    expect(beforeUnload()).toBe(false)

    await user.type(screen.getByRole('textbox', { name: 'Strengths' }), 'Calm.')
    expect(screen.queryByText('Draft saved.')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Save draft' }))
    await waitFor(() => expect(requests.filter((request) => request.method === 'PUT')).toHaveLength(2))
    expect((requests.filter((request) => request.method === 'PUT')[1].body as { version: number }).version).toBe(2)
  })

  test('does not warn before leaving without changes, and saving unchanged sends nothing', async () => {
    const { requests } = evaluationBackend({ evaluations: { [STARTED]: draft } })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await evaluationForm()
    expect(beforeUnload()).toBe(false)
    await user.click(screen.getByRole('button', { name: 'Save draft' }))

    await waitFor(() => expect(screen.getByText('Draft saved.')).toBeInTheDocument())
    expect(requests.filter((request) => request.method === 'PUT')).toHaveLength(0)
  })

  test('offers the latest version when the draft was saved elsewhere first', async () => {
    const { evaluations } = evaluationBackend({ evaluations: { [STARTED]: draft } })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await evaluationForm()
    const current = evaluations.get(9001) as Evaluation
    evaluations.set(9001, { ...current, generalFeedback: 'Saved in another tab.', version: 2 })
    await user.type(screen.getByRole('textbox', { name: 'Strengths' }), 'Calm.')
    await user.click(screen.getByRole('button', { name: 'Save draft' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Someone else changed this item while you were editing it.')
    await user.click(screen.getByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(screen.getByRole('textbox', { name: 'General feedback' })).toHaveValue('Saved in another tab.'))
    expect(screen.getByRole('textbox', { name: 'Strengths' })).toHaveValue('')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  test("shows the backend's field errors next to the competency they belong to", async () => {
    evaluationBackend({
      evaluations: { [STARTED]: draft },
      override: (request) =>
        request.method === 'PUT'
          ? problemResponse(400, 'Invalid request.', [
              { field: 'scores[1].evidence', message: 'must not contain control characters' },
              { field: 'weaknesses', message: 'size must be between 0 and 2000' },
            ])
          : undefined,
    })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await evaluationForm()
    await user.type(screen.getByRole('textbox', { name: 'Evidence for System Design' }), 'Text')
    await user.click(screen.getByRole('button', { name: 'Save draft' }))

    const evidence = screen.getByRole('textbox', { name: 'Evidence for System Design' })
    await waitFor(() => expect(evidence).toHaveAttribute('aria-invalid', 'true'))
    expect(evidence).toHaveAccessibleDescription(expect.stringContaining('must not contain control characters'))
    expect(screen.getByRole('textbox', { name: 'Weaknesses' })).toHaveAccessibleDescription(expect.stringContaining('size must be between 0 and 2000'))
    expect(screen.getByRole('textbox', { name: 'Evidence for Java and JVM' })).not.toHaveAttribute('aria-invalid')
    expect(screen.getByRole('alert')).toHaveTextContent('Your draft was not saved. Correct the marked fields and save again.')
    expect(screen.queryByText('Draft saved.')).not.toBeInTheDocument()
    expect(beforeUnload()).toBe(true)
  })
})

describe('submitting', () => {
  test('lists what is missing and sends nothing', async () => {
    const { requests } = evaluationBackend({ evaluations: { [STARTED]: draft } })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await evaluationForm()
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))

    const alert = await screen.findByRole('alert')
    expect(within(alert).getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      'a score for System Design',
      'a score for Leadership',
      'a recommendation',
    ])
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(requests.filter((request) => request.method !== 'GET')).toHaveLength(0)

    // The list follows the draft and disappears once it is complete
    await user.click(within(scoreGroup('System Design')).getByRole('radio', { name: scoreLabel(3) }))
    expect(within(alert).getAllByRole('listitem').map((item) => item.textContent)).toEqual(['a score for Leadership', 'a recommendation'])
    await user.click(within(scoreGroup('Leadership')).getByRole('radio', { name: scoreLabel(4) }))
    await user.selectOptions(screen.getByRole('combobox', { name: 'Recommendation' }), 'Yes')
    expect(screen.queryByText(/your evaluation needs/)).not.toBeInTheDocument()
  })

  test('asks to confirm; keeping on editing sends nothing', async () => {
    const { requests } = evaluationBackend({ evaluations: { [STARTED]: complete } })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await evaluationForm()
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))
    const dialog = await screen.findByRole('dialog', { name: 'Submit your evaluation?' })
    expect(dialog).toHaveTextContent('A submitted evaluation is final: you cannot change it afterwards. HR will see it.')
    expect(dialog).not.toHaveTextContent('unsaved')
    await user.click(within(dialog).getByRole('button', { name: 'Keep editing' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(requests.filter((request) => request.method !== 'GET')).toHaveLength(0)
  })

  test('saves unsaved changes first, then submits with the new version and shows the evaluation read-only', async () => {
    const { calls, requests } = evaluationBackend({ evaluations: { [DONE]: complete } })
    const { user } = renderApp(`/my-interviews/${DONE}`)

    await evaluationForm()
    await user.click(within(scoreGroup('Leadership')).getByRole('radio', { name: scoreLabel(5) }))
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))
    const dialog = await screen.findByRole('dialog')
    expect(dialog).toHaveTextContent('Your unsaved changes are saved first.')
    await user.click(within(dialog).getByRole('button', { name: 'Submit evaluation' }))

    const scores = await screen.findByRole('table', { name: 'Your scores' })
    expect(calls().slice(1)).toEqual(['PUT /api/v1/evaluations/9001', 'POST /api/v1/evaluations/9001/submit'])
    expect(requests[2].body).toEqual({ version: 3 })
    expect(within(scores).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
      'Java and JVM3Explained G1 regions.',
      'System Design4None',
      'Leadership5None',
    ])
    const region = screen.getByRole('region', { name: 'Your evaluation' })
    expect(region).toHaveTextContent('A submitted evaluation is final and cannot be changed.')
    expect(screen.getByText('Recommendation').nextElementSibling).toHaveTextContent('Yes')
    expect(screen.getByText('Weaknesses').nextElementSibling).toHaveTextContent('None')
    expect(within(region).queryByRole('button')).toBeNull()
    expect(within(region).queryByRole('textbox')).toBeNull()
    await waitFor(() => expect(within(region).getByRole('status')).toHaveTextContent('Evaluation submitted.'))
    expect(screen.getByRole('heading', { name: 'Your evaluation' })).toHaveFocus()
    expect(beforeUnload()).toBe(false)
  })

  test('submits nothing when saving the changes fails', async () => {
    const { calls } = evaluationBackend({
      evaluations: { [STARTED]: complete },
      override: (request) => (request.method === 'PUT' ? staleVersionResponse() : undefined),
    })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await evaluationForm()
    await user.type(screen.getByRole('textbox', { name: 'Strengths' }), ' More.')
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Submit evaluation' }))

    expect(await screen.findByRole('button', { name: 'Load the latest version' })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(calls().filter((call) => call.endsWith('/submit'))).toHaveLength(0)
  })

  test("shows the backend's reason when it refuses the submission, and keeps the form", async () => {
    evaluationBackend({
      evaluations: { [STARTED]: complete },
      override: (request) =>
        request.path.endsWith('/submit')
          ? problemResponse(409, 'Before it can be submitted, the evaluation needs a score for every competency (1 missing). Save them first.')
          : undefined,
    })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await evaluationForm()
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Submit evaluation' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Before it can be submitted, the evaluation needs a score for every competency (1 missing).')
    expect(screen.getByRole('form', { name: 'Evaluation form' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save draft' })).toBeEnabled()
  })

  test('offers the latest version when the evaluation changed elsewhere just before the submission', async () => {
    const { calls } = evaluationBackend({
      evaluations: { [STARTED]: complete },
      override: (request) => (request.path.endsWith('/submit') ? staleVersionResponse() : undefined),
    })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await evaluationForm()
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Submit evaluation' }))

    expect(await screen.findByRole('button', { name: 'Load the latest version' })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(calls().filter((call) => call.endsWith('/submit'))).toHaveLength(1)
  })

  test('shows the field errors of the save before the submission, and submits nothing', async () => {
    const { calls } = evaluationBackend({ evaluations: { [STARTED]: complete } })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await evaluationForm()
    // Past the length the field allows when typed, as a paste into an older browser could be
    const strengths = screen.getByRole('textbox', { name: 'Strengths' })
    strengths.removeAttribute('maxlength')
    await user.click(strengths)
    await user.paste('x'.repeat(2001))
    await user.click(screen.getByRole('button', { name: 'Submit evaluation' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Submit evaluation' }))

    await waitFor(() => expect(strengths).toHaveAttribute('aria-invalid', 'true'))
    expect(strengths).toHaveAccessibleDescription(expect.stringContaining('size must be between 0 and 2000'))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(calls().filter((call) => call.endsWith('/submit'))).toHaveLength(0)
  })

  test('says when the evaluation is no longer available, for example after the interview was cancelled', async () => {
    evaluationBackend({
      evaluations: { [STARTED]: complete },
      override: (request) => (request.method === 'PUT' ? problemResponse(404, 'Evaluation 9001 was not found.') : undefined),
    })
    const { user } = renderApp(`/my-interviews/${STARTED}`)

    await evaluationForm()
    await user.type(screen.getByRole('textbox', { name: 'Weaknesses' }), 'Scaling.')
    await user.click(screen.getByRole('button', { name: 'Save draft' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('This evaluation is no longer available to you, for example because the interview was cancelled.')
    expect(screen.queryByText(/9001/)).not.toBeInTheDocument()
    expect(beforeUnload()).toBe(true)
  })

  test('shows a submitted evaluation read-only, without any action', async () => {
    const { requests } = evaluationBackend({
      evaluations: { [DONE]: (workspace) => ({ ...complete(workspace), status: 'SUBMITTED', submittedAt: '2026-12-19T10:30:00Z', version: 3 }) },
    })
    renderApp(`/my-interviews/${DONE}`)

    expect(await screen.findByRole('table', { name: 'Your scores' })).toBeInTheDocument()
    const region = screen.getByRole('region', { name: 'Your evaluation' })
    expect(region.querySelector('time[datetime="2026-12-19T10:30:00Z"]')).not.toBeNull()
    expect(within(region).queryByRole('button')).toBeNull()
    expect(screen.queryByRole('form', { name: 'Evaluation form' })).not.toBeInTheDocument()
    expect(requests).toHaveLength(1)
  })
})
