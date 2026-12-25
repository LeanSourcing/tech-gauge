import { Route, Routes } from 'react-router'
import { AuditLogPage } from '../features/audit/pages/AuditLogPage'
import { ChangePasswordPage } from '../features/auth/pages/ChangePasswordPage'
import { LoginPage } from '../features/auth/pages/LoginPage'
import { APPLICATION_ROLES } from '../features/auth/types'
import { ApplicationCreatePage } from '../features/candidate/pages/ApplicationCreatePage'
import { ApplicationEditPage } from '../features/candidate/pages/ApplicationEditPage'
import { CandidateCreatePage } from '../features/candidate/pages/CandidateCreatePage'
import { CandidateDetailsPage } from '../features/candidate/pages/CandidateDetailsPage'
import { CandidateEditPage } from '../features/candidate/pages/CandidateEditPage'
import { CandidateListPage } from '../features/candidate/pages/CandidateListPage'
import { CompetencyCreatePage } from '../features/competency/pages/CompetencyCreatePage'
import { CompetencyDetailsPage } from '../features/competency/pages/CompetencyDetailsPage'
import { CompetencyEditPage } from '../features/competency/pages/CompetencyEditPage'
import { CompetencyListPage } from '../features/competency/pages/CompetencyListPage'
import { EngineeringRoleCreatePage } from '../features/engineeringrole/pages/EngineeringRoleCreatePage'
import { EngineeringRoleDetailsPage } from '../features/engineeringrole/pages/EngineeringRoleDetailsPage'
import { EngineeringRoleEditPage } from '../features/engineeringrole/pages/EngineeringRoleEditPage'
import { EngineeringRoleListPage } from '../features/engineeringrole/pages/EngineeringRoleListPage'
import { RoleCompetenciesPage } from '../features/engineeringrole/pages/RoleCompetenciesPage'
import { InterviewCreatePage } from '../features/interview/pages/InterviewCreatePage'
import { InterviewDetailsPage } from '../features/interview/pages/InterviewDetailsPage'
import { InterviewEditPage } from '../features/interview/pages/InterviewEditPage'
import { InterviewersPage } from '../features/interview/pages/InterviewersPage'
import { HiringManagersPage } from '../features/interview/pages/HiringManagersPage'
import { ReportListPage } from '../features/reporting/pages/ReportListPage'
import { RecordDecisionPage } from '../features/reporting/pages/RecordDecisionPage'
import { ReportPage } from '../features/reporting/pages/ReportPage'
import { InterviewWorkspacePage } from '../features/interview/pages/InterviewWorkspacePage'
import { MyInterviewsPage } from '../features/interview/pages/MyInterviewsPage'
import { InterviewListPage } from '../features/interview/pages/InterviewListPage'
import { CompetencyQuestions } from '../features/questionbank/components/CompetencyQuestions'
import { QuestionCreatePage } from '../features/questionbank/pages/QuestionCreatePage'
import { QuestionDetailsPage } from '../features/questionbank/pages/QuestionDetailsPage'
import { QuestionEditPage } from '../features/questionbank/pages/QuestionEditPage'
import { QuestionListPage } from '../features/questionbank/pages/QuestionListPage'
import { QuestionVersionCreatePage } from '../features/questionbank/pages/QuestionVersionCreatePage'
import { QuestionVersionPage } from '../features/questionbank/pages/QuestionVersionPage'
import { QuestionVersionsPage } from '../features/questionbank/pages/QuestionVersionsPage'
import { SeniorityLevelCreatePage } from '../features/seniority/pages/SeniorityLevelCreatePage'
import { SeniorityLevelDetailsPage } from '../features/seniority/pages/SeniorityLevelDetailsPage'
import { SeniorityLevelEditPage } from '../features/seniority/pages/SeniorityLevelEditPage'
import { SeniorityLevelListPage } from '../features/seniority/pages/SeniorityLevelListPage'
import { InterviewTemplateCreatePage } from '../features/template/pages/InterviewTemplateCreatePage'
import { InterviewTemplateDetailsPage } from '../features/template/pages/InterviewTemplateDetailsPage'
import { InterviewTemplateEditPage } from '../features/template/pages/InterviewTemplateEditPage'
import { TemplateCompetenciesPage } from '../features/template/pages/TemplateCompetenciesPage'
import { TemplateQuestionsPage } from '../features/template/pages/TemplateQuestionsPage'
import { InterviewTemplateListPage } from '../features/template/pages/InterviewTemplateListPage'
import { AppLayout } from './AppLayout'
import { HomePage } from './pages/HomePage'
import { NotFoundPage } from './pages/NotFoundPage'
import { RequireAuth } from './RequireAuth'
import { RequireRole } from './RequireRole'

/**
 * The competency details show the competency's questions: the app connects the two features. The key starts the
 * section afresh for each competency, so that another competency's questions are never shown while they load.
 */
function competencyQuestions(competencyId: number) {
  return <CompetencyQuestions key={competencyId} competencyId={competencyId} />
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<RequireAuth />}>
        <Route element={<AppLayout />}>
          <Route index element={<HomePage />} />
          <Route path="change-password" element={<ChangePasswordPage />} />
          <Route element={<RequireRole roles={APPLICATION_ROLES} />}>
            <Route path="seniority-levels" element={<SeniorityLevelListPage />} />
            <Route path="seniority-levels/:id" element={<SeniorityLevelDetailsPage />} />
            <Route path="competencies" element={<CompetencyListPage />} />
            <Route path="engineering-roles" element={<EngineeringRoleListPage />} />
            <Route path="engineering-roles/:id" element={<EngineeringRoleDetailsPage />} />
          </Route>
          <Route element={<RequireRole roles={['TECHNICAL_ADMIN']} />}>
            <Route path="seniority-levels/new" element={<SeniorityLevelCreatePage />} />
            <Route path="seniority-levels/:id/edit" element={<SeniorityLevelEditPage />} />
            <Route path="competencies/new" element={<CompetencyCreatePage />} />
            {/* The details contain the evaluation criteria, which only technical administrators may see */}
            <Route path="competencies/:id" element={<CompetencyDetailsPage renderRelated={competencyQuestions} />} />
            <Route path="competencies/:id/edit" element={<CompetencyEditPage />} />
            <Route path="engineering-roles/new" element={<EngineeringRoleCreatePage />} />
            <Route path="engineering-roles/:id/edit" element={<EngineeringRoleEditPage />} />
            <Route path="engineering-roles/:id/competencies" element={<RoleCompetenciesPage />} />
            {/* Questions contain expected answers and rubrics */}
            <Route path="questions" element={<QuestionListPage />} />
            <Route path="questions/new" element={<QuestionCreatePage />} />
            <Route path="questions/:id" element={<QuestionDetailsPage />} />
            <Route path="questions/:id/edit" element={<QuestionEditPage />} />
            <Route path="questions/:id/versions" element={<QuestionVersionsPage />} />
            <Route path="questions/:id/versions/new" element={<QuestionVersionCreatePage />} />
            <Route path="questions/:id/versions/:versionId" element={<QuestionVersionPage />} />
            <Route path="interview-templates" element={<InterviewTemplateListPage />} />
            <Route path="interview-templates/new" element={<InterviewTemplateCreatePage />} />
            <Route path="interview-templates/:id" element={<InterviewTemplateDetailsPage />} />
            <Route path="interview-templates/:id/edit" element={<InterviewTemplateEditPage />} />
            <Route path="interview-templates/:id/competencies" element={<TemplateCompetenciesPage />} />
            <Route path="interview-templates/:id/questions" element={<TemplateQuestionsPage />} />
            <Route path="audit-log" element={<AuditLogPage />} />
          </Route>
          {/* Candidates contain personal data: HR only (CAN C4) */}
          <Route element={<RequireRole roles={['HR']} />}>
            <Route path="candidates" element={<CandidateListPage />} />
            <Route path="candidates/new" element={<CandidateCreatePage />} />
            <Route path="candidates/:id" element={<CandidateDetailsPage />} />
            <Route path="candidates/:id/edit" element={<CandidateEditPage />} />
            <Route path="candidates/:id/applications/new" element={<ApplicationCreatePage />} />
            <Route path="candidates/:id/applications/:applicationId/edit" element={<ApplicationEditPage />} />
            {/* Interviews name the candidate; interviewers get their own screens (INT-10) */}
            <Route path="interviews" element={<InterviewListPage />} />
            <Route path="interviews/:id" element={<InterviewDetailsPage />} />
            <Route path="interviews/:id/edit" element={<InterviewEditPage />} />
            <Route path="interviews/:id/interviewers" element={<InterviewersPage />} />
            <Route path="interviews/:id/hiring-managers" element={<HiringManagersPage />} />
            {/* Under the candidate: the address names the candidate and the application (I34) */}
            <Route path="candidates/:id/applications/:applicationId/interviews/new" element={<InterviewCreatePage />} />
          </Route>
          {/* The interviews assigned to the user, with expected answers and rubrics (I44) */}
          <Route element={<RequireRole roles={['INTERVIEWER']} />}>
            <Route path="my-interviews" element={<MyInterviewsPage />} />
            <Route path="my-interviews/:id" element={<InterviewWorkspacePage />} />
          </Route>
          {/* An interview's report: HR for any interview, a hiring manager for their interviews (RPT P5) */}
          <Route element={<RequireRole roles={['HR', 'HIRING_MANAGER']} />}>
            <Route path="reports/:id" element={<ReportPage />} />
          </Route>
          {/* The hiring manager's own reports; HR reaches a report from the interview */}
          <Route element={<RequireRole roles={['HIRING_MANAGER']} />}>
            <Route path="reports" element={<ReportListPage />} />
            {/* Recording the final hiring decision: the backend lets only the interview's hiring managers (RPT H2) */}
            <Route path="reports/:id/decision" element={<RecordDecisionPage />} />
          </Route>
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Route>
    </Routes>
  )
}
