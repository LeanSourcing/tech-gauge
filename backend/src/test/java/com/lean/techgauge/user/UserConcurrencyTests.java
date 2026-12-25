package com.lean.techgauge.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lean.techgauge.TestcontainersConfiguration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Changes committed by other requests while a request is running. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class UserConcurrencyTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private UserAccountRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserService service;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private UserTestData data;

    @BeforeEach
    void setUp() {
        data = new UserTestData(jdbcTemplate);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    /** Without the lock, both requests could see two active administrators and both succeed. */
    @RepeatedTest(5)
    void twoAdministratorsCannotDeactivateEachOtherAtTheSameTime() throws Exception {
        Long ada = data.administrator("ada@example.com");
        Long grace = data.administrator("grace@example.com");

        expectOneSuccess(deactivate(grace, ada), deactivate(ada, grace));
    }

    @RepeatedTest(5)
    void twoAdministratorsCannotRemoveEachOthersAdministratorRoleAtTheSameTime() throws Exception {
        Long ada = data.administrator("ada@example.com");
        Long grace = data.administrator("grace@example.com");

        expectOneSuccess(removeAdministratorRole(grace, ada), removeAdministratorRole(ada, grace));
    }

    @RepeatedTest(5)
    void aDeactivationAndARoleRemovalCannotBothRemoveAnAdministrator() throws Exception {
        Long ada = data.administrator("ada@example.com");
        Long grace = data.administrator("grace@example.com");

        expectOneSuccess(deactivate(grace, ada), removeAdministratorRole(ada, grace));
    }

    /** Two backends starting at the same time. */
    @RepeatedTest(5)
    void createsAtMostOneFirstAdministrator() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = executor.submit(() -> {
                start.await();
                return service.createFirstAdministrator("ada@example.com", "first admin password", "A", "Admin");
            });
            Future<Boolean> second = executor.submit(() -> {
                start.await();
                return service.createFirstAdministrator("grace@example.com", "first admin password", "G", "Admin");
            });
            start.countDown();
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(jdbcTemplate.queryForObject("select count(*) from app_user", Integer.class)).isOne();
    }

    @Test
    void rejectsAChangeWhenAnotherChangeToTheUserCommitsFirst() throws Exception {
        data.actor(Long.MAX_VALUE - 99);
        Long ada = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);
        doAnswer(invocation -> {
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            transaction.executeWithoutResult(status -> jdbcTemplate.update(
                    "update app_user set version = version + 1, first_name = 'Augusta' where id = ?", ada));
            // The spy delegates to the repository proxy through its default answer
            return mockingDetails(repository).getMockCreationSettings().getDefaultAnswer().answer(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(put("/api/v1/users/" + ada + "/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\": [\"INTERVIEWER\"], \"version\": 0}")
                        .with(csrf())
                        .with(user(Long.valueOf(Long.MAX_VALUE - 99).toString()).roles("TECHNICAL_ADMIN")))
                .andExpect(status().isConflict());
        assertThat(jdbcTemplate.queryForList("select role from app_user_role", String.class)).containsExactly("HR");
    }

    /** Only changed columns are written, so an administrator's edit keeps failed logins counted meanwhile. */
    @Test
    void anAdministratorsEditKeepsFailedLoginsCountedDuringTheEdit() throws Exception {
        data.actor(Long.MAX_VALUE - 99);
        Long ada = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);
        doAnswer(invocation -> {
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            transaction.executeWithoutResult(status -> repository.recordFailedLogin(ada, 5, 15));
            return mockingDetails(repository).getMockCreationSettings().getDefaultAnswer().answer(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(asUser(Long.valueOf(Long.MAX_VALUE - 99), put("/api/v1/users/" + ada),
                        "{\"email\": \"ada@example.com\", \"firstName\": \"Augusta\", \"lastName\": \"Lovelace\", "
                                + "\"version\": 0}"))
                .andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForMap("select first_name, failed_login_attempts from app_user where id = ?", ada))
                .containsEntry("first_name", "Augusta")
                .containsEntry("failed_login_attempts", 1);
    }

    /** Runs both requests at the same time; exactly one may succeed, leaving one active administrator. */
    private void expectOneSuccess(MockHttpServletRequestBuilder first, MockHttpServletRequestBuilder second)
            throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> firstStatus = executor.submit(perform(first, start));
            Future<Integer> secondStatus = executor.submit(perform(second, start));
            start.countDown();
            assertThat(List.of(firstStatus.get(), secondStatus.get())).containsExactlyInAnyOrder(200, 409);
        }
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from app_user u join app_user_role r on r.user_id = u.id
                where u.active and r.role = 'TECHNICAL_ADMIN'
                """, Integer.class)).isOne();
    }

    private Callable<Integer> perform(MockHttpServletRequestBuilder request, CountDownLatch start) {
        return () -> {
            start.await();
            return mockMvc.perform(request).andReturn().getResponse().getStatus();
        };
    }

    private static MockHttpServletRequestBuilder deactivate(Long actor, Long target) {
        return asUser(actor, patch("/api/v1/users/" + target + "/status"), "{\"active\": false, \"version\": 0}");
    }

    private static MockHttpServletRequestBuilder removeAdministratorRole(Long actor, Long target) {
        return asUser(actor, put("/api/v1/users/" + target + "/roles"), "{\"roles\": [\"HR\"], \"version\": 0}");
    }

    private static MockHttpServletRequestBuilder asUser(Long actor, MockHttpServletRequestBuilder request,
            String body) {
        return request.contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .with(csrf())
                .with(user(actor.toString()).roles("TECHNICAL_ADMIN"));
    }
}
