package com.example.bookstore.Entity;

public enum Role {
    USER,
    ADMIN,
    STAFF;

    public static boolean hasRole(User user, Role... roles) {
        if (user == null || user.getRole() == null || roles == null) {
            return false;
        }
        String current = user.getRole().trim();
        for (Role role : roles) {
            if (role != null && role.name().equalsIgnoreCase(current)) {
                return true;
            }
        }
        return false;
    }
}
