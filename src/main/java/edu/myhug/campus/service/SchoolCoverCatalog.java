package edu.myhug.campus.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import edu.myhug.campus.domain.SchoolPublication;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

@Component("schoolCoverCatalog")
public class SchoolCoverCatalog {
    private static final String IMAGE_ROOT = "/images/school/";
    private static final Map<String, String> EVENT_PHOTOS =
            Map.of(
                    "workshop-java", "lab-photo",
                    "sql-lab", "sql-workshop-photo",
                    "cv-clinic", "cv-clinic-photo",
                    "career-day", "event-photo",
                    "library-tour", "library-photo",
                    "design-review", "design-photo",
                    "english-talk", "language-photo",
                    "sports-day", "sports-photo");
    private static final Set<String> PRODUCT_MARKS =
            Set.of(
                    "eclipse-ide",
                    "temurin-jdk",
                    "vscode",
                    "sql-server",
                    "git",
                    "nodejs",
                    "spring-guides",
                    "java-learn");
    private final Map<String, String> photoSources;

    public SchoolCoverCatalog(ObjectMapper mapper) throws IOException {
        try (var input = new ClassPathResource("data/school-photo-sources.json").getInputStream()) {
            photoSources =
                    Map.copyOf(
                            mapper.readValue(input, new TypeReference<Map<String, String>>() {}));
        }
    }

    public Cover find(SchoolPublication publication) {
        String slug = publication.getSlug();
        return switch (publication.getKind()) {
            case "RESOURCE" -> sourcedCover(slug, "resources", PRODUCT_MARKS.contains(slug));
            case "NEWS", "ROADMAP" -> sourcedCover(slug, "editorial", false);
            case "EVENT" ->
                    EVENT_PHOTOS.containsKey(slug) ? generatedPhoto(EVENT_PHOTOS.get(slug)) : null;
            default -> null;
        };
    }

    private Cover sourcedCover(String slug, String folder, boolean hasMark) {
        String source = photoSources.get(slug);
        if (source == null) return null;
        String path = IMAGE_ROOT + folder + "/" + slug;
        String mark = hasMark ? path + ".svg" : null;
        return new Cover(path + ".jpg", source, mark, false);
    }

    private static Cover generatedPhoto(String name) {
        return new Cover(IMAGE_ROOT + name + ".jpg", null, null, true);
    }

    public record Cover(String imagePath, String sourceUrl, String markPath, boolean generated) {}
}
