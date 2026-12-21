import { Link } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { PagedList } from '../../../shared/components/PagedList'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { useListParams } from '../../../shared/hooks/useListParams'
import { getQuestion, listQuestionVersions } from '../api'
import { DateTime } from '../../../shared/components/DateTime'

const NO_FILTERS = {}

/** Technical administrators only: the content versions of a question, newest first. Versions never change. */
export function QuestionVersionsPage() {
  const id = useIdParam()
  const list = useListParams(NO_FILTERS)
  const question = useAsync((signal) => getQuestion(id, signal), id)
  const versions = useAsync((signal) => listQuestionVersions(id, list.page, signal), `${id}:${list.page}`)
  const current = question.data?.currentVersionNumber

  return (
    <>
      <p>
        <Link to={`/questions/${id}`}>Back to the question</Link>
      </p>
      <h1 tabIndex={-1}>Versions{question.data ? ` of ${question.data.title}` : ''}</h1>
      {/* When the question does not exist, the history fails too; one message is enough */}
      {question.status === 'error' && versions.status !== 'error' && (
        <ErrorState error={question.error} onRetry={question.reload} />
      )}
      <PagedList
        result={versions}
        label="versions"
        filtered={false}
        emptyMessage="The question has no versions."
        noMatchMessage="The question has no versions."
        onPage={list.goToPage}
      >
        {(page) => (
          <table aria-busy={versions.status === 'loading'}>
            <caption className="visually-hidden">Versions, newest first, {page.totalElements} in total</caption>
            <thead>
              <tr>
                <th scope="col">Version</th>
                <th scope="col">Created</th>
                <th scope="col">Current</th>
              </tr>
            </thead>
            <tbody>
              {page.content.map((version) => (
                <tr key={version.id}>
                  <th scope="row">
                    <Link to={String(version.id)}>Version {version.versionNumber}</Link>
                  </th>
                  <td>
                    <DateTime value={version.createdAt} />
                  </td>
                  <td>
                    {version.versionNumber === current ? 'Current' : <span className="visually-hidden">Earlier version</span>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </PagedList>
    </>
  )
}
