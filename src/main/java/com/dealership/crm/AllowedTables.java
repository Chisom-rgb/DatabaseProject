package com.dealership.crm;

import java.util.Set;

public final class AllowedTables {
    public static final Set<String> NAMES = Set.of(
            "CUSTOMER", "VEHICLE_TYPE", "VEHICLE", "SALESPERSON", "SALE_TRANSACTION",
            "MAINTENANCE_PACKAGE", "SERVICE_APPOINTMENT", "SERVICE_TEST", "PART",
            "PACKAGE_TEST_ITEM", "PACKAGE_PART_ITEM", "APPOINTMENT_RENDERED_TEST",
            "APPOINTMENT_PARTS_CONSUMED", "SERVICE_INVOICE"
    );

    private AllowedTables() {}

    public static String require(String table) {
        if (!NAMES.contains(table)) {
            throw new IllegalArgumentException("Unknown table: " + table);
        }
        return table;
    }
}
