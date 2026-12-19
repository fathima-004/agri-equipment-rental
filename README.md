# Dharti360

Spring Boot 4 / Java 21, Maven, and React 19 with Vite.

## Local development (Windows)

All users sign in with Google. Farmers, sarpanches and operators can register after signing in.
An administrator can pre-provision approved staff or admin Google email addresses from the admin portal.

Create a Google OAuth web application client at https://console.cloud.google.com/auth/clients.
Register the authorized redirect URI http://localhost:5173/login/oauth2/code/google.
If developing on a different Vite port, register its callback URI too.

Create the ignored file backend/.env.oauth and set the following properties to your actual values.
The backend loads the file when started from its directory.

    spring.security.oauth2.client.registration.google.client-id=YOUR_CLIENT_ID
    spring.security.oauth2.client.registration.google.client-secret=YOUR_CLIENT_SECRET
    DHARTI_ADMIN_EMAIL=YOUR_ADMIN_GOOGLE_EMAIL

The administrator email is optional for regular registration testing. Set it before starting the backend
to create the initial administrator. Staff and administrators must use a registered Gmail or Google
Workspace account to claim an invited email. Google subject identifiers are used thereafter.

Start the backend:

    cd backend
    .\mvnw.cmd spring-boot:run

In a second terminal:

    cd frontend
    npm ci
    npm run dev

Visit http://localhost:5173/ or http://localhost:5173/admin/login. Vite proxies API and OAuth requests
to Spring Boot on port 8080. The default development database is a local H2 file under backend/data.
For PostgreSQL, set DB_URL to a JDBC URL and supply DB_USER and DB_PASSWORD. Flyway manages schema migrations. Use HTTPS and SESSION_SECURE=true when deployed.

## Farmer profiles

Farmer registration collects mobile number, total farm area in acres, village, district, state, required six-digit PIN code and preferred language. The farmers table has a generated numeric ID and a unique account UUID foreign key to
user_accounts. Existing signups receive a profile with empty contact details that can be completed
from the farmer workspace. Name and email come from the linked account. Aadhaar is not collected.
## Verification

    cd backend
    .\mvnw.cmd test

    cd ../frontend
    npm run build

The backend login module contains model, repository, service, controller, configuration and response view
packages. The frontend login module contains the page, API client and reusable components.

Google identity is the primary key of user_accounts, and role is assigned once at registration or
invitation claim. The separate account_invitations table holds pending staff/admin invitations until
a verified Google identity claims them. The UUID remains a unique application identifier.

After Google sign-in, the server redirects registered users to /farmer, /sarpanch, /operator,
/staff or /admin using the saved account role. New Google users choose a public registration role.
The frontend also corrects a signed-in user who navigates to a different workspace URL.

## Sarpanch and Operator profiles

Both collect a mobile number, village/locality, district, state, mandatory six-digit PIN code and
preferred language. Sarpanch registration also asks for the gram panchayat name. Operators select
the equipment they can operate and enter their years of experience. Each profile has its own numeric
ID and a unique foreign key to user_accounts. Existing accounts can complete their profile from the
role workspace. Self-registered roles do not imply official or professional certification.

## Operator-required equipment

The equipment catalogue marks self-propelled categories with requires_operator. Currently Tractor
and Harvester require operators. Seed drills and straw reapers are tractor-mounted attachments.

operator_equipment stores one row per physical unit, with a generated serial ID and a unique link
to the inventory machine ID. Optional fields include manufacturer serial, vehicle registration,
chassis number, make/model/year, condition and notes, odometer kilometres, engine operating hours,
fuel type, mileage (km/litre), consumption (litres/hour), and inspection/service dates.
Missing readings and registrations remain null until staff records them.

Staff and admins can list and update records using /api/staff/operator-equipment or
/api/admin/operator-equipment. Operator allocation remains separate from the equipment record.

Non-operator equipment is stored in non_operator_equipment with the same shared serial ID sequence,
inventory unit ID, catalogue type, category (tool, attachment or other), manufacturer serial, make,
model, manufacture year, condition, specifications, compatibility notes, hours used and service/inspection dates.
Staff or admins can list and update the records at /api/staff/non-operator-equipment or
/api/admin/non-operator-equipment. The seeded seed drills and straw reapers are classified as attachments.
Both equipment tables have hours_used for recorded usage, separate from operator equipment engine_hours.
