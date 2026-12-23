package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The development data (changesets 007, 008, 010, 012, 014 and 016, context "seed", turned on by the local profile). This
 * context has its own database container, so the data never reaches the other tests. The changesets are also rolled
 * back and applied again.
 */
@SpringBootTest(properties = {"spring.liquibase.contexts=main,seed", "spring.liquibase.test-rollback-on-update=true"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DevelopmentSeedTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void seedsActiveSeniorityLevelsCompetenciesAndRoles() {
        assertThat(jdbcTemplate.queryForList("select code from seniority_level where active order by display_order",
                String.class)).containsExactly("JUNIOR", "MEDIOR", "SENIOR", "LEAD", "PRINCIPAL");
        assertThat(jdbcTemplate.queryForList("select name from competency where active order by name", String.class))
                .containsExactly("Cloud and DevOps", "Concurrency", "Database Design", "Distributed Systems",
                        "Java and JVM", "Leadership", "Security", "Spring Framework", "System Design");
        assertThat(jdbcTemplate.queryForList("select name from engineering_role where active order by name",
                String.class)).containsExactly("Senior Full-Stack Developer", "Senior Software Developer",
                        "Software Architect", "Technical Lead");
    }

    @Test
    void everyActiveRoleMeetsTheRulesOfTheService() {
        // An active role's weights total 100 (EngineeringRoleService.REQUIRED_TOTAL_WEIGHT)
        List<Integer> totals = jdbcTemplate.queryForList("""
                select sum(rc.weight) from engineering_role r
                join engineering_role_competency rc on rc.engineering_role_id = r.id
                where r.active group by r.id
                """, Integer.class);
        assertThat(totals).hasSize(4).containsOnly(100);
        // Each role has at least one mandatory competency with a minimum score, and uses only active data
        assertThat(jdbcTemplate.queryForObject("""
                select count(distinct engineering_role_id) from engineering_role_competency
                where mandatory and minimum_score is not null
                """, Integer.class)).isEqualTo(4);
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from engineering_role_competency rc
                join competency c on c.id = rc.competency_id
                join engineering_role r on r.id = rc.engineering_role_id
                join seniority_level s on s.id = r.seniority_level_id
                where not (c.active and s.active)
                """, Integer.class)).isZero();
    }

    @Test
    void rowsCreatedAfterTheSeedAreNumberedAfterIt() {
        // The seed leaves the numbering to the identity columns, so a new row does not collide with a seeded one
        Long highest = jdbcTemplate.queryForObject("select max(id) from seniority_level", Long.class);
        Long id = jdbcTemplate.queryForObject("""
                insert into seniority_level (code, name, display_order, active, version, created_at, updated_at)
                values ('EXTRA', 'Extra', 6, false, 0, now(), now())
                returning id
                """, Long.class);
        try {
            assertThat(id).isGreaterThan(highest);
        } finally {
            jdbcTemplate.update("delete from seniority_level where id = ?", id);
        }
    }

    @Test
    void seedsTwoQuestionsForEveryCompetency() {
        assertThat(jdbcTemplate.queryForList("""
                select count(q.id) from competency c left join question q on q.competency_id = c.id
                where c.active group by c.id
                """, Integer.class)).hasSize(9).containsOnly(2);
        assertThat(jdbcTemplate.queryForList(
                "select status || ' ' || count(*) from question group by status order by status", String.class))
                .containsExactly("ACTIVE 15", "ARCHIVED 1", "DRAFT 2");
        assertThat(jdbcTemplate.queryForList("select distinct difficulty from question", String.class))
                .containsExactlyInAnyOrder("BASIC", "INTERMEDIATE", "ADVANCED", "EXPERT");
    }

    @Test
    void seedsEveryIntendedRow() {
        // The seed joins on titles and codes, so a typo would drop rows without an error: count them all
        assertThat(jdbcTemplate.queryForObject("""
                select (select count(*) from question) || ' ' || (select count(*) from question_seniority_level)
                    || ' ' || (select count(*) from question_tag) || ' ' || (select count(*) from question_version)
                    || ' ' || (select count(*) from question_version_follow_up)
                """, String.class)).isEqualTo("18 37 45 19 21");
        // Every current version has at least one follow-up question
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from question q
                join question_version v on v.question_id = q.id and v.version_number = q.current_version_number
                where not exists (select 1 from question_version_follow_up f where f.question_version_id = v.id)
                """, Integer.class)).isZero();
    }

    @Test
    void everySeededQuestionIsComplete() {
        // Each question has a seniority level, a tag, and one version per number up to its current one
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from question q
                where not exists (select 1 from question_seniority_level l where l.question_id = q.id)
                   or not exists (select 1 from question_tag t where t.question_id = q.id)
                   or (select count(*) from question_version v where v.question_id = q.id) <> q.current_version_number
                   or not exists (select 1 from question_version v
                                  where v.question_id = q.id and v.version_number = q.current_version_number)
                """, Integer.class)).isZero();
        // Row versions as QuestionService leaves them: a question starts as a draft with version 0, and each status
        // change and each added version adds 1. The seed's path is draft, then active, then (if archived) archived.
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from question
                where version <> current_version_number - 1
                    + case status when 'DRAFT' then 0 when 'ACTIVE' then 1 else 2 end
                   or updated_at < created_at
                   or (status = 'ARCHIVED' and updated_at = created_at)
                """, Integer.class)).isZero();
        // One question has a history of two versions
        assertThat(jdbcTemplate.queryForList("select title from question where current_version_number > 1",
                String.class)).containsExactly("How G1 garbage collection works");
    }

    @Test
    void questionsAreReadableThroughTheApi() throws Exception {
        Long question = jdbcTemplate.queryForObject(
                "select id from question where title = 'How G1 garbage collection works'", Long.class);

        mockMvc.perform(get("/api/v1/questions/" + question).with(user("test").roles("TECHNICAL_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competency.name").value("Java and JVM"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.seniorityLevels.length()").value(2))
                .andExpect(jsonPath("$.currentVersionNumber").value(2))
                .andExpect(jsonPath("$.currentVersion.versionNumber").value(2))
                .andExpect(jsonPath("$.currentVersion.rubric.score5").exists())
                .andExpect(jsonPath("$.currentVersion.followUpQuestions.length()").value(2));
    }

    @Test
    void rolesAreReadableThroughTheApi() throws Exception {
        Long architect = jdbcTemplate.queryForObject(
                "select id from engineering_role where name = 'Software Architect'", Long.class);

        mockMvc.perform(get("/api/v1/engineering-roles/" + architect).with(user("test").roles("TECHNICAL_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Software Architect"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.competencies.length()").value(6))
                .andExpect(jsonPath("$.competencies[0].competency.name").value("System Design"));
    }

    @Test
    void seedsTheThreeExampleTemplates() {
        assertThat(jdbcTemplate.queryForList("""
                select t.name || ' ' || r.name || ' ' || t.duration_minutes || ' ' || t.status
                from interview_template t join engineering_role r on r.id = t.engineering_role_id
                order by t.duration_minutes
                """, String.class)).containsExactly(
                        "Technical Screening Senior Software Developer 30 ACTIVE",
                        "Senior Developer Senior Software Developer 60 ACTIVE",
                        "Architecture Interview Software Architect 90 DRAFT");
        // The seed joins on names and titles, so a typo would drop rows without an error: count them all
        assertThat(jdbcTemplate.queryForObject("""
                select (select count(*) from interview_template) || ' '
                    || (select count(*) from interview_template_competency) || ' '
                    || (select count(*) from interview_template_question)
                """, String.class)).isEqualTo("3 15 14");
    }

    @Test
    void seededTemplatesMeetTheRulesOfTheService() {
        // Weights total 100, only active questions of one of the template's competencies, and updated after created
        assertThat(jdbcTemplate.queryForList("""
                select sum(weight) from interview_template_competency group by interview_template_id
                """, Integer.class)).hasSize(3).containsOnly(100);
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from interview_template_question tq
                join question q on q.id = tq.question_id
                where q.status <> 'ACTIVE'
                   or not exists (select 1 from interview_template_competency tc
                                  where tc.interview_template_id = tq.interview_template_id
                                    and tc.competency_id = q.competency_id)
                """, Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from interview_template where updated_at < created_at", Integer.class)).isZero();
        // Each pinned question version existed when its template was created
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from interview_template_question tq
                join interview_template t on t.id = tq.interview_template_id
                join question_version v on v.id = tq.question_version_id
                where v.created_at > t.created_at
                """, Integer.class)).isZero();
        // Row versions as InterviewTemplateService leaves them: 0 when created, plus 1 for each replaced list and for
        // the activation. Senior Developer and Architecture Interview keep the competencies copied from their roles.
        assertThat(jdbcTemplate.queryForList(
                "select name || ' ' || version from interview_template order by name", String.class))
                .containsExactly("Architecture Interview 1", "Senior Developer 2", "Technical Screening 3");
        // Every competency of an active template has a question; the draft lacks one only for Leadership
        assertThat(jdbcTemplate.queryForList("""
                select t.status || ' ' || c.name from interview_template t
                join interview_template_competency tc on tc.interview_template_id = t.id
                join competency c on c.id = tc.competency_id
                where not exists (select 1 from interview_template_question tq join question q on q.id = tq.question_id
                                  where tq.interview_template_id = t.id and q.competency_id = tc.competency_id)
                """, String.class)).containsExactly("DRAFT Leadership");
    }

    @Test
    void templatesBuiltFromARoleKeepItsCompetencies() {
        // Same competencies, weights, mandatory flags, minimum scores and order as the role, in both directions
        assertThat(jdbcTemplate.queryForObject("""
                with template_rows as (
                    select t.name, tc.competency_id, tc.weight, tc.mandatory, tc.minimum_score, tc.display_order
                    from interview_template t
                    join interview_template_competency tc on tc.interview_template_id = t.id
                    where t.name in ('Senior Developer', 'Architecture Interview')),
                role_rows as (
                    select t.name, rc.competency_id, rc.weight, rc.mandatory, rc.minimum_score, rc.display_order
                    from interview_template t
                    join engineering_role_competency rc on rc.engineering_role_id = t.engineering_role_id
                    where t.name in ('Senior Developer', 'Architecture Interview'))
                select (select count(*) from (select * from template_rows except select * from role_rows) a)
                    + (select count(*) from (select * from role_rows except select * from template_rows) b)
                """, Integer.class)).isZero();
    }

    @Test
    void templatesAreReadableThroughTheApi() throws Exception {
        mockMvc.perform(get("/api/v1/interview-templates/" + templateId("Senior Developer"))
                        .with(user("test").roles("TECHNICAL_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.seniorityLevel.code").value("SENIOR"))
                .andExpect(jsonPath("$.totalWeight").value(100))
                .andExpect(jsonPath("$.totalAllocatedMinutes").value(60))
                .andExpect(jsonPath("$.activationIssues").isEmpty())
                .andExpect(jsonPath("$.questions.length()").value(6))
                .andExpect(jsonPath("$.questions[0].title").value("How G1 garbage collection works"))
                .andExpect(jsonPath("$.questions[0].versionNumber").value(1))
                .andExpect(jsonPath("$.questions[0].currentVersionNumber").value(2))
                .andExpect(jsonPath("$.questions[0].newerVersionAvailable").value(true));
        mockMvc.perform(get("/api/v1/interview-templates/" + templateId("Technical Screening"))
                        .with(user("test").roles("TECHNICAL_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAllocatedMinutes").value(30))
                .andExpect(jsonPath("$.activationIssues").isEmpty());
        mockMvc.perform(get("/api/v1/interview-templates/" + templateId("Architecture Interview"))
                        .with(user("test").roles("TECHNICAL_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.activationIssues").value(contains("the competency Leadership has no questions")));
        mockMvc.perform(get("/api/v1/interview-templates?status=ACTIVE").with(user("test").roles("TECHNICAL_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name").value(contains("Senior Developer", "Technical Screening")));
    }

    @Test
    void templateDetailsNeverContainTheQuestionsContent() throws Exception {
        for (String name : List.of("Technical Screening", "Senior Developer", "Architecture Interview")) {
            String body = mockMvc.perform(get("/api/v1/interview-templates/" + templateId(name))
                            .with(user("test").roles("TECHNICAL_ADMIN")))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            List<Object> values = JsonPath.read(body, "$..*");
            // Every text, expected answer and rubric level of every version of the template's questions
            List<String> content = jdbcTemplate.queryForList("""
                    select unnest(array[v.question_text, v.expected_answer, v.rubric_score_1, v.rubric_score_2,
                        v.rubric_score_3, v.rubric_score_4, v.rubric_score_5])
                    from interview_template_question tq
                    join question_version v on v.question_id = tq.question_id
                    where tq.interview_template_id = ?
                    """, String.class, templateId(name));
            assertThat(content).isNotEmpty();
            assertThat(values).as(name).doesNotContainAnyElementsOf(content);
        }
    }

    @Test
    void seedsTheFiveExampleCandidatesWithEveryStatusAndRole() {
        assertThat(jdbcTemplate.queryForList("select full_name || ' ' || email from candidate order by full_name",
                String.class)).containsExactly(
                        "Aisha Rahman aisha.rahman@example.com",
                        "Emma Clarke emma.clarke@example.com",
                        "Lukas Novak lukas.novak@example.com",
                        "Maria Jensen maria.jensen@example.com",
                        "Tomás Silva tomas.silva@example.com");
        // The seed joins on emails and role names, so a typo would drop rows without an error: count them all
        assertThat(jdbcTemplate.queryForObject("select count(*) from candidate_application", Integer.class))
                .isEqualTo(7);
        assertThat(jdbcTemplate.queryForList("select distinct status from candidate_application order by status",
                String.class)).containsExactly("HIRED", "IN_PROCESS", "NEW", "ON_HOLD", "REJECTED", "WITHDRAWN");
        assertThat(jdbcTemplate.queryForObject("""
                select count(distinct engineering_role_id) = (select count(*) from engineering_role where active)
                from candidate_application
                """, Boolean.class)).isTrue();
    }

    @Test
    void seededCandidatesMeetTheRulesOfTheService() {
        // Applications for active roles, dated from 2000 to today, created before they last changed
        assertThat(jdbcTemplate.queryForList("""
                select c.full_name || ' ' || r.name from candidate_application a
                join candidate c on c.id = a.candidate_id
                join engineering_role r on r.id = a.engineering_role_id
                where not r.active or a.applied_on < date '2000-01-01' or a.applied_on > current_date
                    or a.created_at > a.updated_at
                """, String.class)).isEmpty();
        // Lowercase emails; created before the first application, last changed with the latest application change
        assertThat(jdbcTemplate.queryForList("""
                select c.full_name from candidate c join candidate_application a on a.candidate_id = c.id
                group by c.id, c.full_name, c.email, c.created_at, c.updated_at
                having c.email <> lower(c.email) or c.created_at > min(a.created_at)
                    or abs(extract(epoch from c.updated_at - max(a.updated_at))) > 60
                """, String.class)).isEmpty();
        // 0 when created, plus 1 for each application added and each status change, along the paths of changeset
        // 012: HIRED and ON_HOLD through IN_PROCESS, the other statuses directly from NEW
        assertThat(jdbcTemplate.queryForList("""
                select c.full_name || ' ' || c.version || ' ' || sum(1 + case a.status when 'NEW' then 0
                    when 'HIRED' then 2 when 'ON_HOLD' then 2 else 1 end)
                from candidate c join candidate_application a on a.candidate_id = c.id
                group by c.id, c.full_name, c.version
                order by c.full_name
                """, String.class)).containsExactly(
                        "Aisha Rahman 3 3", "Emma Clarke 3 3", "Lukas Novak 3 3", "Maria Jensen 2 2", "Tomás Silva 3 3");
    }

    @Test
    void candidatesAreReadableThroughTheApiByHr() throws Exception {
        mockMvc.perform(get("/api/v1/candidates").with(user("test").roles("HR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].fullName").value(contains(
                        "Aisha Rahman", "Emma Clarke", "Lukas Novak", "Maria Jensen", "Tomás Silva")))
                .andExpect(jsonPath("$.content[0].internalNotes").doesNotExist())
                .andExpect(jsonPath("$.content[1].applications[*].status").value(contains("NEW", "WITHDRAWN")));
        mockMvc.perform(get("/api/v1/candidates/" + candidateId("maria.jensen@example.com"))
                        .with(user("test").roles("HR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.internalNotes")
                        .value("Referred by an employee. Prefers interviews in the morning."))
                .andExpect(jsonPath("$.applications[0].engineeringRole.name").value("Senior Software Developer"))
                .andExpect(jsonPath("$.applications[0].status").value("IN_PROCESS"));
        mockMvc.perform(get("/api/v1/candidates?applicationStatus=NEW").with(user("test").roles("HR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].fullName").value(contains("Emma Clarke", "Tomás Silva")));
        mockMvc.perform(get("/api/v1/candidates").with(user("test").roles("TECHNICAL_ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void seedsFiveInterviewsInEveryStatus() {
        // The seed joins on emails, names and statuses, so a typo would drop rows without an error: count them all
        assertThat(jdbcTemplate.queryForList("""
                select c.full_name || ' | ' || i.template_name || ' | ' || i.status || ' | ' || i.version || ' | '
                    || coalesce((select string_agg(u.last_name, ', ' order by u.last_name)
                        from interview_interviewer ii join app_user u on u.id = ii.user_id
                        where ii.interview_id = i.id), '-')
                from interview i join candidate c on c.id = i.candidate_id
                order by c.full_name, i.template_name, i.status
                """, String.class)).containsExactly(
                        "Emma Clarke | Senior Developer | CANCELLED | 1 | -",
                        "Emma Clarke | Senior Developer | DRAFT | 0 | -",
                        "Emma Clarke | Technical Screening | IN_PROGRESS | 2 | Nair",
                        "Maria Jensen | Senior Developer | SCHEDULED | 1 | Berg, Nair",
                        "Maria Jensen | Technical Screening | COMPLETED | 3 | Berg, Marin");
        assertThat(jdbcTemplate.queryForObject("""
                select (select count(*) from interview_competency) || ' ' || (select count(*) from interview_question)
                    || ' ' || (select count(*) from interview_question_follow_up)
                """, String.class)).isEqualTo(expectedCopyCounts());
        // Fixed counts as well, so that the comparisons with the templates cannot pass with empty templates:
        // Technical Screening has 3 competencies and 3 questions (2 interviews), Senior Developer 6 and 6 (3)
        assertThat(expectedCopyCounts()).startsWith("24 24 ");
        assertThat(jdbcTemplate.queryForObject("select count(*) from interview_question_follow_up", Integer.class))
                .isPositive();
        assertThat(jdbcTemplate.queryForList("""
                select i.status from interview i
                where not exists (select 1 from interview_competency ic where ic.interview_id = i.id)
                    or not exists (select 1 from interview_question iq where iq.interview_id = i.id)
                """, String.class)).isEmpty();
    }

    @Test
    void seededInterviewsCopyTheirTemplatesExactly() {
        // Every copied competency, question and follow-up equals the template's, the competency's and the question
        // version's, in both directions
        String competencies = """
                select i.id, tc.competency_id, co.name, co.category, tc.weight, tc.mandatory, tc.minimum_score,
                    tc.display_order
                from interview i
                join interview_template_competency tc on tc.interview_template_id = i.interview_template_id
                join competency co on co.id = tc.competency_id
                """;
        String copiedCompetencies = """
                select interview_id, competency_id, competency_name, competency_category, weight, mandatory,
                    minimum_score, display_order
                from interview_competency
                """;
        String questions = """
                select i.id, q.id, qv.id, qv.version_number, q.competency_id, q.title, q.question_type, q.difficulty,
                    q.estimated_duration_minutes, tq.allocated_duration_minutes, qv.question_text, qv.expected_answer,
                    qv.rubric_score_1, qv.rubric_score_2, qv.rubric_score_3, qv.rubric_score_4, qv.rubric_score_5,
                    qv.practical_scenario, tq.display_order
                from interview i
                join interview_template_question tq on tq.interview_template_id = i.interview_template_id
                join question q on q.id = tq.question_id
                join question_version qv on qv.id = tq.question_version_id
                """;
        String copiedQuestions = """
                select interview_id, question_id, question_version_id, question_version_number, competency_id, title,
                    question_type, difficulty, estimated_duration_minutes, allocated_duration_minutes, question_text,
                    expected_answer, rubric_score_1, rubric_score_2, rubric_score_3, rubric_score_4, rubric_score_5,
                    practical_scenario, display_order
                from interview_question
                """;
        String followUps = """
                select iq.id, f.position, f.text
                from interview_question iq join question_version_follow_up f
                    on f.question_version_id = iq.question_version_id
                """;
        String copiedFollowUps = "select interview_question_id, position, text from interview_question_follow_up";
        for (List<String> pair : List.of(List.of(competencies, copiedCompetencies), List.of(questions, copiedQuestions),
                List.of(followUps, copiedFollowUps))) {
            assertThat(difference(pair.get(0), pair.get(1))).isZero();
            assertThat(difference(pair.get(1), pair.get(0))).isZero();
        }
    }

    @Test
    void seededInterviewsMeetTheRulesOfTheService() {
        assertThat(jdbcTemplate.queryForList("""
                select c.full_name || ' ' || i.status from interview i
                join candidate c on c.id = i.candidate_id
                join candidate_application a on a.id = i.candidate_application_id
                join interview_template t on t.id = i.interview_template_id
                where a.candidate_id <> i.candidate_id or a.status not in ('NEW', 'IN_PROCESS')
                    or i.engineering_role_id <> a.engineering_role_id
                    or i.engineering_role_id <> t.engineering_role_id or t.status <> 'ACTIVE'
                    -- Name, version and duration of the template at creation (unchanged since)
                    or i.template_name <> t.name or i.template_version <> t.version
                    or i.duration_minutes <> t.duration_minutes
                    -- Created after the template's last change and the application, changed later, all in the past
                    or i.created_at < t.updated_at or i.created_at < a.created_at or i.created_at > i.updated_at
                    or i.updated_at > now()
                    -- IDs in the order of creation, as the service assigns them
                    or exists (select 1 from interview o where o.id < i.id and o.created_at > i.created_at)
                    -- A time when scheduled; in the future when only scheduled, passed once started
                    or (i.scheduled_at is null) <> (i.status in ('DRAFT', 'CANCELLED'))
                    or (i.status = 'SCHEDULED' and i.scheduled_at <= now())
                    or (i.status in ('IN_PROGRESS', 'COMPLETED')
                        and (i.scheduled_at > now() or i.scheduled_at < i.created_at))
                    -- 0 when created, plus 1 for each status change (the cancelled interview was a draft)
                    or i.version <> case i.status when 'DRAFT' then 0 when 'SCHEDULED' then 1 when 'CANCELLED' then 1
                        when 'IN_PROGRESS' then 2 else 3 end
                """, String.class)).isEmpty();
        // Interviewers assigned at creation, at most five, with the INTERVIEWER role; scheduled and started
        // interviews have one and all are still available
        assertThat(jdbcTemplate.queryForList("""
                select i.status || ' ' || u.email from interview i
                join interview_interviewer ii on ii.interview_id = i.id
                join app_user u on u.id = ii.user_id
                where ii.assigned_at <> i.created_at
                    or not exists (select 1 from app_user_role r where r.user_id = u.id and r.role = 'INTERVIEWER')
                    or (i.status in ('SCHEDULED', 'IN_PROGRESS') and not u.active)
                """, String.class)).isEmpty();
        assertThat(jdbcTemplate.queryForList("""
                select i.status from interview i
                where (select count(*) from interview_interviewer ii where ii.interview_id = i.id)
                    not between case when i.status in ('SCHEDULED', 'IN_PROGRESS') then 1 else 0 end and 5
                """, String.class)).isEmpty();
    }

    @Test
    void seedsThreeInterviewersWithoutAUsablePassword() {
        assertThat(jdbcTemplate.queryForList("""
                select u.first_name || ' ' || u.last_name || ' ' || u.active || ' ' || u.version || ' '
                    || u.must_change_password || ' ' || string_agg(r.role, ',')
                from app_user u join app_user_role r on r.user_id = u.id
                where u.email like '%@example.com'
                group by u.id
                order by u.last_name
                """, String.class)).containsExactly(
                        "Jonas Berg true 0 true INTERVIEWER",
                        "Sofia Marin false 1 true INTERVIEWER",
                        "Priya Nair true 0 true INTERVIEWER");
        // A BCrypt hash of a value nobody kept; Sofia Marin was deactivated after her last interview
        assertThat(jdbcTemplate.queryForList("select password_hash from app_user where email like '%@example.com'",
                String.class)).allMatch(hash -> hash.matches("\\{bcrypt}\\$2a\\$10\\$[./A-Za-z0-9]{53}"));
        assertThat(jdbcTemplate.queryForObject("""
                select u.tokens_valid_from > max(i.updated_at) and u.updated_at = u.tokens_valid_from
                from app_user u
                join interview_interviewer ii on ii.user_id = u.id
                join interview i on i.id = ii.interview_id
                where u.email = 'sofia.marin@example.com'
                group by u.id
                """, Boolean.class)).isTrue();
    }

    @Test
    void seededInterviewersCannotLogIn() throws Exception {
        // A failed login changes only the failed-login counter, which no other test reads
        for (String password : List.of("check-password-123", "interviewer", "")) {
            mockMvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\": \"jonas.berg@example.com\", \"password\": \"%s\"}"
                                    .formatted(password)))
                    .andExpect(status().is4xxClientError())
                    .andExpect(jsonPath("$.accessToken").doesNotExist());
        }
    }

    @Test
    void interviewsAreReadableThroughTheApi() throws Exception {
        mockMvc.perform(get("/api/v1/interviews").with(user("test").roles("HR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.content[*].status").value(contains(
                        "COMPLETED", "IN_PROGRESS", "SCHEDULED", "CANCELLED", "DRAFT")))
                // Berg (joined in changeset 016) and Marin, who was deactivated
                .andExpect(jsonPath("$.content[0].interviewers[*].available").value(contains(true, false)));
        Long scheduled = interviewId("maria.jensen@example.com", "SCHEDULED");
        mockMvc.perform(get("/api/v1/interviews/" + scheduled).with(user("test").roles("HR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].title").exists())
                .andExpect(jsonPath("$.questions[0].expectedAnswer").doesNotExist());
        Long jonas = userId("jonas.berg@example.com");
        mockMvc.perform(get("/api/v1/interviews/" + scheduled + "/workspace")
                        .with(user(String.valueOf(jonas)).roles("INTERVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidate.fullName").value("Maria Jensen"))
                .andExpect(jsonPath("$.questions[0].expectedAnswer").isNotEmpty())
                .andExpect(jsonPath("$.questions[0].rubric.length()").value(5));
        mockMvc.perform(get("/api/v1/interviews/" + interviewId("emma.clarke@example.com", "IN_PROGRESS")
                        + "/workspace").with(user(String.valueOf(jonas)).roles("INTERVIEWER")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/interviews/assigned-to-me")
                        .with(user(String.valueOf(userId("priya.nair@example.com"))).roles("INTERVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].candidate.fullName").value(contains("Emma Clarke", "Maria Jensen")));
    }

    @Test
    void seedsTwoSubmittedEvaluationsAndADraft() {
        // The seed joins on emails, names and statuses, so a typo would drop rows without an error: list them all
        assertThat(jdbcTemplate.queryForList("""
                select c.full_name || ' | ' || u.last_name || ' | ' || e.status || ' | ' || e.version || ' | '
                    || coalesce(e.recommendation, '-') || ' | '
                    || (select string_agg(ic.competency_name || '=' || coalesce(s.score::text, '-'), ', '
                            order by ic.display_order)
                        from evaluation_score s join interview_competency ic
                            on ic.interview_id = s.interview_id and ic.competency_id = s.competency_id
                        where s.evaluation_id = e.id)
                from evaluation e
                join interview i on i.id = e.interview_id
                join candidate c on c.id = i.candidate_id
                join app_user u on u.id = e.interviewer_user_id
                order by e.id
                """, String.class)).containsExactly(
                        "Maria Jensen | Marin | SUBMITTED | 2 | YES | "
                                + "Java and JVM=5.00, Spring Framework=3.00, Database Design=4.00",
                        "Maria Jensen | Berg | SUBMITTED | 2 | NO | "
                                + "Java and JVM=3.00, Spring Framework=2.00, Database Design=4.00",
                        "Emma Clarke | Nair | DRAFT | 1 | - | Java and JVM=4.00");
    }

    @Test
    void seededEvaluationsMeetTheRulesOfTheService() {
        assertThat(jdbcTemplate.queryForList("""
                select e.id || ' ' || e.status from evaluation e
                join interview i on i.id = e.interview_id
                where i.status not in ('IN_PROGRESS', 'COMPLETED')
                    -- Started after the interview's last change (its start or completion), changed later, in the past
                    or e.created_at < i.updated_at or e.created_at >= e.updated_at or e.updated_at > now()
                    -- IDs in the order of creation
                    or exists (select 1 from evaluation o where o.id < e.id and o.created_at > e.created_at)
                    -- Versions: saved once (1), submitted (2); submitted when last changed
                    or e.version <> case e.status when 'DRAFT' then 1 else 2 end
                    or (e.status = 'SUBMITTED' and e.submitted_at <> e.updated_at)
                    -- Submitting needs every competency scored, a recommendation and general feedback
                    or (e.status = 'SUBMITTED' and (e.recommendation is null or e.general_feedback is null
                        or (select count(*) from evaluation_score s where s.evaluation_id = e.id
                                and s.score is not null)
                            <> (select count(*) from interview_competency ic where ic.interview_id = i.id)))
                    -- A deactivated interviewer submitted before the deactivation
                    or exists (select 1 from app_user u where u.id = e.interviewer_user_id
                        and not u.active and e.submitted_at >= u.tokens_valid_from)
                """, String.class)).isEmpty();
    }

    @Test
    void seededEvaluationsGiveHrConflictingResults() throws Exception {
        Long jonas = userId("jonas.berg@example.com");
        // By last name: Berg (3, 2, 4, NO), Marin (5, 3, 4, YES); weights 40, 35, 25; Java and Spring mandatory, 3
        mockMvc.perform(get("/api/v1/interviews/" + interviewId("maria.jensen@example.com", "COMPLETED")
                        + "/evaluations").with(user("test").roles("HR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(true))
                .andExpect(jsonPath("$.interviewers[*].lastName").value(contains("Berg", "Marin")))
                .andExpect(jsonPath("$.interviewers[*].progress").value(contains("SUBMITTED", "SUBMITTED")))
                .andExpect(jsonPath("$.evaluations[*].recommendation").value(contains("NO", "YES")))
                .andExpect(jsonPath("$.evaluations[*].overallScore").value(contains(2.9, 4.05)))
                .andExpect(jsonPath("$.competencies[*].combinedScore").value(contains(4.0, 2.5, 4.0)))
                .andExpect(jsonPath("$.competencies[*].interviewersDisagree").value(contains(true, false, false)))
                .andExpect(jsonPath("$.competencies[*].thresholdMet").value(contains(true, false, null)))
                .andExpect(jsonPath("$.competencies[1].interviewersBelowMinimum").value(contains(jonas.intValue())))
                // (4 × 40 + 2.5 × 35 + 4 × 25) / 100 = 3.475
                .andExpect(jsonPath("$.overallScore").value(3.48))
                .andExpect(jsonPath("$.mandatoryThresholdsMet").value(false));
        Long started = interviewId("emma.clarke@example.com", "IN_PROGRESS");
        mockMvc.perform(get("/api/v1/interviews/" + started + "/evaluations").with(user("test").roles("HR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interviewers[0].progress").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.evaluations").isEmpty())
                .andExpect(jsonPath("$.overallScore").value(nullValue()));
        mockMvc.perform(get("/api/v1/interviews/" + started + "/evaluations/mine")
                        .with(user(String.valueOf(userId("priya.nair@example.com"))).roles("INTERVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.scores[*].score").value(contains(4.0, null, null)));
    }

    @Test
    void seedsQuestionMarksConsistentWithTheScores() {
        // The seed joins on emails, titles and statuses, so a typo would drop rows without an error: list them all
        assertThat(jdbcTemplate.queryForList("""
                select u.last_name || ' | ' || q.title || ' | ' || coalesce(m.score::text, '-') || ' | '
                    || m.not_asked || ' | ' || (m.note is not null)
                from evaluation_question m
                join evaluation e on e.id = m.evaluation_id
                join app_user u on u.id = e.interviewer_user_id
                join interview_question q on q.interview_id = m.interview_id and q.question_id = m.question_id
                order by e.id, q.display_order
                """, String.class)).containsExactly(
                        "Marin | How G1 garbage collection works | 5 | false | true",
                        "Marin | Transaction propagation and self-invocation | 3 | false | true",
                        "Marin | Finding and fixing an N+1 query | - | true | true",
                        "Berg | How G1 garbage collection works | 3 | false | true",
                        "Berg | Transaction propagation and self-invocation | 2 | false | true",
                        "Berg | Finding and fixing an N+1 query | 4 | false | false",
                        "Nair | How G1 garbage collection works | 4 | false | true");
        // Each scored question has its competency's score: the marks agree with the scores they explain
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from evaluation_question m
                join interview_question q on q.interview_id = m.interview_id and q.question_id = m.question_id
                join evaluation_score s on s.evaluation_id = m.evaluation_id and s.competency_id = q.competency_id
                where m.score is not null and m.score <> s.score
                """, Integer.class)).isZero();
    }

    @Test
    void seededQuestionMarksReachTheInterviewerAndHr() throws Exception {
        mockMvc.perform(get("/api/v1/interviews/" + interviewId("maria.jensen@example.com", "COMPLETED")
                        + "/evaluations").with(user("test").roles("HR")))
                .andExpect(status().isOk())
                // By last name: Berg, Marin
                .andExpect(jsonPath("$.evaluations[0].questions[*].score").value(contains(3, 2, 4)))
                .andExpect(jsonPath("$.evaluations[1].questions[*].notAsked").value(contains(false, false, true)))
                // The marks are never scored: the results stay those of the competency scores
                .andExpect(jsonPath("$.overallScore").value(3.48));
        mockMvc.perform(get("/api/v1/interviews/" + interviewId("emma.clarke@example.com", "IN_PROGRESS")
                        + "/evaluations/mine")
                        .with(user(String.valueOf(userId("priya.nair@example.com"))).roles("INTERVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[*].score").value(contains(4, null, null)))
                .andExpect(jsonPath("$.version").value(1));
    }

    /** The template's competencies, questions and follow-ups, once per interview. */
    private String expectedCopyCounts() {
        return jdbcTemplate.queryForObject("""
                select (select count(*) from interview i join interview_template_competency tc
                        on tc.interview_template_id = i.interview_template_id) || ' '
                    || (select count(*) from interview i join interview_template_question tq
                        on tq.interview_template_id = i.interview_template_id) || ' '
                    || (select count(*) from interview i join interview_template_question tq
                        on tq.interview_template_id = i.interview_template_id
                        join question_version_follow_up f on f.question_version_id = tq.question_version_id)
                """, String.class);
    }

    /** The number of rows of the first query that the second does not contain. */
    private int difference(String first, String second) {
        return jdbcTemplate.queryForObject("select count(*) from (" + first + " except all " + second + ") d",
                Integer.class);
    }

    private Long interviewId(String candidateEmail, String status) {
        return jdbcTemplate.queryForObject("""
                select i.id from interview i join candidate c on c.id = i.candidate_id
                where c.email = ? and i.status = ?
                """, Long.class, candidateEmail, status);
    }

    private Long userId(String email) {
        return jdbcTemplate.queryForObject("select id from app_user where email = ?", Long.class, email);
    }

    private Long candidateId(String email) {
        return jdbcTemplate.queryForObject("select id from candidate where email = ?", Long.class, email);
    }

    private Long templateId(String name) {
        return jdbcTemplate.queryForObject("select id from interview_template where name = ?", Long.class, name);
    }
}
