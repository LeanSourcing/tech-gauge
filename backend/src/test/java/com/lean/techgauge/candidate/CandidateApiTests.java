package com.lean.techgauge.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.ConflictException;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CandidateApiTests {

    private static final String PATH = "/api/v1/candidates";
    private static final String UNKNOWN_ITEM_PATH = PATH + "/" + Long.valueOf(Long.MAX_VALUE - 1);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CandidateRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private CandidateTestData data;
    private Long developer;
    private Long architect;
    private Long retired;
    private Long hr;

    @BeforeEach
    void setUp() {
        data = new CandidateTestData(jdbcTemplate);
        Long senior = data.seniorityLevel("SENIOR");
        developer = data.role("Senior Software Developer", senior, true);
        architect = data.role("Software Architect", data.seniorityLevel("LEAD"), true);
        retired = data.role("Retired role", senior, false);
        hr = data.user("hr@example.com", "HR");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    // Authentication and authorization

    static Stream<MockHttpServletRequestBuilder> allRequests() {
        String application = UNKNOWN_ITEM_PATH + "/applications/" + Long.valueOf(Long.MAX_VALUE - 3);
        return Stream.of(
                get(PATH),
                get(UNKNOWN_ITEM_PATH),
                json(post(PATH), candidateBody("Ada Lovelace", "ada@example.com")),
                json(put(UNKNOWN_ITEM_PATH), updateBody("Ada Lovelace", "ada@example.com", 0)),
                json(post(UNKNOWN_ITEM_PATH + "/applications"), "{\"engineeringRoleId\": 1, \"version\": 0}"),
                json(put(application), "{\"engineeringRoleId\": 1, \"appliedOn\": \"2026-12-01\", \"version\": 0}"),
                json(patch(application + "/status"), "{\"status\": \"IN_PROCESS\", \"version\": 0}"));
    }

    @ParameterizedTest
    @MethodSource("allRequests")
    void rejectsUnauthenticatedRequests(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request.with(csrf()))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @MethodSource("allRequests")
    void rejectsUsersWithoutAnApplicationRole(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request.with(csrf()).with(user("test").authorities(List.of())))
                .andExpect(status().isForbidden());
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"INTERVIEWER", "TECHNICAL_ADMIN", "HIRING_MANAGER"})
    void onlyHrCanReadOrWriteCandidates(String applicationRole) throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        Long application = addApplication(id, developer, 0);
        String path = PATH + "/" + id;
        List<MockHttpServletRequestBuilder> requests = Stream.concat(Stream.of(
                        get(path),
                        json(put(path), updateBody("Ada", "ada@example.com", 1)),
                        json(post(path + "/applications"), applicationBody(architect, null, null, 1)),
                        json(patch(path + "/applications/" + application + "/status"),
                                "{\"status\": \"HIRED\", \"version\": 1}")),
                allRequests()).toList();
        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request.with(csrf()).with(user("test").roles(applicationRole)))
                    .andExpect(status().isForbidden())
                    .andExpect(content().string(not(containsString("ada@example.com"))));
        }
        mockMvc.perform(asHr(get(path))).andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.fullName").value("Ada Lovelace"));
    }

    @Test
    void hrRoleIsEnoughAlongsideOtherRoles() throws Exception {
        mockMvc.perform(json(post(PATH), candidateBody("Ada Lovelace", "ada@example.com"))
                        .with(csrf()).with(user(String.valueOf(data.user("both@example.com", "TECHNICAL_ADMIN", "HR")))
                                .roles("TECHNICAL_ADMIN", "HR")))
                .andExpect(status().isCreated());
    }

    // Create and update

    @Test
    void createsACandidateWithNormalizedFields() throws Exception {
        mockMvc.perform(asHr(json(post(PATH), """
                        {"fullName": "  Ada Lovelace ", "email": "Ada.Lovelace@Example.com", "phone": " +44 20 7946 0000 ",
                         "profileReference": " https://example.com/ada ", "internalNotes": "  Referred by Grace.  "}
                        """)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString(PATH + "/")))
                .andExpect(jsonPath("$.fullName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.email").value("ada.lovelace@example.com"))
                .andExpect(jsonPath("$.phone").value("+44 20 7946 0000"))
                .andExpect(jsonPath("$.profileReference").value("https://example.com/ada"))
                .andExpect(jsonPath("$.internalNotes").value("Referred by Grace."))
                .andExpect(jsonPath("$.applications", empty()))
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void storesBlankOptionalFieldsAsEmpty() throws Exception {
        mockMvc.perform(asHr(json(post(PATH), """
                        {"fullName": "Ada Lovelace", "email": "ada@example.com", "internalNotes": "   "}
                        """)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").isEmpty())
                .andExpect(jsonPath("$.profileReference").isEmpty())
                .andExpect(jsonPath("$.internalNotes").isEmpty());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "fullName         | \"   \"",
            "fullName         | \"Ada\\u0000\"",
            "email            | \"ada.example.com\"",
            "email            | \"adä@example.com\"",
            "phone            | \"call me\"",
            "phone            | \"+-()\"",
            "phone            | \"\\n123\"",
            "profileReference | \"line\\nbreak\"",
            "internalNotes    | \"bell\\u0007\""
    })
    void rejectsInvalidFields(String field, String value) throws Exception {
        String body = """
                {"fullName": "Ada Lovelace", "email": "ada@example.com", "%s": %s}
                """.formatted(field, value);
        mockMvc.perform(asHr(json(post(PATH), body)))
                .andExpect(status().isBadRequest())
                // An email can break more than one rule, each reported on the field
                .andExpect(jsonPath("$.errors[*].field").value(everyItem(equalTo(field))));
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @CsvSource({"fullName, 201", "email, 255", "phone, 41", "profileReference, 501", "internalNotes, 4001"})
    void rejectsValuesThatAreTooLong(String field, int length) throws Exception {
        String value = field.equals("email") ? "a".repeat(length - 12) + "@example.com"
                : field.equals("phone") ? "1".repeat(length) : "a".repeat(length);
        String body = """
                {"fullName": "Ada Lovelace", "email": "ada@example.com", "%s": "%s"}
                """.formatted(field, value);
        mockMvc.perform(asHr(json(post(PATH), body)))
                .andExpect(status().isBadRequest())
                // An email can break more than one rule, each reported on the field
                .andExpect(jsonPath("$.errors[*].field").value(everyItem(equalTo(field))));
    }

    @Test
    void requiresTheNameAndEmail() throws Exception {
        mockMvc.perform(asHr(json(post(PATH), "{}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("email", "fullName")));
    }

    @Test
    void rejectsADuplicateEmailIgnoringCaseWithoutRevealingIt() throws Exception {
        createCandidate("Ada Lovelace", "ada@example.com");

        mockMvc.perform(asHr(json(post(PATH), candidateBody("Another Ada", "ADA@example.com"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A candidate with this email already exists."))
                .andExpect(content().string(not(containsString("example.com"))));
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void updatesACandidateAndClearsOmittedOptionalFields() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        mockMvc.perform(asHr(json(put(PATH + "/" + id), """
                        {"fullName": "Ada King", "email": "ada@example.com", "phone": "123",
                         "internalNotes": "Notes", "version": 0}
                        """)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));

        mockMvc.perform(asHr(json(put(PATH + "/" + id), updateBody("Ada King", "ADA.KING@example.com", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Ada King"))
                .andExpect(jsonPath("$.email").value("ada.king@example.com"))
                .andExpect(jsonPath("$.phone").isEmpty())
                .andExpect(jsonPath("$.internalNotes").isEmpty())
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void rejectsAnUpdateToAnotherCandidatesEmail() throws Exception {
        createCandidate("Ada Lovelace", "ada@example.com");
        Long id = createCandidate("Grace Hopper", "grace@example.com");

        mockMvc.perform(asHr(json(put(PATH + "/" + id), updateBody("Grace Hopper", "Ada@Example.com", 0))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A candidate with this email already exists."));
    }

    @Test
    void rejectsAnUpdateBasedOnAnOutdatedVersion() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        mockMvc.perform(asHr(json(put(PATH + "/" + id), updateBody("Ada King", "ada@example.com", 0))))
                .andExpect(status().isOk());

        mockMvc.perform(asHr(json(put(PATH + "/" + id), updateBody("Ada Byron", "ada@example.com", 0))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));
    }

    @Test
    void reportsAnUnknownCandidate() throws Exception {
        mockMvc.perform(asHr(get(UNKNOWN_ITEM_PATH)))
                .andExpect(status().isNotFound());
        mockMvc.perform(asHr(json(put(UNKNOWN_ITEM_PATH), updateBody("Ada", "ada@example.com", 0))))
                .andExpect(status().isNotFound());
    }

    // Applications

    @Test
    void addsAnApplicationAsNewForTodayAndIncrementsTheCandidatesVersion() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");

        mockMvc.perform(asHr(json(post(PATH + "/" + id + "/applications"),
                        applicationBody(developer, " REQ-2026-17 ", null, 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.applications[0].id").isNumber())
                .andExpect(jsonPath("$.applications[0].engineeringRole.name").value("Senior Software Developer"))
                .andExpect(jsonPath("$.applications[0].recruitmentReference").value("REQ-2026-17"))
                .andExpect(jsonPath("$.applications[0].appliedOn").value(LocalDate.now().toString()))
                .andExpect(jsonPath("$.applications[0].status").value("NEW"));
    }

    @Test
    void listsApplicationsNewestFirst() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        addApplication(id, developer, "2026-11-01", 0);
        addApplication(id, architect, "2026-12-01", 1);

        mockMvc.perform(asHr(get(PATH + "/" + id)))
                .andExpect(jsonPath("$.applications[*].engineeringRole.name")
                        .value(contains("Software Architect", "Senior Software Developer")));
    }

    @Test
    void requiresAnExistingActiveRole() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");

        mockMvc.perform(asHr(json(post(PATH + "/" + id + "/applications"), applicationBody(retired, null, null, 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("engineeringRoleId"))
                .andExpect(jsonPath("$.errors[0].message").value("refers to an inactive engineering role"));
        mockMvc.perform(asHr(json(post(PATH + "/" + id + "/applications"),
                        applicationBody(Long.MAX_VALUE, null, null, 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("does not refer to an existing engineering role"));
    }

    @Test
    void allowsOneOpenApplicationPerRole() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        Long first = addApplication(id, developer, 0);

        mockMvc.perform(asHr(json(post(PATH + "/" + id + "/applications"),
                        applicationBody(developer, null, null, 1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("The candidate already has an open application for Senior Software Developer."));

        changeStatus(id, first, "REJECTED", 1).andExpect(status().isOk());
        mockMvc.perform(asHr(json(post(PATH + "/" + id + "/applications"),
                        applicationBody(developer, null, null, 2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applications[*].status").value(contains("NEW", "REJECTED")));
    }

    @Test
    void rejectsAnApplicationDateInTheFuture() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        String tooLate = LocalDate.now().plusDays(2).toString();

        mockMvc.perform(asHr(json(post(PATH + "/" + id + "/applications"),
                        applicationBody(developer, null, tooLate, 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("appliedOn"));
        // A day ahead is accepted, for browsers in time zones ahead of the server's
        mockMvc.perform(asHr(json(post(PATH + "/" + id + "/applications"),
                        applicationBody(developer, null, LocalDate.now().plusDays(1).toString(), 0))))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1999-12-31", "-999999999-01-01"})
    void rejectsAnApplicationDateBefore2000(String appliedOn) throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        Long application = addApplication(id, developer, 0);

        mockMvc.perform(asHr(json(post(PATH + "/" + id + "/applications"),
                        applicationBody(architect, null, appliedOn, 1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("appliedOn"))
                .andExpect(jsonPath("$.errors[0].message").value("must not be before 2000-01-01"));
        updateApplication(id, application, applicationBody(developer, null, appliedOn, 1))
                .andExpect(status().isBadRequest());
        // The earliest date is accepted
        updateApplication(id, application, applicationBody(developer, null, "2000-01-01", 1))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsAnApplicationBasedOnAnOutdatedVersion() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        addApplication(id, developer, 0);

        mockMvc.perform(asHr(json(post(PATH + "/" + id + "/applications"),
                        applicationBody(architect, null, null, 0))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));
    }

    @Test
    void updatesAnOpenApplicationAndItsRoleWhileItIsNew() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        Long application = addApplication(id, developer, 0);

        updateApplication(id, application, applicationBody(architect, "REQ-1", "2026-11-30", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applications[0].engineeringRole.name").value("Software Architect"))
                .andExpect(jsonPath("$.applications[0].recruitmentReference").value("REQ-1"))
                .andExpect(jsonPath("$.applications[0].appliedOn").value("2026-11-30"))
                .andExpect(jsonPath("$.version").value(2));

        changeStatus(id, application, "IN_PROCESS", 2).andExpect(status().isOk());
        updateApplication(id, application, applicationBody(developer, "REQ-1", "2026-11-30", 3))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The role of an application can change only while it is new."));
        // The other fields can still change, and the role may be repeated
        updateApplication(id, application, applicationBody(architect, null, "2026-11-29", 3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applications[0].recruitmentReference").isEmpty());
    }

    @Test
    void keepsTheRoleOfAnApplicationWhoseRoleWasDeactivated() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        Long application = addApplication(id, developer, 0);
        data.setRoleActive(developer, false);

        updateApplication(id, application, applicationBody(developer, "REQ-1", "2026-11-30", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applications[0].engineeringRole.active").value(false));
        updateApplication(id, application, applicationBody(retired, null, "2026-11-30", 2))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("engineeringRoleId"));
    }

    @Test
    void rejectsARoleChangeToARoleWithAnotherOpenApplication() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        addApplication(id, developer, 0);
        Long other = addApplication(id, architect, 1);

        updateApplication(id, other, applicationBody(developer, null, "2026-12-01", 2))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("The candidate already has an open application for Senior Software Developer."));
    }

    @Test
    void changesTheStatusAlongTheAllowedTransitionsOnly() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        Long application = addApplication(id, developer, 0);

        changeStatus(id, application, "HIRED", 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An application cannot change from NEW to HIRED."));
        changeStatus(id, application, "IN_PROCESS", 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applications[0].status").value("IN_PROCESS"))
                .andExpect(jsonPath("$.version").value(2));
        changeStatus(id, application, "ON_HOLD", 2).andExpect(status().isOk());
        changeStatus(id, application, "IN_PROCESS", 3).andExpect(status().isOk());
        changeStatus(id, application, "HIRED", 4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applications[0].status").value("HIRED"));
    }

    @Test
    void keepsClosedApplicationsAsTheyAre() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        Long application = addApplication(id, developer, 0);
        changeStatus(id, application, "WITHDRAWN", 1).andExpect(status().isOk());

        changeStatus(id, application, "IN_PROCESS", 2)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An application cannot change from WITHDRAWN to IN_PROCESS."));
        updateApplication(id, application, applicationBody(developer, "REQ-1", "2026-12-01", 2))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A closed application cannot be changed."));
    }

    @Test
    void settingTheCurrentStatusAgainChangesNothing() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        Long application = addApplication(id, developer, 0);

        changeStatus(id, application, "NEW", 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void rejectsAStatusChangeBasedOnAnOutdatedVersion() throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        Long application = addApplication(id, developer, 0);

        changeStatus(id, application, "IN_PROCESS", 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));
    }

    @Test
    void findsApplicationsOnlyThroughTheirCandidate() throws Exception {
        Long ada = createCandidate("Ada Lovelace", "ada@example.com");
        Long grace = createCandidate("Grace Hopper", "grace@example.com");
        Long application = addApplication(ada, developer, 0);

        changeStatus(grace, application, "IN_PROCESS", 0)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Application %d was not found.".formatted(application)));
        updateApplication(grace, application, applicationBody(developer, null, "2026-12-01", 0))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"engineeringRoleId\": 1}",
            "{\"version\": 0}",
            "{\"engineeringRoleId\": 1, \"version\": 0, \"appliedOn\": \"yesterday\"}",
            "{\"engineeringRoleId\": 1, \"version\": 0, \"recruitmentReference\": \"\\u0000\"}"
    })
    void rejectsInvalidApplicationRequests(String body) throws Exception {
        Long id = createCandidate("Ada Lovelace", "ada@example.com");
        mockMvc.perform(asHr(json(post(PATH + "/" + id + "/applications"), body)))
                .andExpect(status().isBadRequest());
    }

    // List

    @Test
    void listsCandidatesByNameWithoutTheirContactDetailsOrNotes() throws Exception {
        Long grace = createCandidate("Grace Hopper", "grace@example.com");
        createCandidate("Ada Lovelace", "ada@example.com");
        addApplication(grace, developer, 0);

        mockMvc.perform(asHr(get(PATH)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].fullName").value(contains("Ada Lovelace", "Grace Hopper")))
                .andExpect(jsonPath("$.content[1].email").value("grace@example.com"))
                .andExpect(jsonPath("$.content[1].applications[0].engineeringRole.name")
                        .value("Senior Software Developer"))
                .andExpect(jsonPath("$.content[1].applications[0].status").value("NEW"))
                .andExpect(jsonPath("$.content[0].phone").doesNotExist())
                .andExpect(jsonPath("$.content[0].profileReference").doesNotExist())
                .andExpect(jsonPath("$.content[0].internalNotes").doesNotExist())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @ParameterizedTest
    @CsvSource({"lovelace, Ada Lovelace", "GRACE@, Grace Hopper", "example, Ada Lovelace", "%, ''"})
    void searchesNamesAndEmailsIgnoringCase(String search, String first) throws Exception {
        createCandidate("Ada Lovelace", "ada@example.com");
        createCandidate("Grace Hopper", "grace@example.com");

        ResultActions result = mockMvc.perform(asHr(get(PATH).param("search", search)));
        if (first.isEmpty()) {
            result.andExpect(jsonPath("$.content", empty()));
        } else {
            result.andExpect(jsonPath("$.content[0].fullName").value(first));
        }
    }

    @Test
    void filtersByRoleAndStatusOfTheSameApplication() throws Exception {
        Long ada = createCandidate("Ada Lovelace", "ada@example.com");
        Long grace = createCandidate("Grace Hopper", "grace@example.com");
        createCandidate("Alan Turing", "alan@example.com");
        Long adaDeveloper = addApplication(ada, developer, 0);
        addApplication(ada, architect, 1);
        changeStatus(ada, adaDeveloper, "IN_PROCESS", 2).andExpect(status().isOk());
        addApplication(grace, architect, 0);

        expectNames(get(PATH).param("engineeringRoleId", architect.toString()), "Ada Lovelace", "Grace Hopper");
        expectNames(get(PATH).param("applicationStatus", "IN_PROCESS"), "Ada Lovelace");
        expectNames(get(PATH).param("engineeringRoleId", architect.toString()).param("applicationStatus", "NEW"),
                "Ada Lovelace", "Grace Hopper");
        // Ada's architect application is NEW and her developer application IN_PROCESS: no single one matches
        expectNames(get(PATH).param("engineeringRoleId", architect.toString())
                .param("applicationStatus", "IN_PROCESS"));
    }

    @Test
    void sortsByTheDocumentedFieldsOnly() throws Exception {
        createCandidate("Grace Hopper", "a-grace@example.com");
        createCandidate("Ada Lovelace", "b-ada@example.com");

        expectNames(get(PATH).param("sort", "email"), "Grace Hopper", "Ada Lovelace");
        expectNames(get(PATH).param("sort", "createdAt").param("direction", "DESC"), "Ada Lovelace", "Grace Hopper");
        mockMvc.perform(asHr(get(PATH).param("sort", "internalNotes")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(asHr(get(PATH).param("applicationStatus", "OPEN")))
                .andExpect(status().isBadRequest());
    }

    private void expectNames(MockHttpServletRequestBuilder request, String... names) throws Exception {
        mockMvc.perform(asHr(request))
                .andExpect(status().isOk())
                .andExpect(names.length == 0
                        ? jsonPath("$.content", empty())
                        : jsonPath("$.content[*].fullName").value(contains(names)));
    }

    // Helpers

    private Long createCandidate(String fullName, String email) throws Exception {
        String response = mockMvc.perform(asHr(json(post(PATH), candidateBody(fullName, email))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private Long addApplication(Long candidate, Long role, long version) throws Exception {
        return addApplication(candidate, role, null, version);
    }

    /** Returns the new application's ID: the one for the role that is open. */
    private Long addApplication(Long candidate, Long role, String appliedOn, long version) throws Exception {
        String response = mockMvc.perform(asHr(json(post(PATH + "/" + candidate + "/applications"),
                        applicationBody(role, null, appliedOn, version))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(response,
                "$.applications[?(@.engineeringRole.id == %d && @.status == 'NEW')].id".formatted(role));
        return ids.getFirst().longValue();
    }

    private ResultActions updateApplication(Long candidate, Long application, String body) throws Exception {
        return mockMvc.perform(asHr(json(put(PATH + "/" + candidate + "/applications/" + application), body)));
    }

    private ResultActions changeStatus(Long candidate, Long application, String status, long version)
            throws Exception {
        return mockMvc.perform(asHr(json(patch(PATH + "/" + candidate + "/applications/" + application + "/status"),
                "{\"status\": \"%s\", \"version\": %d}".formatted(status, version))));
    }

    private static String candidateBody(String fullName, String email) {
        return "{\"fullName\": \"%s\", \"email\": \"%s\"}".formatted(fullName, email);
    }

    private static String updateBody(String fullName, String email, long version) {
        return "{\"fullName\": \"%s\", \"email\": \"%s\", \"version\": %d}".formatted(fullName, email, version);
    }

    private static String applicationBody(Long role, String reference, String appliedOn, long version) {
        return "{\"engineeringRoleId\": %d, \"recruitmentReference\": %s, \"appliedOn\": %s, \"version\": %d}"
                .formatted(role, quoted(reference), quoted(appliedOn), version);
    }

    private static String quoted(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder asHr(MockHttpServletRequestBuilder request) {
        return request.with(csrf()).with(user(String.valueOf(hr)).roles("HR"));
    }
}
