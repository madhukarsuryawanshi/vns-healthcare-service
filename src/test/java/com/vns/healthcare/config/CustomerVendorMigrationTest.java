package com.vns.healthcare.config;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class CustomerVendorMigrationTest {

    @Test
    void run_executesCustomerAndVendorSchemaMigration() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        CustomerVendorMigration migration = new CustomerVendorMigration(jdbcTemplate);

        migration.run(null);

        verify(jdbcTemplate).execute(org.mockito.ArgumentMatchers.contains("CREATE TABLE IF NOT EXISTS vendors"));
        verify(jdbcTemplate).execute(org.mockito.ArgumentMatchers.contains("ALTER TABLE customers ADD COLUMN IF NOT EXISTS customer_type"));
        verify(jdbcTemplate).execute(org.mockito.ArgumentMatchers.contains("ALTER TABLE customers ADD COLUMN IF NOT EXISTS vendor_id"));
    }
}
