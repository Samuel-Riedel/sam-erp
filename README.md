# SAM ERP

SAM (Modular Administrative System) is a web app for inventory, sales and customer follow-up, built for a family-run cleaning-products business in Honduras.

It answers two everyday questions: **what do we have in stock?** and **which customers should we contact today because they are probably running out?**

**Status:** deployed and in active development. The interface is in Spanish, the language of its users. SAM tracks quantities, not money: it has no prices, invoicing or accounting.

## Features

- **Stock control.** Record stock coming in and going out, one product or many at once. Stock can never go negative, and low or out-of-stock products are counted on the home screen.
- **Sales.** Tap products into a basket, confirm, and share the summary with the customer on WhatsApp. New customers can be created during the sale.
- **Repurchase reminders.** Each sale to a customer sets the date they are likely to buy again, based on their own cycle (30 days by default). Customers who are due or overdue appear in a "to contact" list with WhatsApp and call links.
- **Customers.** Wholesale and retail, purchase history, accent-insensitive search.
- **Products.** Categories with their own codes (for example `CAS-0001`), optional photos, and a drawing for products without one.
- **History.** A ledger of every stock movement: who, when (Honduras time) and why.
- **Accounts.** Three roles, login with username or email, password change and reset.
- **Installable.** A PWA for phones and computers, with 17 color themes and dark mode.

## Tech stack

| Layer | Technology |
| --- | --- |
| Backend | Java 21, Spring Boot 4.2 (Web MVC, Validation, Security) |
| Data | PostgreSQL 16, Spring Data JPA, plain SQL for reports, Flyway migrations |
| Frontend | HTML, JavaScript modules (no framework), Tailwind CSS 4, PWA |
| Testing | JUnit 5 and Testcontainers against a real PostgreSQL, 150+ tests |
| Production | Docker Compose, Caddy (HTTPS), Google Cloud `e2-micro` VM |

## Engineering highlights

- **No overselling.** The product row is locked (`SELECT ... FOR UPDATE`) before its stock changes. Multi-product orders lock rows in id order, so two simultaneous orders cannot deadlock. A `CHECK` constraint backs this up in the database.
- **Append-only ledger.** A PostgreSQL trigger rejects deleting or rewriting stock movements. Mistakes are fixed with a new, compensating movement.
- **Rules enforced in the database too.** For example, a partial unique index allows only one open reminder per customer and product.
- **Time zones.** The business runs on Honduras time (UTC-6) while SAM is developed in Spain, so the JVM, the database and the UI are all pinned to `America/Tegucigalpa`.
- **Security.** Stateless JWT login (12-hour tokens), BCrypt password hashes and a role hierarchy (`SUPER_USER` > `ADMIN` > `USER`). The account is checked on every request, so deactivating it takes effect at once, and changing a password closes older sessions. A Content Security Policy blocks third-party and inline scripts.
- **Fits a tiny server.** Production runs on a VM with 1 GB of RAM: fixed 256 MB heap, serial garbage collector and a small connection pool.

## Running it locally

You need Java 21, PostgreSQL 16 and, for the tests, Docker.

1. Create the database and its role as a PostgreSQL superuser, then set the role's password (adjust user and host to your setup):

   ```bash
   psql -U postgres -d postgres -f database/00_provision_sam_db.sql
   psql -U postgres -d postgres -c '\password sam_user'
   ```

2. Create your `.env` file and fill in `DB_PASSWORD` and `JWT_SECRET` (the file explains how to generate it):

   ```bash
   cp .env.example .env
   ```

3. Build the app:

   ```bash
   ./mvnw package -DskipTests
   ```

4. Start it with the variables that create your first account. They are only used while there are no accounts, and the password needs 12 to 72 characters:

   ```bash
   SAM_PRIMERA_CUENTA_USERNAME=admin \
   SAM_PRIMERA_CUENTA_NOMBRE=Admin \
   SAM_PRIMERA_CUENTA_PASSWORD='choose-a-long-password' \
   java -jar target/sam-erp-0.0.1-SNAPSHOT.jar
   ```

5. Open <http://localhost:8080>.

`./mvnw spring-boot:run` starts with the `dev` profile, which also loads demo data. The password of its demo accounts is not published, so use the steps above for your own copy.

### Tests

```bash
./mvnw test
```

Testcontainers starts a throwaway PostgreSQL in Docker. No `.env` file is needed and your database is not touched.

### Styles

The compiled CSS is committed, so building the app does not need Node. Only if you change styles:

```bash
npm install && npm run css
```

## API overview

Send the token from the login as `Authorization: Bearer <token>`. Errors come back as Problem Details (RFC 9457). Each role includes the ones below it.

| Endpoint | What it does | Minimum role |
| --- | --- | --- |
| `POST /api/auth/login` | Log in and get a token | public |
| `GET /api/auth/me`, `PATCH /api/auth/password` | Your own account | `USER` |
| `GET /api/productos`, `GET /api/categorias` | Catalogue | `USER` |
| `POST`, `PUT /api/productos`, `POST /api/categorias` | Manage products and categories | `ADMIN` |
| `GET /api/productos/{id}/imagen` | Product photo | `USER` |
| `PUT`, `DELETE /api/productos/{id}/imagen` | Change or remove a photo | `ADMIN` |
| `GET`, `POST`, `PUT /api/clientes` | Customers | `USER` |
| `DELETE /api/clientes/{id}` | Delete a customer with no movements | `SUPER_USER` |
| `POST /api/inventario/movimientos`, `POST /api/inventario/pedidos` | Stock in or out, one or many products | `USER` |
| `GET /api/inventario/movimientos` | History, filtered by product or customer | `USER` |
| `GET /api/inventario/ventas/resumen` | Sales between two dates | `USER` |
| `GET /api/inventario/recompras-pendientes` | Customers to contact | `USER` |
| `PATCH /api/inventario/recompras/{id}/atender` | Mark a customer as contacted | `USER` |
| `/api/usuarios` | Manage accounts (an `ADMIN` only manages `USER` accounts) | `ADMIN` |

## Deployment

Production is a Google Cloud free-tier VM running three containers: the app, PostgreSQL 16 and Caddy for HTTPS. The database has no published port.

```bash
cp .env.prod.example .env.prod   # fill in the secrets
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

The step-by-step server setup is in [deploy/GUIA-GOOGLE-ES.md](deploy/GUIA-GOOGLE-ES.md) (in Spanish). A daily `pg_dump` backup is made and copied to a separate server ([deploy/copias/](deploy/copias/)).

## Project layout

```text
src/main/java/com/sam/erp/
  usuarios/     accounts, roles, login tokens
  inventario/   products, categories, stock movements, reminders
  clientes/     customer directory
  config/       security, error handling, clock
src/main/resources/db/migration/   Flyway migrations
src/main/resources/static/         the web app (PWA)
src/test/java/                     tests
deploy/                            server setup, Caddy, backups
```

Changes are listed in [CHANGELOG.md](CHANGELOG.md), written in Spanish for the business owner.

## How it was built

SAM is developed with AI assistance (Claude Code), which is why commits carry a co-author trailer.
