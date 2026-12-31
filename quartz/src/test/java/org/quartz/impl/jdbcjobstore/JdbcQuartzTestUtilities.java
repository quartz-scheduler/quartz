/*
 * All content copyright Terracotta, Inc., unless otherwise indicated. All rights reserved.
 * Copyright IBM Corp. 2024, 2025
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.quartz.impl.jdbcjobstore;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.quartz.utils.ConnectionProvider;
import org.quartz.utils.DBConnectionManager;
import org.testcontainers.jdbc.ContainerDatabaseDriver;

public final class JdbcQuartzTestUtilities {

    private static final String TESTCONTAINERS_DAEMON_OPTION = "?TC_DAEMON=true";

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                ContainerDatabaseDriver.killContainers();
            } catch (Exception ignored) {
                // Best-effort cleanup during JVM shutdown.
            }
        }, "QuartzTestcontainersShutdown"));
    }

    public enum DatabaseType {
        DERBY("org/quartz/impl/jdbcjobstore/tables_derby.sql", StdJDBCDelegate.class.getName()),
        MSSQL("org/quartz/impl/jdbcjobstore/tables_sqlServer.sql", MSSQLDelegate.class.getName()),
        MARIADB("org/quartz/impl/jdbcjobstore/tables_mysql.sql", StdJDBCDelegate.class.getName()),
        POSTGRES("org/quartz/impl/jdbcjobstore/tables_postgres.sql", PostgreSQLDelegate.class.getName());

        private final String scriptResource;
        private final String delegateClassName;

        DatabaseType(String scriptResource, String delegateClassName) {
            this.scriptResource = scriptResource;
            this.delegateClassName = delegateClassName;
        }

        public String getDelegateClassName() {
            return this.delegateClassName;
        }
    }

    private static final Map<DatabaseType, List<String>> DATABASE_SETUP_SCRIPTS = new EnumMap<>(DatabaseType.class);
    private static final Object TESTCONTAINERS_LOCK_MONITOR = new Object();
    private static FileChannel testContainersLockChannel;
    private static FileLock testContainersLock;

    private static List<String> getDatabaseSetupScript(DatabaseType type) {
        return DATABASE_SETUP_SCRIPTS.computeIfAbsent(type, t -> {
            List<String> commandList = new ArrayList<>();
            String setupScript;
            try {
                InputStream setupStream = JdbcQuartzTestUtilities.class.getClassLoader()
                        .getResourceAsStream(t.scriptResource);
                try {
                    BufferedReader r = new BufferedReader(new InputStreamReader(setupStream, "US-ASCII"));
                    StringBuilder sb = new StringBuilder();
                    while (true) {
                        String line = r.readLine();
                        if (line == null) {
                            break;
                        } else if (!line.startsWith("--") && !line.startsWith("#")) {
                            // update script for some database like sql server to be executable with jdbc
                            sb.append(line).append("\n");
                        }
                    }
                    setupScript = sb.toString();
                } finally {
                    setupStream.close();
                }
            } catch (IOException e) {
                throw new AssertionError(e);
            }

            for (String command : setupScript.split(";")) {
                if (!command.matches("\\s*")) {
                    commandList.add(command);
                }
            }
            return commandList;

        });
    }

    public static void createDatabase(String name, DatabaseType databaseType) throws SQLException {
        switch (databaseType) {
            case DERBY:
                DBConnectionManager.getInstance().addConnectionProvider(name, new DerbyEmbeddedConnectionProvider(name));
                break;
            case MSSQL:
                // Not "latest": SQL Server 2025 intermittently crashes at container startup
                // (fatal error in lsasrv.dll), which fails random MSSQL tests.
                DBConnectionManager.getInstance().addConnectionProvider(name,
                        new TestContainerEmbeddedConnectionProvider(
                                "jdbc:tc:sqlserver:2022-latest:///" + name + TESTCONTAINERS_DAEMON_OPTION));
                break;
            case MARIADB:
                DBConnectionManager.getInstance().addConnectionProvider(name,
                        new TestContainerEmbeddedConnectionProvider(
                                "jdbc:tc:mariadb:latest:///" + name + TESTCONTAINERS_DAEMON_OPTION));
                break;
            case POSTGRES:
                DBConnectionManager.getInstance().addConnectionProvider(name,
                        new TestContainerEmbeddedConnectionProvider(
                                "jdbc:tc:postgresql:latest:///" + name + TESTCONTAINERS_DAEMON_OPTION));
                break;
            default:
                throw new AssertionError("Unsupported database type: " + databaseType);
        }
    }

    public static void stopTestContainers() {
        try {
            org.testcontainers.jdbc.ContainerDatabaseDriver.killContainers();
        } finally {
            releaseTestContainersLock();
        }
    }

    private static boolean acquireTestContainersLock() throws SQLException {
        synchronized (TESTCONTAINERS_LOCK_MONITOR) {
            if (testContainersLock != null) {
                return false;
            }
            try {
                File lockFile = new File(System.getProperty("java.io.tmpdir"), "quartz-testcontainers.lock");
                FileChannel channel = FileChannel.open(lockFile.toPath(),
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                FileLock lock = channel.lock();
                testContainersLockChannel = channel;
                testContainersLock = lock;
                return true;
            } catch (IOException e) {
                throw new SQLException("Unable to acquire Testcontainers test lock", e);
            }
        }
    }

    private static void releaseTestContainersLock() {
        synchronized (TESTCONTAINERS_LOCK_MONITOR) {
            if (testContainersLock != null) {
                try {
                    testContainersLock.release();
                } catch (IOException ignored) {
                    // Best effort.
                }
                try {
                    testContainersLockChannel.close();
                } catch (IOException ignored) {
                    // Best effort.
                }
                testContainersLock = null;
                testContainersLockChannel = null;
            }
        }
    }

    public static void destroyDatabase(String name, DatabaseType databaseType) throws SQLException {
        switch (databaseType) {
            case DERBY:
                try {
                    DriverManager.getConnection("jdbc:derby:memory:" + name + ";drop=true").close();
                } catch (SQLException e) {
                    if (!("Database 'memory:" + name + "' dropped.").equals(e.getMessage())) {
                        throw e;
                    }
                }
                break;
            case MSSQL:
            case MARIADB:
            case POSTGRES:
                shutdownDatabase(name, databaseType);
                break;
            default:
                throw new AssertionError("Unsupported database type: " + databaseType);
        }
    }

    public static void shutdownDatabase(String name, DatabaseType databaseType) throws SQLException {
        switch (databaseType) {
            case DERBY:
                try {
                    DriverManager.getConnection("jdbc:derby:;shutdown=true").close();
                } catch (SQLException e) {
                    if (!("Derby system shutdown.").equals(e.getMessage())) {
                        throw e;
                    }
                }
                break;
            case MSSQL:
            case MARIADB:
            case POSTGRES:
                DBConnectionManager.getInstance().shutdown(name);
                break;
            default:
                throw new AssertionError("Unsupported database type: " + databaseType);
        }
    }

    static class DerbyEmbeddedConnectionProvider implements ConnectionProvider {

        private final String databaseName;

        DerbyEmbeddedConnectionProvider(String name) throws SQLException {
            try {
                Class.forName("org.apache.derby.jdbc.EmbeddedDriver").getDeclaredConstructor().newInstance();
            } catch (Exception e) {
                throw new AssertionError(e);
            }
            this.databaseName = name;
            Connection conn = DriverManager.getConnection("jdbc:derby:memory:" + databaseName + ";create=true");
            try {
                Statement statement = conn.createStatement();
                for (String command : getDatabaseSetupScript(DatabaseType.DERBY)) {
                    statement.addBatch(command);
                }
                statement.executeBatch();
            } finally {
                conn.close();
            }
        }

        public Connection getConnection() throws SQLException {
            return DriverManager.getConnection("jdbc:derby:memory:" + databaseName);
        }

        public void shutdown() throws SQLException {
            // nothing to do
        }

        public void initialize() throws SQLException {
            // nothing to do
        }
    }

    static class TestContainerEmbeddedConnectionProvider implements ConnectionProvider {

        private final String jdbcUrl;
        //we keep a connection open to keep the testcontainer container alive
        private final Connection conn;

        TestContainerEmbeddedConnectionProvider(String jdbcUrl) throws SQLException {
            boolean lockAcquired = acquireTestContainersLock();
            try {
                this.jdbcUrl = jdbcUrl;
                this.conn = DriverManager.getConnection(this.jdbcUrl);

                Statement statement = conn.createStatement();
                if(jdbcUrl.contains("sqlserver")) {
                    for (String command : getDatabaseSetupScript(DatabaseType.MSSQL)) {
                        statement.addBatch(command.replace("GO", ";").replace("[enter_db_name_here]", "[master]"));
                    }
                } else if(jdbcUrl.contains("mariadb")) {
                    for (String command : getDatabaseSetupScript(DatabaseType.MARIADB)) {
                        statement.addBatch(command);
                    }
                } else if(jdbcUrl.contains("postgresql")) {
                    for (String command : getDatabaseSetupScript(DatabaseType.POSTGRES)) {
                        statement.addBatch(command);
                    }
                }
                statement.executeBatch();
            } catch (SQLException | RuntimeException e) {
                if (lockAcquired) {
                    releaseTestContainersLock();
                }
                throw e;
            }
        }

        public Connection getConnection() throws SQLException {
            return DriverManager.getConnection(this.jdbcUrl);
        }

        public void shutdown() throws SQLException {
            // Daemon mode keeps the container cached for reuse by subsequent tests
            // using the same JDBC URL; the JVM shutdown hook stops it.
            if (!conn.isClosed()) {
                conn.close();
            }
        }

        public void initialize() throws SQLException {
            // nothing to do
        }
    }

    private JdbcQuartzTestUtilities() {
        // not instantiable
    }
}
