# Dharti360

Spring Boot 4 with Java 21 and Maven, plus React 19 with Vite.

## Local development

Start the backend from the backend directory:

    .\mvnw.cmd spring-boot:run

With the backend running on port 8080, open a second terminal in frontend:

    npm ci
    npm run dev

Open the Vite URL printed in the terminal. The page checks GET /api/health through the development proxy.

Run backend tests with .\mvnw.cmd test and build the frontend with npm run build.

This is a fresh scaffold. Database configuration and product features will be added during the rebuild.
