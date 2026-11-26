package edu.myhug.web;

public record SessionUser(Long accountId, String username, String fullName, String role, String campusId, String department) {
    public SessionUser(Long accountId, String username, String fullName, String role, String campusId) {
        this(accountId, username, fullName, role, campusId, null);
    }

    public boolean hasRole(String expected) {
        return role != null && role.equalsIgnoreCase(expected);
    }
}
