package com.lean.techgauge.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

class SecurityProblemHandlerTests {

    private final HandlerExceptionResolver resolver = mock(HandlerExceptionResolver.class);
    private final SecurityProblemHandler handler = new SecurityProblemHandler(resolver);
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @Test
    void sendsTheStatusWhenTheResolverDoesNotHandleTheFailure() throws Exception {
        when(resolver.resolveException(any(), any(), any(), any())).thenReturn(null);

        handler.commence(request, response, new InsufficientAuthenticationException("x"));
        assertThat(response.getStatus()).isEqualTo(401);

        MockHttpServletResponse deniedResponse = new MockHttpServletResponse();
        handler.handle(request, deniedResponse, new AccessDeniedException("x"));
        assertThat(deniedResponse.getStatus()).isEqualTo(403);
    }

    @Test
    void doesNotSendTheStatusWhenTheResponseIsAlreadyCommitted() throws Exception {
        when(resolver.resolveException(any(), any(), any(), any())).thenReturn(null);
        response.setCommitted(true);

        handler.commence(request, response, new InsufficientAuthenticationException("x"));

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getErrorMessage()).isNull();
    }

    @Test
    void leavesTheResponseToTheResolverWhenItHandlesTheFailure() throws Exception {
        when(resolver.resolveException(any(), any(), any(), any())).thenAnswer(invocation -> {
            response.setStatus(401);
            response.getWriter().write("{}");
            return new ModelAndView();
        });

        handler.commence(request, response, new InsufficientAuthenticationException("x"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).isEqualTo("{}");
        assertThat(response.getErrorMessage()).isNull();
    }
}
