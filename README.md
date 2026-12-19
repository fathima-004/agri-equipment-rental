# Dharti360

Spring Boot 4 / Java 21, Maven, and React 19 with Vite.

## Login and account registration

The public login is at http://localhost:5173/. Farmers, sarpanches and operators can register.
Staff accounts sign in with email and password. Administrators use http://localhost:5173/admin/login
and can create staff and admin accounts from that portal.

## Local development (Windows)

In a backend terminal, optionally supply initial administrator credentials before starting.
Use your own email and a password at least 12 characters long.

    $env:DHARTI_ADMIN_EMAIL = "your-admin@example.com"
    $env:DHARTI_ADMIN_PASSWORD = "replace-with-your-own-password"
    cd backend
    .\mvnw.cmd spring-boot:run

The first startup creates the administrator if absent. Reusing the bootstrap variables will not reset an existing account's password.

In a second terminal:

    cd frontend
    npm ci
    npm run dev

Vite proxies API and OAuth requests to Spring Boot on port 8080. The default development database is a
local H2 file under backend/data, independent of the old project. For PostgreSQL, set DB_URL to a
JDBC URL and supply DB_USER and DB_PASSWORD. Hibernate schema updates are intended for development.

## Google sign-in

Create a Google OAuth web application client. Configure http://localhost:5173/login/oauth2/code/google
as its authorized redirect URI for local development. Set the following variables in the backend terminal
before starting Spring Boot:

    $env:SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENT_ID = "<client-id>"
    $env:SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENT_SECRET = "<client-secret>"

Keep real credentials out of Git. Google sign-in uses a verified OIDC identity. A new Google user selects
one of the three public roles. Existing password accounts cannot be taken over by an unrelated
Google identity claiming the same email. Admins and staff use administrator-provisioned credentials.

Use HTTPS and SESSION_SECURE=true in a deployed environment.

## Verification

    cd backend
    .\mvnw.cmd test

    cd ../frontend
    npm run build

The backend login module contains model, repository, service, controller, configuration and response view
packages. The frontend login module contains the page, API client and reusable components.
