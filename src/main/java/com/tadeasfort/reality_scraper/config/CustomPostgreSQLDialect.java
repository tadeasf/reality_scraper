package com.tadeasfort.reality_scraper.config;

import org.hibernate.dialect.PostgreSQLDialect;

/**
 * Custom PostgreSQL dialect that disables enum check constraints
 * to allow dynamic enum updates without database schema changes
 */
public class CustomPostgreSQLDialect extends PostgreSQLDialect {

    public CustomPostgreSQLDialect() {
        super();
    }

    @Override
    public String getCheckCondition(String columnName, String[] enumValues) {
        // Return null to disable check constraints for enums
        // This allows adding new enum values without schema updates
        return null;
    }
}