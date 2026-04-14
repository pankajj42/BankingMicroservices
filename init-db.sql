-- Create all databases for the microservices
CREATE DATABASE auth_db;
CREATE DATABASE account_db;
CREATE DATABASE ledger_db;
CREATE DATABASE webhook_db;
CREATE DATABASE mock_db;

-- Grant privileges
GRANT ALL PRIVILEGES ON DATABASE auth_db TO banking;
GRANT ALL PRIVILEGES ON DATABASE account_db TO banking;
GRANT ALL PRIVILEGES ON DATABASE ledger_db TO banking;
GRANT ALL PRIVILEGES ON DATABASE webhook_db TO banking;
GRANT ALL PRIVILEGES ON DATABASE mock_db TO banking;

