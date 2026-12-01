package me.asu.db;

import me.asu.log.Log;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Properties;
import java.util.logging.Logger;

public class TinyDataSource implements DataSource {
    protected String url;
    protected String username;
    protected String password;
    protected String catalog;
    protected String schema;
    protected Properties connectionProperties;
    protected Driver driver;

    public TinyDataSource() {
    }

    public TinyDataSource(Driver driver, String url) {
        this.setDriver(driver);
        this.setUrl(url);
    }

    public TinyDataSource(Driver driver, String url, String username, String password) {
        this.setDriver(driver);
        this.setUrl(url);
        this.setUsername(username);
        this.setPassword(password);
    }

    public TinyDataSource(Driver driver, String url, Properties conProps) {
        this.setDriver(driver);
        this.setUrl(url);
        this.setConnectionProperties(conProps);
    }

    public static <T> T instantiateClass(Class<T> clazz) {
        Objects.requireNonNull(clazz, "Class must not be null");
        if (clazz.isInterface()) {
            throw new RuntimeException("Specified class is an interface: " + clazz.getName());
        } else {
            try {
                return clazz.newInstance();
            } catch (InstantiationException | IllegalAccessException e) {
                throw new RuntimeException(e);
            }
        }
    }

    public void setDriverClass(Class<? extends Driver> driverClass) {
        this.driver = instantiateClass(driverClass);
    }

    @SuppressWarnings("unchecked")
    public void setDriverClass(String driverClass) {
        try {
            Class<? extends Driver> clazz = (Class<? extends Driver>) Class.forName(driverClass);
            this.driver = instantiateClass(clazz);
        } catch (ClassNotFoundException e) {
            throw new RuntimeException(e);
        }
    }

    protected Connection getConnectionFromDriver(Properties props) throws SQLException {
        Driver driver = this.getDriver();
        if (driver == null) {
            throw new SQLException("No JDBC driver is configured");
        }
        String url = this.getUrl();
        if (url == null || url.isBlank()) {
            throw new SQLException("No JDBC URL is configured");
        }
        Log.debug("Creating new JDBC Driver Connection to [" + url + "]");

        return driver.connect(url, props);
    }

    public int getLoginTimeout() throws SQLException {
        return 0;
    }

    public void setLoginTimeout(int timeout) throws SQLException {
        throw new UnsupportedOperationException("setLoginTimeout");
    }

    public PrintWriter getLogWriter() {
        throw new UnsupportedOperationException("getLogWriter");
    }

    public void setLogWriter(PrintWriter pw) throws SQLException {
        throw new UnsupportedOperationException("setLogWriter");
    }

    public Logger getParentLogger() {
        return Logger.getLogger("global");
    }

    public <T> T unwrap(Class<T> iface) throws SQLException {
        if (iface.isInstance(this)) {
            return (T) this;
        } else {
            String var10002 = this.getClass().getName();
            throw new SQLException("DataSource of type [" + var10002 + "] cannot be unwrapped as [" + iface.getName() + "]");
        }
    }

    public boolean isWrapperFor(Class<?> iface) throws SQLException {
        return iface.isInstance(this);
    }

    public Connection getConnection() throws SQLException {
        return this.getConnectionFromDriver(this.getUsername(), this.getPassword());
    }

    public Connection getConnection(String username, String password) throws SQLException {
        return this.getConnectionFromDriver(username, password);
    }

    protected Connection getConnectionFromDriver(String username, String password) throws SQLException {
        Properties mergedProps = new Properties();
        Properties connProps = this.getConnectionProperties();
        if (connProps != null) {
            mergedProps.putAll(connProps);
            for (String name : connProps.stringPropertyNames()) {
                mergedProps.putIfAbsent(name, connProps.getProperty(name));
            }
        }

        if (username != null) {
            mergedProps.setProperty("user", username);
        }

        if (password != null) {
            mergedProps.setProperty("password", password);
        }

        Connection con = this.getConnectionFromDriver(mergedProps);
        if (con == null) {
            throw new SQLException("The configured driver does not accept the JDBC URL");
        }

        try {
            if (this.catalog != null) {
                con.setCatalog(this.catalog);
            }
            if (this.schema != null) {
                con.setSchema(this.schema);
            }
            return con;
        } catch (SQLException | RuntimeException | Error failure) {
            try {
                con.close();
            } catch (SQLException | RuntimeException | Error closeFailure) {
                if (failure != closeFailure) {
                    failure.addSuppressed(closeFailure);
                }
            }
            throw failure;
        }
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getCatalog() {
        return catalog;
    }

    public void setCatalog(String catalog) {
        this.catalog = catalog;
    }

    public String getSchema() {
        return schema;
    }

    public void setSchema(String schema) {
        this.schema = schema;
    }

    public Properties getConnectionProperties() {
        return connectionProperties;
    }

    public void setConnectionProperties(Properties connectionProperties) {
        this.connectionProperties = connectionProperties;
    }

    public Driver getDriver() {
        return driver;
    }

    public void setDriver(Driver driver) {
        this.driver = driver;
    }
}
