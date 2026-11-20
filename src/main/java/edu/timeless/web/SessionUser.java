package edu.timeless.web;

public record SessionUser(Long accountId, String username, String fullName, String role, String campusId) {
    public boolean hasRole(String expected) {
        return role != null && role.equalsIgnoreCase(expected);
    }
}
