import { Link } from 'react-router'
import { DateTime } from '../../../shared/components/DateTime'
import styles from '../../../shared/styles/pages.module.css'
import { HIRING_DECISION_LABELS, type InterviewReport } from '../types'

/**
 * The report's "Hiring decision" (RPT H8): the decision with who recorded it, when and why; or that there is none yet,
 * with the way to record it for the interview's hiring managers. Printed with the report; the link is not.
 */
export function HiringDecisionSection({ report, hr }: { report: InterviewReport; hr: boolean }) {
  const decision = report.hiringDecision
  return (
    <section aria-labelledby="hiring-decision">
      <h2 id="hiring-decision">Hiring decision</h2>
      {decision ? (
        <>
          <p>
            <strong>{HIRING_DECISION_LABELS[decision.decision]}</strong>
          </p>
          <p className={styles.muted}>
            Recorded by {decision.decidedBy.firstName} {decision.decidedBy.lastName} on <DateTime value={decision.decidedAt} />
          </p>
          <p className={styles.multiline}>{decision.reason}</p>
        </>
      ) : (
        <>
          <p>
            No hiring decision yet.
            {hr && !report.canRecordDecision && " The interview's hiring managers record it."}
          </p>
          {report.canRecordDecision && (
            <p className="no-print">
              <Link to={`/reports/${report.interviewId}/decision`}>Record hiring decision</Link>
            </p>
          )}
        </>
      )}
    </section>
  )
}
