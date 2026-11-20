package edu.timeless.web;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import jakarta.servlet.http.HttpServletRequest;

@ControllerAdvice
public class CurrentUserAdvice {
    @ModelAttribute("currentUser")
    public SessionUser currentUser(HttpServletRequest request) {
        return AuthInterceptor.current(request);
    }

    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        String query = request.getQueryString();
        if (query == null || query.isBlank()) return request.getRequestURI();

        List<String> retainedParameters = new ArrayList<>();
        for (String parameter : query.split("&")) {
            String key = parameter.split("=", 2)[0];
            try {
                if (!URLDecoder.decode(key, StandardCharsets.UTF_8).equalsIgnoreCase("lang")) {
                    retainedParameters.add(parameter);
                }
            } catch (IllegalArgumentException malformedEncoding) {
                retainedParameters.add(parameter);
            }
        }
        return retainedParameters.isEmpty() ? request.getRequestURI()
                : request.getRequestURI() + "?" + String.join("&", retainedParameters);
    }
}
