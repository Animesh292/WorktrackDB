-- Step 1 of 2. Run once in MySQL Workbench as root, BEFORE the first start of the backend.
--
-- Creates a new, empty database "worktracklocal" and an account that can use only this database.
-- No other database is changed. If the database or the account exists already, nothing is changed.
-- The backend creates the tables itself at its first start.
--
-- The last result shows a generated password. Copy it: start-backend.cmd asks for it at every start.

SET @free = NOT EXISTS (SELECT 1 FROM information_schema.schemata WHERE schema_name = 'worktracklocal')
        AND NOT EXISTS (SELECT 1 FROM mysql.user WHERE user = 'worktracklocal');
SET @password = CONCAT('Wt-', LOWER(HEX(RANDOM_BYTES(16))));

SET @sql = IF(@free, 'CREATE DATABASE worktracklocal CHARACTER SET utf8mb4', 'DO 0');
PREPARE step FROM @sql;
EXECUTE step;

SET @sql = IF(@free, CONCAT('CREATE USER ''worktracklocal''@''localhost'' IDENTIFIED BY ''', @password, ''''), 'DO 0');
PREPARE step FROM @sql;
EXECUTE step;

SET @sql = IF(@free, 'GRANT ALL PRIVILEGES ON worktracklocal.* TO ''worktracklocal''@''localhost''', 'DO 0');
PREPARE step FROM @sql;
EXECUTE step;
DEALLOCATE PREPARE step;

SELECT IF(@free, @password, 'Nothing was changed: worktracklocal exists already') AS database_password;

-- Lost the password? Choose a new one and run only this line, without the two dashes:
-- ALTER USER 'worktracklocal'@'localhost' IDENTIFIED BY 'your-new-password';
