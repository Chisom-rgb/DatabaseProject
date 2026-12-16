# Dealership CRM

Dealership CRM is a Spring Boot web application for managing the dealership database through a browser. It uses Java, Spring Web, JDBC, and MySQL. The browser sends requests to the Java API, which reads and changes records in MySQL. Changes made through the site are stored in the database; this is not a database administration interface.

The app exposes create, search/read, update, and delete actions for all 14 tables in the supplied schema. It uses the database's primary-key and foreign-key metadata to build forms, including forms for tables with composite keys. Foreign-key dropdowns let users connect records across the schema.

## Requirements

- JDK 17 or newer
- MySQL 8 or newer
- IntelliJ IDEA with Maven support, or Maven 3.8+

## Set up MySQL

The SQL script is included at `src/main/resources/dealership_crm.sql` and at the repository root. It creates the `dealership_crm` database, its 14 tables, and sample data.

> **Warning:** The script begins with `DROP DATABASE IF EXISTS dealership_crm`. Running it again deletes and recreates that database, including any data you have added. Back up data before rerunning it.

In MySQL Workbench, open `src/main/resources/dealership_crm.sql`, connect to your local MySQL server, and execute the script. Alternatively, from the repository root run:

```sh
mysql -u root -p < src/main/resources/dealership_crm.sql
```

Confirm the database has 14 tables:

```sh
mysql -u root -p -e 'USE dealership_crm; SHOW TABLES;'
```

The app does not execute or reset the SQL script when it starts.

## Configure and run

The defaults in `src/main/resources/application.properties` connect to MySQL at `localhost:3306`, use database `dealership_crm`, and use user `root` with an empty password. Change these settings for your local MySQL account. To avoid saving a password in the repository, set environment variables instead:

```sh
export MYSQL_URL='jdbc:mysql://localhost:3306/dealership_crm'
export MYSQL_USER='root'
export MYSQL_PASSWORD='your-local-mysql-password'
```

In IntelliJ IDEA:

1. Clone the GitHub repository with **Get from VCS**, or open the cloned project folder.
2. Open the Maven project (`pom.xml`) and let IntelliJ load dependencies.
3. Ensure MySQL is running and the schema has been loaded.
4. Open `src/main/java/com/dealership/crm/DealershipCrmApplication.java` and run `DealershipCrmApplication`.
5. Open [http://localhost:8080](http://localhost:8080).

Or run it from a terminal:

```sh
mvn spring-boot:run
```

If the page loads but says it cannot load tables, check that MySQL is running, the SQL script has been executed, and the connection settings match your local server.

## Using the application

### Choose a data area and search

The top **Select a data area** menu switches between the 14 database tables. The grid shows records and their columns. Use **Search text fields** to filter by text values such as names, VINs, part numbers, or statuses; press Enter or click **Search**. Search applies to text columns in the selected table. **Refresh** reloads that table from MySQL.

The initial list is limited to 200 rows for responsiveness. The API accepts a maximum list limit of 1,000 records.

### Add a record

1. Select the table that should receive the new record.
2. Click **Add new record**.
3. Fill in the required fields. Database-generated identifiers are assigned by MySQL.
4. For a foreign-key field, choose an existing related record from the dropdown. Optional relationships include a **None** choice.
5. Click **Create record**. The grid reloads from the database, and a status message confirms success or explains the error.

### Edit a record

1. Find the row using the table selector and search.
2. Click **Edit** on that row.
3. Change the editable fields. Primary-key columns are displayed but locked so the row's identity stays stable.
4. Click **Save changes**. The updated row is fetched back from MySQL and shown in the grid.

Pure junction tables such as `PACKAGE_TEST_ITEM` have only key columns, so their relationship is created or removed rather than edited in place. `PACKAGE_PART_ITEM` and appointment junction tables also contain non-key values that can be updated.

### Delete a record

Click **Delete** and confirm. MySQL foreign-key rules may prevent deleting a record that is still referenced by another record; the app displays the database error instead of silently removing related data.

## Table and relationship guide

Use the selector to visit each area. Relationship fields show the referenced table in their label; choose an existing record in the dropdown to connect it.

| Table | What it manages | Relationships |
|---|---|---|
| `CUSTOMER` | Customer name, contact details, and address | Referenced by sales and service appointments |
| `VEHICLE_TYPE` | Vehicle make, model, year, and body style | Referenced by vehicles |
| `VEHICLE` | VIN, mileage, color, trim, cost, and inventory status | Belongs to a vehicle type; referenced by sales and appointments |
| `SALESPERSON` | Employee name and phone | Referenced by sale transactions |
| `SALE_TRANSACTION` | Sale date, prices, fees, payment method, and total | Links one customer, vehicle, and salesperson; each VIN can appear in only one sale |
| `MAINTENANCE_PACKAGE` | Named service package, description, labor hours, and fee | Linked to package tests and parts; optionally selected for appointments |
| `SERVICE_APPOINTMENT` | Scheduled service, drop-off/pick-up times, and status | Links a customer and vehicle; optionally links a maintenance package |
| `SERVICE_TEST` | Diagnostic or inspection test, standard fee, and duration | Linked to packages and performed tests |
| `PART` | Part number, cost, retail price, and inventory quantity | Linked to package contents and parts consumed during appointments |
| `PACKAGE_TEST_ITEM` | Which tests belong to a maintenance package | Composite key links `MAINTENANCE_PACKAGE` and `SERVICE_TEST` |
| `PACKAGE_PART_ITEM` | Which parts and quantities belong to a package | Composite key links `MAINTENANCE_PACKAGE` and `PART` |
| `APPOINTMENT_RENDERED_TEST` | Test results, performed time, and labor charges | Composite key links an appointment and a service test |
| `APPOINTMENT_PARTS_CONSUMED` | Parts used, quantity, billed price, and total | Composite key links an appointment and a part |
| `SERVICE_INVOICE` | Invoice date, labor/parts/tax totals, and payment status | One invoice is linked to one service appointment |

The relationship workflow can be demonstrated end-to-end: create a customer, vehicle type, and vehicle; link the vehicle to its type; create an appointment linking that customer and vehicle; add performed tests and consumed parts; then create an invoice for the appointment. Sales similarly link a customer, vehicle, and salesperson.

## Suggested recording walkthrough

Record the browser at `http://localhost:8080` with the app connected to your local MySQL database. Narrate what each field and relationship means. Capture real application screens; do not use MySQL Workbench as a substitute for the website interactions.

1. Show the home page and explain the table selector, search, refresh, grid, and record actions.
2. Demonstrate search in `CUSTOMER`, open a customer record, change a contact field, save it, and show the refreshed value.
3. Add a new customer through the site and show it appearing in the customer grid.
4. Select `VEHICLE_TYPE`, add a type, then select `VEHICLE` and add a vehicle using the type dropdown.
5. Select `SALESPERSON`, then add a `SALE_TRANSACTION` linking the customer, vehicle, and salesperson.
6. Visit `MAINTENANCE_PACKAGE`, `SERVICE_TEST`, and `PART`; add sample records and explain their fields.
7. Add rows in `PACKAGE_TEST_ITEM` and `PACKAGE_PART_ITEM` to show the package-to-test and package-to-part relationships.
8. Add a `SERVICE_APPOINTMENT` that links a customer and vehicle, then show `APPOINTMENT_RENDERED_TEST` and `APPOINTMENT_PARTS_CONSUMED` linked to that appointment.
9. Create a `SERVICE_INVOICE` for the appointment and explain the payment status and totals.
10. Demonstrate editing a non-key value in one junction table, such as a package part quantity, and show the change in the refreshed table.
11. Demonstrate deleting a test record that is not referenced, then show a relationship-protected delete error for a referenced record.
12. Finish by revisiting the related rows and show that the changes made through the website are still present.

Use sample records that satisfy the database constraints (unique VINs, package names, and key combinations; valid foreign keys; non-negative amounts and quantities). Remove any demonstration records you do not want to keep.

## Screenshots for the how-to manual

Take screenshots from the running app after the database is connected. Include a short caption and explain what the reader should notice in each image. Do not submit a screenshot without describing the action and its result.

- **Home and table selector:** identify where each database area is selected.
- **Search and results:** show the search text and matching row; explain that search filters text fields in the current table.
- **Create customer:** show completed form fields, then the saved customer in the refreshed grid.
- **Edit record:** show an editable field before/after updating and the resulting status message.
- **Foreign-key dropdown:** show a vehicle linked to a vehicle type or an appointment linked to a customer and vehicle.
- **Composite-key relationship:** show a package-test or appointment-part row and explain which records its key connects.
- **Service workflow:** show an appointment, its performed test/parts rows, and its invoice.
- **Delete and constraint feedback:** show the confirmation and the result, including a protected-delete error where appropriate.
- **All tables:** capture the selector/grid for every table at least once, with a caption naming the table and describing its purpose.

## Developer checks

Run the automated unit tests:

```sh
mvn test
```

These tests verify the 14-table allowlist and rejection of tables outside it. A live CRUD demonstration additionally requires the local MySQL schema to be loaded and should be recorded through the website.
