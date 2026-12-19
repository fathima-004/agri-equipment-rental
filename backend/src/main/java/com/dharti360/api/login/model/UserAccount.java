package com.dharti360.api.login.model;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "user_accounts")
public class UserAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(unique = true)
    private String googleSubject;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    protected UserAccount() {}

    public UserAccount(String name, String email, String googleSubject, Role role) {
        this.name = name;
        this.email = email;
        this.googleSubject = googleSubject;
        this.role = role;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getGoogleSubject() { return googleSubject; }
    public Role getRole() { return role; }

    public void linkGoogle(String subject) { this.googleSubject = subject; }
}
