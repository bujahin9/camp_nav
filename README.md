# Smart Campus Navigation System
Final version for submission.

A client-server web application that helps students and visitors find rooms and facilities on campus.
Built for SEN5002 Agile Development and DevOps (PORT1).

- **Server:** Java 17 + Spring Boot REST API
- **Client:** HTML/JavaScript web page served by the server
- **DevOps:** Maven build, JUnit/MockMvc automated tests, Docker, GitHub Actions CI

## Features

- Search rooms by code, building or facility
- Filter to show step-free (accessible) locations only
- Admin mode: admins log in and add new rooms

## Running the app

### With Docker (recommended)

```bash
docker compose up -d --build
```

Open http://localhost:8080. Stop it with `"docker compose down"`.

### With Maven / Java

```bash
mvn clean package
java -jar target/campus-nav-1.0.jar
```

> On some Windows machines Java needs an extra option to start the web server:
> `java "-Djdk.net.unixdomain.tmpdir=C:\some\short\folder" -jar target/campus-nav-1.0.jar`

## Running the tests

```bash
mvn test
```

## REST API

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| GET | `/api/search?q=<text>&accessible=<true/false>` | None | Search rooms |
| POST | `/api/admin/login` | None | Body `{"id": "...", "password": "..."}`, returns `{"token": "..."}` |
| GET | `/api/admin/verify` | Bearer token | Check a session is still valid |
| POST | `/api/admin/add-room` | Bearer token | Add a room (`code`, `building`, `floor`, `facilities`, `accessible`) |
| POST | `/api/admin/logout` | Bearer token | End the session |

## Security measures

- Admin login with ID and password; the password is stored only as a SHA-256 hash and compared in constant time
- Random session keys that expire after 1 hour, removed on logout
- All admin endpoints reject missing, fake or expired sessions (HTTP 401)
- Input validation on new rooms (required fields, no negative floors, no duplicate codes)
- Output escaping in the web page to prevent cross-site scripting (XSS)

## Project structure

```
src/main/java/com/campus/CampusApplication.java   Server: REST API and admin login
src/main/resources/static/index.html              Client: web page
src/test/java/com/campus/CampusApplicationTests.java  Automated tests
Dockerfile, compose.yaml                          Docker setup
.github/workflows/ci.yml                          GitHub Actions CI pipeline
```
