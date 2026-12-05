package edu.myhug.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CsrfInterceptorTest {
    private final CsrfInterceptor interceptor = new CsrfInterceptor();

    @Test
    void rejectsPostWithoutMatchingSessionToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(403, response.getStatus());
    }

    @Test
    void acceptsPostWithSessionBoundToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.getSession(true).setAttribute(CsrfTokenSupport.SESSION_KEY, "token-123");
        request.addParameter("_csrf", "token-123");

        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
    }

    @Test
    void safeMethodsDoNotNeedCsrfToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
    }

    @Test
    void generatedHiddenFieldMatchesSessionTokenForPostForms() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        CsrfFormDataProcessor processor = new CsrfFormDataProcessor();

        processor.processAction(request, "/save", "post");
        String hiddenToken = processor.getExtraHiddenFields(request).get("_csrf");
        assertEquals(
                hiddenToken, request.getSession(false).getAttribute(CsrfTokenSupport.SESSION_KEY));

        processor.processAction(request, "/filter", "get");
        assertTrue(processor.getExtraHiddenFields(request).isEmpty());
    }
}
