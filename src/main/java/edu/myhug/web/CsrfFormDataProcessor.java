package edu.myhug.web;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.servlet.support.RequestDataValueProcessor;

import java.util.Map;

/** Adds the session-bound CSRF token to rendered non-GET HTML forms. */
public class CsrfFormDataProcessor implements RequestDataValueProcessor {
    private static final String FORM_METHOD_ATTRIBUTE =
            CsrfFormDataProcessor.class.getName() + ".formMethod";

    @Override
    public String processAction(HttpServletRequest request, String action, String method) {
        request.setAttribute(FORM_METHOD_ATTRIBUTE, method);
        return action;
    }

    @Override
    public String processFormFieldValue(
            HttpServletRequest request, String name, String value, String type) {
        return value;
    }

    @Override
    public String processUrl(HttpServletRequest request, String url) {
        return url;
    }

    @Override
    public Map<String, String> getExtraHiddenFields(HttpServletRequest request) {
        Object method = request.getAttribute(FORM_METHOD_ATTRIBUTE);
        request.removeAttribute(FORM_METHOD_ATTRIBUTE);
        if (method instanceof String value && !value.equalsIgnoreCase("get")) {
            return Map.of("_csrf", CsrfTokenSupport.get(request));
        }
        return Map.of();
    }
}
