package com.dealership.crm;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import javax.sql.DataSource;
import java.sql.*;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
public class DatabaseController {
    private final JdbcTemplate jdbc;
    private final DataSource dataSource;

    public DatabaseController(JdbcTemplate jdbc, DataSource dataSource) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    @GetMapping("/tables")
    public List<Map<String, Object>> tables() {
        return AllowedTables.NAMES.stream().sorted().map(table -> {
            TableSchema schema = schema(table);
            return Map.<String, Object>of("name", table, "primaryKey", schema.primaryKey());
        }).toList();
    }

    @GetMapping("/tables/{table}/schema")
    public TableSchema getSchema(@PathVariable String table) {
        return schema(allowedTable(table));
    }

    @GetMapping("/tables/{table}/rows")
    public List<Map<String, Object>> rows(@PathVariable String table,
                                          @RequestParam(defaultValue = "") String search,
                                          @RequestParam(defaultValue = "200") int limit) {
        String safeTable = allowedTable(table);
        TableSchema schema = schema(safeTable);
        String quote = quoteString();
        List<ColumnSchema> searchable = schema.columns().stream()
                .filter(column -> isTextType(column.jdbcType()))
                .toList();
        String where = "";
        List<Object> args = new ArrayList<>();
        if (!search.isBlank() && !searchable.isEmpty()) {
            where = " WHERE " + searchable.stream()
                    .map(column -> quote(column.name(), quote) + " LIKE ?")
                    .collect(Collectors.joining(" OR ", "(", ")"));
            searchable.forEach(column -> args.add("%" + search + "%"));
        }
        String order = schema.primaryKey().isEmpty() ? "" : " ORDER BY " +
                schema.primaryKey().stream().map(key -> quote(key, quote)).collect(Collectors.joining(", "));
        args.add(Math.max(1, Math.min(limit, 1000)));
        return jdbc.queryForList("SELECT * FROM " + quote(safeTable, quote) + where + order + " LIMIT ?", args.toArray());
    }

    @PostMapping("/tables/{table}/rows")
    public Map<String, Object> create(@PathVariable String table, @RequestBody Map<String, Object> body) {
        String safeTable = allowedTable(table);
        TableSchema schema = schema(safeTable);
        Map<String, Object> values = writableValues(body, schema, true);
        if (values.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide at least one writable column");
        }
        String quote = quoteString();
        String columns = values.keySet().stream().map(name -> quote(name, quote)).collect(Collectors.joining(", "));
        String placeholders = values.keySet().stream().map(ignored -> "?").collect(Collectors.joining(", "));
        jdbc.update("INSERT INTO " + quote(safeTable, quote) + " (" + columns + ") VALUES (" + placeholders + ")",
                values.values().toArray());
        return Map.of("created", true);
    }

    @PutMapping("/tables/{table}/rows")
    public Map<String, Object> update(@PathVariable String table,
                                      @RequestParam String key,
                                      @RequestBody Map<String, Object> body) {
        String safeTable = allowedTable(table);
        TableSchema schema = schema(safeTable);
        Map<String, Object> keyValues = parseKey(key, schema);
        Map<String, Object> values = writableValues(body, schema, false);
        if (values.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide at least one non-key column to update");
        }
        String quote = quoteString();
        String assignments = values.keySet().stream().map(name -> quote(name, quote) + " = ?")
                .collect(Collectors.joining(", "));
        String predicate = keyPredicate(schema.primaryKey(), quote);
        List<Object> args = new ArrayList<>(values.values());
        args.addAll(schema.primaryKey().stream().map(keyValues::get).toList());
        int changed = jdbc.update("UPDATE " + quote(safeTable, quote) + " SET " + assignments + " WHERE " + predicate,
                args.toArray());
        if (changed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Row not found");
        return Map.of("updated", true);
    }

    @DeleteMapping("/tables/{table}/rows")
    public Map<String, Object> delete(@PathVariable String table, @RequestParam String key) {
        String safeTable = allowedTable(table);
        TableSchema schema = schema(safeTable);
        Map<String, Object> keyValues = parseKey(key, schema);
        List<Object> args = schema.primaryKey().stream().map(keyValues::get).toList();
        int changed = jdbc.update("DELETE FROM " + quote(safeTable, quoteString()) + " WHERE " +
                keyPredicate(schema.primaryKey(), quoteString()), args.toArray());
        if (changed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Row not found");
        return Map.of("deleted", true);
    }

    // ── Analytics ────────────────────────────────────────────────────────────
    private static final Map<String, String> ANALYTICS_QUERIES = Map.of(
        "top-salespeople",
            "SELECT sp.EmployeeID, sp.Name AS Salesperson, COUNT(st.SaleID) AS TotalSales, " +
            "SUM(st.TotalAmount) AS TotalRevenue " +
            "FROM SALESPERSON sp " +
            "LEFT JOIN SALE_TRANSACTION st ON sp.EmployeeID = st.EmployeeID " +
            "GROUP BY sp.EmployeeID, sp.Name ORDER BY TotalRevenue DESC",

        "revenue-by-vehicle-type",
            "SELECT vt.Make, vt.Model, vt.Year, COUNT(st.SaleID) AS UnitsSold, " +
            "SUM(st.TotalAmount) AS TotalRevenue, AVG(st.SalePrice) AS AvgSalePrice " +
            "FROM VEHICLE_TYPE vt " +
            "LEFT JOIN VEHICLE v ON vt.VehicleTypeID = v.VehicleTypeID " +
            "LEFT JOIN SALE_TRANSACTION st ON v.VIN = st.VIN " +
            "GROUP BY vt.VehicleTypeID, vt.Make, vt.Model, vt.Year ORDER BY TotalRevenue DESC",

        "open-appointments",
            "SELECT sa.AppointmentID, CONCAT(c.FirstName,' ',c.LastName) AS Customer, " +
            "sa.VIN, mp.PackageName AS Package, sa.ScheduledDateTime, sa.ServiceStatus " +
            "FROM SERVICE_APPOINTMENT sa " +
            "JOIN CUSTOMER c ON sa.CustomerID = c.CustomerID " +
            "LEFT JOIN MAINTENANCE_PACKAGE mp ON sa.PackageID = mp.PackageID " +
            "WHERE sa.ServiceStatus NOT IN ('Completed','Invoiced','Cancelled') " +
            "ORDER BY sa.ScheduledDateTime",

        "parts-usage",
            "SELECT p.PartNumber, p.PartName, SUM(apc.QuantityUsed) AS TotalUsed, " +
            "SUM(apc.TotalPartAmount) AS TotalBilled, p.QuantityOnHand AS StockRemaining " +
            "FROM PART p " +
            "LEFT JOIN APPOINTMENT_PARTS_CONSUMED apc ON p.PartNumber = apc.PartNumber " +
            "GROUP BY p.PartNumber, p.PartName, p.QuantityOnHand ORDER BY TotalUsed DESC",

        "invoice-summary",
            "SELECT si.InvoiceID, CONCAT(c.FirstName,' ',c.LastName) AS Customer, " +
            "sa.VIN, si.InvoiceDate, si.TotalLaborCost, si.TotalPartsCost, " +
            "si.TaxAmount, si.TotalInvoiceAmount, si.PaymentStatus " +
            "FROM SERVICE_INVOICE si " +
            "JOIN SERVICE_APPOINTMENT sa ON si.AppointmentID = sa.AppointmentID " +
            "JOIN CUSTOMER c ON sa.CustomerID = c.CustomerID " +
            "ORDER BY si.InvoiceDate DESC",

        "package-popularity",
            "SELECT mp.PackageName, COUNT(sa.AppointmentID) AS TimesBooked, " +
            "SUM(CASE WHEN sa.ServiceStatus='Completed' THEN 1 ELSE 0 END) AS Completed, " +
            "SUM(CASE WHEN sa.ServiceStatus='Invoiced' THEN 1 ELSE 0 END) AS Invoiced " +
            "FROM MAINTENANCE_PACKAGE mp " +
            "LEFT JOIN SERVICE_APPOINTMENT sa ON mp.PackageID = sa.PackageID " +
            "GROUP BY mp.PackageID, mp.PackageName ORDER BY TimesBooked DESC",

        "customer-vehicle-history",
            "SELECT CONCAT(c.FirstName,' ',c.LastName) AS Customer, c.Email, c.Phone, " +
            "v.VIN, CONCAT(vt.Year,' ',vt.Make,' ',vt.Model) AS Vehicle, " +
            "COUNT(sa.AppointmentID) AS ServiceVisits, " +
            "MAX(sa.ScheduledDateTime) AS LastVisit " +
            "FROM CUSTOMER c " +
            "LEFT JOIN SERVICE_APPOINTMENT sa ON c.CustomerID = sa.CustomerID " +
            "LEFT JOIN VEHICLE v ON sa.VIN = v.VIN " +
            "LEFT JOIN VEHICLE_TYPE vt ON v.VehicleTypeID = vt.VehicleTypeID " +
            "GROUP BY c.CustomerID, c.FirstName, c.LastName, c.Email, c.Phone, v.VIN, vt.Year, vt.Make, vt.Model " +
            "ORDER BY LastVisit DESC"
    );

    @GetMapping("/analytics")
    public List<Map<String, Object>> analyticsNames() {
        return ANALYTICS_QUERIES.keySet().stream().sorted()
                .map(name -> Map.<String, Object>of("name", name))
                .toList();
    }

    @GetMapping("/analytics/{name}")
    public List<Map<String, Object>> analytics(@PathVariable String name) {
        String sql = ANALYTICS_QUERIES.get(name);
        if (sql == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown analytics query: " + name);
        return jdbc.queryForList(sql);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> databaseError(DataAccessException exception) {
        HttpStatus status = exception instanceof DataIntegrityViolationException
                ? HttpStatus.CONFLICT : HttpStatus.INTERNAL_SERVER_ERROR;
        String message = exception.getMostSpecificCause() == null
                ? "Database operation failed" : exception.getMostSpecificCause().getMessage();
        return ResponseEntity.status(status).body(Map.of("error", message == null ? "Database operation failed" : message));
    }

    private String allowedTable(String table) {
        try {
            return AllowedTables.require(table);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        }
    }

    private TableSchema schema(String table) {
        String safeTable = AllowedTables.require(table);
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metadata = connection.getMetaData();
            String catalog = connection.getCatalog();
            Map<Integer, String> primaryKeys = new TreeMap<>();
            try (ResultSet keys = metadata.getPrimaryKeys(catalog, null, safeTable)) {
                while (keys.next()) primaryKeys.put(keys.getInt("KEY_SEQ"), keys.getString("COLUMN_NAME"));
            }
            Map<String, ForeignKey> foreignKeys = new HashMap<>();
            try (ResultSet keys = metadata.getImportedKeys(catalog, null, safeTable)) {
                while (keys.next()) {
                    foreignKeys.put(keys.getString("FKCOLUMN_NAME"),
                            new ForeignKey(keys.getString("PKTABLE_NAME"), keys.getString("PKCOLUMN_NAME")));
                }
            }
            List<ColumnSchema> columns = new ArrayList<>();
            try (ResultSet result = metadata.getColumns(catalog, null, safeTable, null)) {
                while (result.next()) {
                    String name = result.getString("COLUMN_NAME");
                    columns.add(new ColumnSchema(
                            name, result.getString("TYPE_NAME"), result.getInt("DATA_TYPE"),
                            result.getInt("COLUMN_SIZE"), result.getInt("DECIMAL_DIGITS"),
                            result.getInt("NULLABLE") != DatabaseMetaData.columnNoNulls,
                            "YES".equalsIgnoreCase(result.getString("IS_AUTOINCREMENT")),
                            "YES".equalsIgnoreCase(result.getString("IS_GENERATEDCOLUMN")),
                            primaryKeys.containsValue(name), result.getString("COLUMN_DEF"),
                            foreignKeys.containsKey(name) ? foreignKeys.get(name).table() : null,
                            foreignKeys.containsKey(name) ? foreignKeys.get(name).column() : null
                    ));
                }
            }
            if (columns.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found in configured database");
            List<String> primaryKey = List.copyOf(primaryKeys.values());
            if (primaryKey.isEmpty()) throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "CRUD requires a primary key on " + safeTable);
            return new TableSchema(safeTable, columns, primaryKey);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not read database metadata", exception);
        }
    }

    private Map<String, Object> writableValues(Map<String, Object> body, TableSchema schema, boolean create) {
        Map<String, ColumnSchema> columns = schema.columns().stream()
                .collect(Collectors.toMap(ColumnSchema::name, column -> column));
        Map<String, Object> values = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : body.entrySet()) {
            ColumnSchema column = columns.get(entry.getKey());
            if (column == null) throw new IllegalArgumentException("Unknown column: " + entry.getKey());
            if (column.generated()) throw new IllegalArgumentException("Column cannot be changed: " + entry.getKey());
            if (create && column.autoIncrement()) continue;
            if (!create && (column.primaryKey() || column.autoIncrement()))
                throw new IllegalArgumentException("Column cannot be changed: " + entry.getKey());
            values.put(entry.getKey(), entry.getValue());
        }
        return values;
    }

    private Map<String, Object> parseKey(String key, TableSchema schema) {
        if (schema.primaryKey().isEmpty()) throw new IllegalArgumentException("Table has no primary key");
        try {
            Map<String, Object> values = new com.fasterxml.jackson.databind.ObjectMapper().readValue(key, Map.class);
            if (!values.keySet().equals(new HashSet<>(schema.primaryKey()))) {
                throw new IllegalArgumentException("Key must contain exactly: " + String.join(", ", schema.primaryKey()));
            }
            return values;
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            throw new IllegalArgumentException("Key must be a JSON object", exception);
        }
    }

    private String keyPredicate(List<String> keys, String quote) {
        return keys.stream().map(key -> quote(key, quote) + " = ?").collect(Collectors.joining(" AND "));
    }

    private String quoteString() {
        try (Connection connection = dataSource.getConnection()) {
            String quote = connection.getMetaData().getIdentifierQuoteString();
            return quote == null || quote.isBlank() ? "`" : quote.trim();
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not read database identifier rules", exception);
        }
    }

    private String quote(String identifier, String quote) {
        return quote + identifier.replace(quote, quote + quote) + quote;
    }

    private boolean isTextType(int jdbcType) {
        return switch (jdbcType) {
            case Types.CHAR, Types.VARCHAR, Types.LONGVARCHAR, Types.NCHAR, Types.NVARCHAR, Types.LONGNVARCHAR -> true;
            default -> false;
        };
    }

    private record ForeignKey(String table, String column) {}

    public record TableSchema(String name, List<ColumnSchema> columns, List<String> primaryKey) {}

    public record ColumnSchema(String name, String typeName, int jdbcType, int size, int decimalDigits,
                               boolean nullable, boolean autoIncrement, boolean generated, boolean primaryKey,
                               String defaultValue, String foreignTable, String foreignColumn) {}
}
