# College Event Management System

Manage college events end to end: organizers create events, administrators approve them, students register
(also subject to approval, with capacity limits), organizers mark attendance, and eligible participants download a PDF
participation certificate.

**Stack:** Java 17, Spring Boot 3.3, Spring Security (session based), Spring Data JPA, MySQL 8, OpenPDF, springdoc (Swagger UI), vanilla-JS single-page frontend.

## Contents
1. [Architecture](#architecture) 2. [Design choices](#design-choices) 3. [Prerequisites](#prerequisites)
4. [Run locally](#run-locally) 5. [Run with Docker](#run-with-docker) 6. [Demo credentials](#demo-credentials)
7. [API endpoints](#api-endpoints) 8. [Role walkthrough](#role-by-role-walkthrough) 9. [Testing](#testing)
10. [Troubleshooting](#troubleshooting) 11. [Project layout](#project-layout)

## Architecture

```
 Browser (SPA: static/index.html + js/app.js)          Swagger UI (/swagger-ui.html)
        |  JSON over HTTP, JSESSIONID cookie                   |
        v                                                      v
 +--------------------------- Spring Boot application ---------------------------+
 |  Security filter chain  (session auth, JSON 401/403, role rules)              |
 |        |                                                                      |
 |  Controllers  AuthController  EventController  RegistrationController         |
 |               AdminController DashboardController      (validate DTOs)         |
 |        |  DTO records (request/response, Bean Validation)                      |
 |  Services     UserService  EventService  RegistrationService                  |
 |               CertificateService (PDF)  DashboardService   (@Transactional)    |
 |        |                                                                      |
 |  Repositories UserRepository EventRepository(+Specifications) RegistrationRepo|
 |        |  Spring Data JPA / Hibernate                                         |
 |  Entities     User  Event  Registration                                       |
 |  GlobalExceptionHandler -> one ApiError JSON shape for every failure           |
 +------------------------------------|------------------------------------------+
                                      v
                                  MySQL 8
```

State machines:

```
Event:         DRAFT --submit--> PENDING_APPROVAL --approve--> PUBLISHED
                                       \--reject--> REJECTED --edit--> DRAFT
               (organizer or admin may CANCEL any upcoming, non-cancelled event)
Registration:  PENDING --admin approve--> APPROVED --attendance--> certificate
                  \--admin reject--> REJECTED
               PENDING/APPROVED --student cancel--> CANCELLED (seat released)
```

## Design choices
Where the requirements left room, the simplest option was chosen:

| Topic | Choice |
|---|---|
| Authentication | **Session-based** (server-side HTTP session, `JSESSIONID` cookie, HttpOnly, SameSite=Lax). The SPA logs in via `POST /api/auth/login`. CSRF tokens are disabled because all state-changing endpoints are JSON APIs behind a SameSite cookie (cross-site forms cannot send `application/json`). |
| Frontend | Lightweight SPA in plain HTML/CSS/JS served from `static/` (no Node build, no extra libraries). |
| "Publish" an event | Organizer **submits** a draft; it becomes visible to students only after an admin **approves** it. |
| Editing | Only `DRAFT` or `REJECTED` events can be edited (editing returns it to `DRAFT`). Published events can be cancelled but not edited. |
| Capacity | `PENDING` and `APPROVED` registrations both hold a seat; rejected/cancelled ones release it. The event row is locked (`PESSIMISTIC_WRITE`) while registering so concurrent requests cannot oversell. |
| Registration approval | Done by **administrators** (as specified). Organizers see registrations and mark attendance. |
| Attendance | Allowed once the event start time has passed, for `APPROVED` registrations of `PUBLISHED` events, by the event's organizer (or an admin). |
| Certificate eligibility | Registration `APPROVED` + attended + event `PUBLISHED` + event start in the past. Generated on demand as PDF; certificate number is `CEMS-<eventId>-<registrationId>`. |
| Re-registering | A cancelled registration is re-activated (one row per student/event); a rejected one cannot be re-submitted. |
| Accounts | Students self-register. Organizers/admins are created by an administrator (`POST /api/admin/users`, or the *Users* page). |
| Schema | Hibernate `ddl-auto=update` by default. `sql/schema.sql` and `sql/seed.sql` are provided for manual setup. |
| Tests DB | Integration tests use in-memory H2 (MySQL mode), so they need no running MySQL. |

## Prerequisites
- **Docker route:** Docker + Docker Compose v2 only.
- **Local route:** JDK 17+, Maven 3.9+, MySQL 8 (or run only the `db` service from docker-compose).

## Run locally
1. Create the database and a user (replace the placeholders):
   ```sql
   CREATE DATABASE college_events CHARACTER SET utf8mb4;
   CREATE USER 'cems_user'@'%' IDENTIFIED BY '<your-password>';
   GRANT ALL PRIVILEGES ON college_events.* TO 'cems_user'@'%';
   ```
   (Or start just MySQL: `cp .env.example .env`, edit it, then `docker compose up -d db`.)
2. Provide credentials through environment variables (nothing is hardcoded):
   ```bash
   export DB_USERNAME=cems_user
   export DB_PASSWORD='<your-password>'
   # optional: export DB_URL='jdbc:mysql://localhost:3306/college_events?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC'
   ```
3. Start the app (single command):
   ```bash
   mvn spring-boot:run
   ```
4. Open <http://localhost:8080> (app) and <http://localhost:8080/swagger-ui.html> (API docs).

Demo users, events and registrations are inserted automatically the first time (empty `users` table).
Configuration reference: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JPA_DDL_AUTO` (`update`|`none`), `SERVER_PORT`,
`SEED_ENABLED`, `SEED_ADMIN_PASSWORD`, `SEED_ORGANIZER_PASSWORD`, `SEED_STUDENT_PASSWORD`.

**Manual schema instead of Hibernate:** run `sql/schema.sql` (and optionally `sql/seed.sql` on the empty DB), then start with
`JPA_DDL_AUTO=none SEED_ENABLED=false`.

## Run with Docker
```bash
cp .env.example .env        # then edit the passwords in .env
docker compose up --build   # MySQL + app; app waits for the DB health check
```
App: <http://localhost:8080>. Data persists in the `db-data` volume (`docker compose down -v` wipes it).

## Demo credentials
Created by the seeder (demo only; change them via the `SEED_*` variables or create real accounts and remove these).

| Role | Email | Password |
|---|---|---|
| Administrator | `admin@college.edu` | `Admin@123` |
| Organizer / faculty | `organizer@college.edu` | `Organizer@123` |
| Student | `aarav@college.edu` | `Student@123` |
| Student | `diya@college.edu` | `Student@123` |
| Student | `rohan@college.edu` | `Student@123` |

Seeded scenario: two upcoming published events with pending registrations; *Open Mic Night* is already **full** (2/2);
*Career Guidance Seminar* is **awaiting approval**; *Photography Walk* is a **draft**; *Python Bootcamp (completed)* took place
7 days ago: Aarav is marked present (certificate ready), Diya is approved but not yet marked (organizer can mark her).

## API endpoints
All endpoints except login/register need a session. Errors always use the `ApiError` JSON shape (see `docs/sample-pages/api-samples.md`).
Interactive docs: `/swagger-ui.html` (log in with `POST /api/auth/login` first).

| Method & path | Role | Purpose |
|---|---|---|
| POST `/api/auth/register` | public | Student self-registration |
| POST `/api/auth/login` | public | Start session |
| POST `/api/auth/logout` | any | End session |
| GET `/api/auth/me` | any | Current user |
| GET `/api/dashboard` | any | Role-specific counters |
| GET `/api/events` | any | Published events: `keyword, category, from, to, includePast, page, size` |
| GET `/api/events/{id}` | any | Event (unpublished: owner/admin only) |
| GET `/api/events/mine` | organizer | Own events: `status, keyword, page, size` |
| POST `/api/events` | organizer | Create draft |
| PUT `/api/events/{id}` | organizer (owner) | Edit draft/rejected event |
| POST `/api/events/{id}/submit` | organizer (owner) | Send for approval |
| POST `/api/events/{id}/cancel` | organizer (owner) / admin | Cancel upcoming event |
| POST `/api/events/{id}/registrations` | student | Register (PENDING) |
| GET `/api/events/{id}/my-registration` | student | Own registration (204 if none) |
| GET `/api/events/{id}/registrations` | organizer (owner) / admin | Registrations of an event |
| GET `/api/registrations/mine` | student | Own registrations |
| POST `/api/registrations/{id}/cancel` | student (owner) | Cancel own registration |
| PATCH `/api/registrations/{id}/attendance` | organizer (owner) / admin | `{"attended": true}` |
| GET `/api/registrations/{id}/certificate` | student (owner) / organizer / admin | PDF download |
| GET `/api/admin/events` | admin | All events, filter `status` (queue: `PENDING_APPROVAL`) |
| POST `/api/admin/events/{id}/approve` · `/reject` | admin | Approve / reject (`{"reason": "..."}`) |
| GET `/api/admin/registrations` | admin | Filter `status` (queue: `PENDING`) |
| POST `/api/admin/registrations/{id}/approve` · `/reject` | admin | Approve / reject |
| GET / POST `/api/admin/users` | admin | List / create users with any role |

Status codes: 200/201 success, 204 no content, 400 validation, 401 not logged in/bad credentials, 403 wrong role or not the owner,
404 not found, 409 state conflict (full, duplicate, wrong status, too early/late).

## Role-by-role walkthrough
**Student** - Register or log in -> *Events*: search by keyword, category and date range, page through results -> open an event
and click **Register** (status *Pending*) -> after an admin approves, the status becomes *Approved* -> *My registrations* lets you
cancel before the event or **download the certificate** once you are marked present.

**Organizer** - *New event* (saved as draft) -> *My events*: edit, then **Submit** for approval -> once published, watch
*Registrations* for the event -> after the event starts, press **Mark present** per approved student -> cancel an upcoming event if needed.
A rejected event shows the admin's reason and can be edited and resubmitted.

**Administrator** - *Event approvals* (default filter: pending) -> **Approve** or **Reject** with a reason -> *Registration approvals*
-> approve/reject student registrations (reviewer and timestamp are recorded) -> *Users* to create organizers/admins.

## Testing
```bash
mvn test
```
- `EventServiceTest`, `RegistrationServiceTest`, `CertificateServiceTest`: service-layer unit tests (Mockito).
- `RegistrationFlowIntegrationTest`: full flow through security, controllers, services and H2: create -> submit -> approve -> register
  -> capacity -> approve registration -> attendance -> PDF certificate, plus validation/401 error shapes.

## Troubleshooting
| Symptom | Fix |
|---|---|
| `Could not resolve placeholder 'DB_USERNAME'` | Export `DB_USERNAME` and `DB_PASSWORD` (or use docker compose with `.env`). |
| `Access denied for user` / `Unknown database` | Create the database/user (step 1) and match the credentials. |
| `Communications link failure` | MySQL is not running or `DB_URL` host/port is wrong (in Docker the host is `db`). |
| `Public Key Retrieval is not allowed` | Keep `allowPublicKeyRetrieval=true` in `DB_URL` (default already has it). |
| Port 8080 or 3306 in use | Set `SERVER_PORT` / `DB_HOST_PORT`. |
| Docker: app starts before DB is ready | Compose waits for the DB health check; check `docker compose logs db`. |
| Swagger "Try it out" returns 401 | Call `POST /api/auth/login` in Swagger first (same browser), then retry. |
| Demo data missing | Seeding runs only when `users` is empty and `SEED_ENABLED=true`. |
| Certificate returns 409 | Needs: approved registration, attendance marked by the organizer, event already started. |

## Project layout
```
pom.xml  Dockerfile  docker-compose.yml  .env.example
sql/schema.sql  sql/seed.sql
src/main/java/com/college/events/{config,controller,dto,entity,exception,repository,security,service,util}
src/main/resources/{application.yml,static/index.html,static/css,static/js}
src/test/java/...   src/test/resources/application-test.yml
docs/sample-pages/{screens.md,api-samples.md}
```
