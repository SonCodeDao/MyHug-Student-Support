package edu.myhug.campus.service;

import edu.myhug.domain.KnowledgeArticle;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Set;

public final class SchoolSourceLinks {
    private SchoolSourceLinks() {}

    private static final Set<String> HOSTS =
            Set.of(
                    "www.eclipse.org",
                    "adoptium.net",
                    "code.visualstudio.com",
                    "www.microsoft.com",
                    "learn.microsoft.com",
                    "git-scm.com",
                    "nodejs.org",
                    "www.libreoffice.org",
                    "projectlombok.org",
                    "spring.io",
                    "dev.java",
                    "developer.mozilla.org");

    public static boolean allowed(String url) {
        if (url == null || url.isBlank()) return false;
        if (url.matches("^/university(?:/.*|\\?.*|$)")
                && !url.contains("\\")
                && !url.matches(".*[\\p{Cntrl}].*")) return true;
        try {
            URI uri = URI.create(url);
            return "https".equals(uri.getScheme())
                    && uri.getUserInfo() == null
                    && uri.getPort() == -1
                    && uri.getHost() != null
                    && HOSTS.contains(uri.getHost().toLowerCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public static String url(KnowledgeArticle article) {
        return article.getSourceUrl() != null
                        && article.getSourceUrl().startsWith("/university")
                        && allowed(article.getSourceUrl())
                ? article.getSourceUrl()
                : "/student/guides?q="
                        + URLEncoder.encode(article.getTitle(), StandardCharsets.UTF_8);
    }
}
