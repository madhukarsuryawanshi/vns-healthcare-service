package com.vns.healthcare.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CustomerVendorMigration implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CustomerVendorMigration.class);
    private final JdbcTemplate jdbcTemplate;

    public CustomerVendorMigration(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS vendors ("
                    + "id BIGSERIAL PRIMARY KEY, "
                    + "vendor_name VARCHAR(150) NOT NULL, "
                    + "email_id VARCHAR(150), "
                    + "address VARCHAR(500), "
                    + "mobile_no VARCHAR(20), "
                    + "document_filename VARCHAR(255), "
                    + "document_content_type VARCHAR(120), "
                    + "document_data BYTEA, "
                    + "created_by VARCHAR(100), "
                    + "updated_by VARCHAR(100))");

            jdbcTemplate.execute("ALTER TABLE customers ADD COLUMN IF NOT EXISTS customer_type VARCHAR(20) DEFAULT 'INDIVIDUAL'");
            jdbcTemplate.execute("UPDATE customers SET customer_type = 'INDIVIDUAL' WHERE customer_type IS NULL");
            jdbcTemplate.execute("ALTER TABLE customers ALTER COLUMN customer_type SET DEFAULT 'INDIVIDUAL'");
            jdbcTemplate.execute("ALTER TABLE customers ALTER COLUMN customer_type SET NOT NULL");

            jdbcTemplate.execute("ALTER TABLE customers ADD COLUMN IF NOT EXISTS vendor_id BIGINT");
            jdbcTemplate.execute("DO $$ BEGIN "
                    + "IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_customers_vendor') THEN "
                    + "ALTER TABLE customers ADD CONSTRAINT fk_customers_vendor FOREIGN KEY (vendor_id) REFERENCES vendors(id); "
                    + "END IF; END $$");

            log.info("Ensured vendors table and customers.customer_type/vendor_id columns exist");
        } catch (Exception ex) {
            log.warn("Could not migrate customer vendor columns: {}", ex.getMessage(), ex);
        }
    }
}
