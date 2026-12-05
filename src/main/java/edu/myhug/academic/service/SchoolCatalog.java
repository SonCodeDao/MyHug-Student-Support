package edu.myhug.academic.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;

@Component
public class SchoolCatalog {
    private final JsonNode data;

    public SchoolCatalog(ObjectMapper mapper) throws IOException {
        try (var input = new ClassPathResource("data/myhug-school.json").getInputStream()) {
            data = mapper.readTree(input);
        }
    }

    public String name() {
        return data.path("school").path("name").asText();
    }

    public String currentTerm() {
        return data.path("school").path("currentTerm").asText();
    }

    public BigDecimal tuitionPerCredit() {
        return data.path("school").path("tuitionPerCredit").decimalValue();
    }

    public int studentCount() {
        return data.path("school").path("studentCount").asInt();
    }

    public JsonNode programs() {
        return data.path("programs");
    }

    public JsonNode courses() {
        return data.path("courses");
    }

    public JsonNode policies() {
        return data.path("policies");
    }
}
