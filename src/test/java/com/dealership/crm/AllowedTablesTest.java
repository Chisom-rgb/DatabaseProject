package com.dealership.crm;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class AllowedTablesTest {
    @Test
    void exposesAllFourteenDealershipTables() {
        assertThat(AllowedTables.NAMES).containsExactlyInAnyOrder(
                "CUSTOMER", "VEHICLE_TYPE", "VEHICLE", "SALESPERSON", "SALE_TRANSACTION",
                "MAINTENANCE_PACKAGE", "SERVICE_APPOINTMENT", "SERVICE_TEST", "PART",
                "PACKAGE_TEST_ITEM", "PACKAGE_PART_ITEM", "APPOINTMENT_RENDERED_TEST",
                "APPOINTMENT_PARTS_CONSUMED", "SERVICE_INVOICE"
        );
    }

    @Test
    void rejectsTablesOutsideTheAllowlist() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> AllowedTables.require("mysql.user"));
    }
}
