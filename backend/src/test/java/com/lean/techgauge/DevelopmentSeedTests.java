package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The development data (changesets 007, 008, 010 and 012, context "seed", turned on by the local profile). This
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

    private Long candidateId(String email) {
        return jdbcTemplate.queryForObject("select id from candidate where email = ?", Long.class, email);
    }

    private Long templateId(String name) {
        return jdbcTemplate.queryForObject("select id from interview_template where name = ?", Long.class, name);
    }
}
