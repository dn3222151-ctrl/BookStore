package com.example.bookstore.Entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(name = "username", nullable = false, unique = true, length = 50)
    private String username;

    @Column(name = "password", nullable = false, length = 255)
    private String password;

    @Column(name = "full_name", length = 100)
    private String fullName;

    @Column(name = "email", length = 100)
    private String email;

    @Column(name = "role", length = 20)
    private String role;

    @Column(name = "custom_realm", length = 50)
    private String customRealm;
    /** false = tài khoản bị khóa. NULL (dữ liệu cũ) được coi là đang hoạt động. */
    @Column(name = "active")
    private Boolean active = Boolean.TRUE;

    public boolean isActive() {
        return active == null || active;
    }
    
}
