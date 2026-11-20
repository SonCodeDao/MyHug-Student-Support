package edu.timeless.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class CurrentUserAdviceTest {
    private final CurrentUserAdvice advice = new CurrentUserAdvice();

    @Test
    void languageSwitchPreservesTicketAccessAndOtherQueryParameters() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/queue/ticket/12");
        request.setQueryString("access=token123&lang=vi");

        assertEquals("/queue/ticket/12?access=token123", advice.currentPath(request));
    }

    @Test
    void languageSwitchDoesNotDuplicateExistingLanguageParameter() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/services");
        request.setQueryString("page=2&lang=en&sort=name");

        assertEquals("/services?page=2&sort=name", advice.currentPath(request));
    }
}
