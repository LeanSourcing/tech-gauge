import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import { jsonResponse, problemResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { page, seniorityLevel, tokens } from '../../../test/fixtures'
import { renderApp } from '../../../test/renderApp'

function backend(list: (request: RecordedRequest) => Response) {
  const stub = stubFetch((request) =>
    request.path === '/api/v1/auth/refresh' ? jsonResponse(200, tokens()) : list(request),
  )
  return { listRequests: () => stub.requests.filter((request) => request.path === '/api/v1/seniority-levels') }
}

describe('SeniorityLevelListPage', () => {
  test('lists the levels', async () => {
    const { listRequests } = backend(() =>
      jsonResponse(200, page([seniorityLevel(), seniorityLevel({ id: 'b', code: 'LEAD', name: 'Lead', description: null, displayOrder: 4, active: false })])),
    )

    renderApp('/seniority-levels')

    const table = await screen.findByRole('table', { name: 'Seniority levels, 2 in total' })
    const rows = within(table).getAllByRole('row')
    expect(rows).toHaveLength(3)
    expect(rows[1]).toHaveTextContent('3SENIORSeniorWorks independentlyActive')
    expect(rows[2]).toHaveTextContent('4LEADLeadInactive')
    expect(listRequests()[0].query.toString()).toBe('page=0&size=20')
  })

  test('says when there are no levels', async () => {
    backend(() => jsonResponse(200, page([])))

    renderApp('/seniority-levels')

    expect(await screen.findByText('There are no seniority levels yet.')).toBeInTheDocument()
  })

  test('searches, filters and keeps both in the address', async () => {
    const { listRequests } = backend((request) =>
      jsonResponse(200, page(request.query.has('search') ? [] : [seniorityLevel()])),
    )
    const { user } = renderApp('/seniority-levels')

    await user.type(await screen.findByRole('searchbox', { name: 'Search' }), '  jun ')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    expect(await screen.findByText('No seniority levels match the search.')).toBeInTheDocument()
    await user.selectOptions(screen.getByRole('combobox', { name: 'Status' }), 'Inactive')

    await screen.findByText('No seniority levels match the search.')
    expect(listRequests().at(-1)?.query.toString()).toBe('search=jun&active=false&page=0&size=20')
  })

  test('moves between pages', async () => {
    const { listRequests } = backend((request) => {
      const number = Number(request.query.get('page'))
      return jsonResponse(200, page([seniorityLevel({ id: `level-${number}`, name: `Level ${number}` })], number, 2))
    })
    const { user } = renderApp('/seniority-levels')

    await screen.findByRole('rowheader', { name: 'Level 0' })
    await user.click(screen.getByRole('button', { name: 'Next' }))

    expect(await screen.findByRole('rowheader', { name: 'Level 1' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Pagination' })).toHaveTextContent('Page 2 of 2')
    expect(listRequests().at(-1)?.query.get('page')).toBe('1')
  })

  test('offers the first page when the page in the address does not exist', async () => {
    const { listRequests } = backend((request) =>
      request.query.get('page') === '0'
        ? jsonResponse(200, page([seniorityLevel()]))
        : jsonResponse(200, { content: [], page: 99, size: 20, totalElements: 1, totalPages: 1 }),
    )
    const { user } = renderApp('/seniority-levels?page=99')

    expect(await screen.findByText('This page does not exist.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Go to the first page' }))

    expect(await screen.findByRole('rowheader', { name: 'Senior' })).toBeInTheDocument()
    expect(listRequests().at(-1)?.query.get('page')).toBe('0')
  })

  test('ignores an unknown status in the address', async () => {
    const { listRequests } = backend(() => jsonResponse(200, page([seniorityLevel()])))

    renderApp('/seniority-levels?active=maybe')

    await screen.findByRole('rowheader', { name: 'Senior' })
    expect(listRequests()[0].query.has('active')).toBe(false)
    expect(screen.getByRole('combobox', { name: 'Status' })).toHaveValue('')
  })

  test('shows the search of the address when the address changes', async () => {
    const { listRequests } = backend(() => jsonResponse(200, page([seniorityLevel()])))
    const { user } = renderApp('/seniority-levels?search=sen')

    expect(await screen.findByRole('searchbox', { name: 'Search' })).toHaveValue('sen')
    await user.click(within(screen.getByRole('navigation', { name: 'Main' })).getByRole('link', { name: 'Seniority levels' }))

    await waitFor(() => expect(screen.getByRole('searchbox', { name: 'Search' })).toHaveValue(''))
    await waitFor(() => expect(listRequests().at(-1)?.query.has('search')).toBe(false))
  })

  test('shows a failure and loads again on request', async () => {
    let failing = true
    backend(() => (failing ? problemResponse(500, 'Internal error') : jsonResponse(200, page([seniorityLevel()]))))
    const { user } = renderApp('/seniority-levels')

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    failing = false
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('rowheader', { name: 'Senior' })).toBeInTheDocument()
  })
})
