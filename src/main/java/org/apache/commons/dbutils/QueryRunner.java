/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.commons.dbutils;

import me.asu.QuietAction;

import javax.sql.DataSource;
import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.*;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;

import static org.apache.commons.dbutils.DbUtils.closeQuietly;

/**
 * Executes SQL queries with pluggable strategies for handling
 * <code>ResultSet</code>s.  This class is thread safe.
 *
 * @see ResultSetHandler
 */
public class QueryRunner {

    /**
     * The DataSource to retrieve connections from.
     */
    private final DataSource ds;
    /**
     * Configuration to use when preparing statements.
     */
    private final StatementConfiguration stmtConfig;
    /**
     * Is {@link ParameterMetaData#getParameterType(int)} broken (have we tried it yet)?
     */
    protected volatile boolean pmdKnownBroken = false;

    /**
     * Default constructor, sets pmdKnownBroken to false, ds to null and stmtConfig to null.
     */
    public QueryRunner() {
        ds = null;
        stmtConfig = null;
    }

    /**
     * Constructor to control the use of <code>ParameterMetaData</code>.
     *
     * @param pmdKnownBroken Some drivers don't support
     *                       {@link ParameterMetaData#getParameterType(int) }; if
     *                       <code>pmdKnownBroken</code> is set to true, we won't even try
     *                       it; if false, we'll try it, and if it breaks, we'll remember
     *                       not to use it again.
     */
    public QueryRunner(boolean pmdKnownBroken) {
        this.pmdKnownBroken = pmdKnownBroken;
        ds = null;
        stmtConfig = null;
    }

    /**
     * Constructor to provide a <code>DataSource</code>. Methods that do not
     * take a <code>Connection</code> parameter will retrieve connections from
     * this <code>DataSource</code>.
     *
     * @param ds The <code>DataSource</code> to retrieve connections from.
     */
    public QueryRunner(DataSource ds) {
        this.ds = ds;
        this.stmtConfig = null;
    }

    /**
     * Constructor for QueryRunner that takes a <code>StatementConfiguration</code> to configure statements when
     * preparing them.
     *
     * @param stmtConfig The configuration to apply to statements when they are prepared.
     */
    public QueryRunner(StatementConfiguration stmtConfig) {
        this.ds = null;
        this.stmtConfig = stmtConfig;
    }

    /**
     * Constructor to provide a <code>DataSource</code> and control the use of
     * <code>ParameterMetaData</code>. Methods that do not take a
     * <code>Connection</code> parameter will retrieve connections from this
     * <code>DataSource</code>.
     *
     * @param ds             The <code>DataSource</code> to retrieve connections from.
     * @param pmdKnownBroken Some drivers don't support
     *                       {@link ParameterMetaData#getParameterType(int) }; if
     *                       <code>pmdKnownBroken</code> is set to true, we won't even try
     *                       it; if false, we'll try it, and if it breaks, we'll remember
     *                       not to use it again.
     */
    public QueryRunner(DataSource ds, boolean pmdKnownBroken) {
        this.pmdKnownBroken = pmdKnownBroken;
        this.ds = ds;
        this.stmtConfig = null;
    }

    /**
     * Constructor for QueryRunner that takes a <code>DataSource</code> to use and a <code>StatementConfiguration</code>.
     * <p>
     * Methods that do not take a <code>Connection</code> parameter will retrieve connections from this
     * <code>DataSource</code>.
     *
     * @param ds         The <code>DataSource</code> to retrieve connections from.
     * @param stmtConfig The configuration to apply to statements when they are prepared.
     */
    public QueryRunner(DataSource ds, StatementConfiguration stmtConfig) {
        this.ds = ds;
        this.stmtConfig = stmtConfig;
    }

    /**
     * Constructor for QueryRunner that takes a <code>DataSource</code>, a <code>StatementConfiguration</code>, and
     * controls the use of <code>ParameterMetaData</code>.  Methods that do not take a <code>Connection</code> parameter
     * will retrieve connections from this <code>DataSource</code>.
     *
     * @param ds             The <code>DataSource</code> to retrieve connections from.
     * @param pmdKnownBroken Some drivers don't support {@link ParameterMetaData#getParameterType(int) };
     *                       if <code>pmdKnownBroken</code> is set to true, we won't even try it; if false, we'll try it,
     *                       and if it breaks, we'll remember not to use it again.
     * @param stmtConfig     The configuration to apply to statements when they are prepared.
     */
    public QueryRunner(DataSource ds, boolean pmdKnownBroken,
            StatementConfiguration stmtConfig) {
        this.pmdKnownBroken = pmdKnownBroken;
        this.ds = ds;
        this.stmtConfig = stmtConfig;
    }

    /**
     * Returns the <code>DataSource</code> this runner is using.
     * <code>QueryRunner</code> methods always call this method to get the
     * <code>DataSource</code> so subclasses can provide specialized behavior.
     *
     * @return DataSource the runner is using
     */
    public DataSource getDataSource() {
        return this.ds;
    }


    /**
     * Some drivers don't support
     * {@link ParameterMetaData#getParameterType(int) }; if
     * <code>pmdKnownBroken</code> is set to true, we won't even try it; if
     * false, we'll try it, and if it breaks, we'll remember not to use it
     * again.
     *
     * @return the flag to skip (or not)
     * {@link ParameterMetaData#getParameterType(int) }
     * @since 1.4
     */
    public boolean isPmdKnownBroken() {
        return pmdKnownBroken;
    }

    /**
     * Factory method that creates and initializes a
     * <code>PreparedStatement</code> object for the given SQL.
     * <code>QueryRunner</code> methods always call this method to prepare
     * statements for them. Subclasses can override this method to provide
     * special PreparedStatement configuration if needed. This implementation
     * simply calls <code>conn.prepareStatement(sql)</code>.
     *
     * @param conn The <code>Connection</code> used to create the
     *             <code>PreparedStatement</code>
     * @param sql  The SQL statement to prepare.
     * @return An initialized <code>PreparedStatement</code>.
     * @throws RuntimeException if a database access error occurs
     */
    protected PreparedStatement prepareStatement(Connection conn, String sql) {
        return QuietAction.executeWithUncheckedEx(() -> configureStatement(conn.prepareStatement(sql)));
    }

    /**
     * Factory method that creates and initializes a
     * <code>PreparedStatement</code> object for the given SQL.
     * <code>QueryRunner</code> methods always call this method to prepare
     * statements for them. Subclasses can override this method to provide
     * special PreparedStatement configuration if needed. This implementation
     * simply calls <code>conn.prepareStatement(sql, returnedKeys)</code>
     * which will result in the ability to retrieve the automatically-generated
     * keys from an auto_increment column.
     *
     * @param conn         The <code>Connection</code> used to create the
     *                     <code>PreparedStatement</code>
     * @param sql          The SQL statement to prepare.
     * @param returnedKeys Flag indicating whether to return generated keys or not.
     * @return An initialized <code>PreparedStatement</code>.
     * @throws RuntimeException if a database access error occurs
     * @since 1.6
     */
    protected PreparedStatement prepareStatement(Connection conn, String sql, int returnedKeys) {
        return QuietAction.executeWithUncheckedEx(() -> configureStatement(conn.prepareStatement(sql, returnedKeys)));
    }

    private <S extends Statement> S configureStatement(S stmt) throws SQLException {
        try {
            if (stmtConfig != null) {
                if (stmtConfig.isFetchDirectionSet()) {
                    stmt.setFetchDirection(stmtConfig.getFetchDirection());
                }

                if (stmtConfig.isFetchSizeSet()) {
                    stmt.setFetchSize(stmtConfig.getFetchSize());
                }

                if (stmtConfig.isMaxFieldSizeSet()) {
                    stmt.setMaxFieldSize(stmtConfig.getMaxFieldSize());
                }

                if (stmtConfig.isMaxRowsSet()) {
                    stmt.setMaxRows(stmtConfig.getMaxRows());
                }

                if (stmtConfig.isQueryTimeoutSet()) {
                    stmt.setQueryTimeout(stmtConfig.getQueryTimeout());
                }
            }
            return stmt;
        } catch (SQLException | RuntimeException | Error failure) {
            try {
                stmt.close();
            } catch (SQLException | RuntimeException | Error closeFailure) {
                if (failure != closeFailure) {
                    failure.addSuppressed(closeFailure);
                }
            }
            throw failure;
        }
    }

    /**
     * Factory method that creates and initializes a
     * <code>CallableStatement</code> object for the given SQL.
     * <code>QueryRunner</code> methods always call this method to prepare
     * callable statements for them. Subclasses can override this method to
     * provide special CallableStatement configuration if needed. This
     * implementation simply calls <code>conn.prepareCall(sql)</code>.
     *
     * @param conn The <code>Connection</code> used to create the
     *             <code>CallableStatement</code>
     * @param sql  The SQL statement to prepare.
     * @return An initialized <code>CallableStatement</code>.
     * @throws RuntimeException if a database access error occurs
     */
    protected CallableStatement prepareCall(Connection conn, String sql) {
        return QuietAction.executeWithUncheckedEx(() -> configureStatement(conn.prepareCall(sql)));
    }

    /**
     * Factory method that creates and initializes a <code>Connection</code>
     * object. <code>QueryRunner</code> methods always call this method to
     * retrieve connections from its DataSource. Subclasses can override this
     * method to provide special <code>Connection</code> configuration if
     * needed. This implementation simply calls <code>ds.getConnection()</code>.
     *
     * @return An initialized <code>Connection</code>.
     * @throws RuntimeException if a database access error occurs
     * @since DbUtils 1.1
     */
    protected Connection prepareConnection() throws SQLException {
        Objects.requireNonNull(this.getDataSource(),
                "QueryRunner requires a DataSource to be invoked in this way, or a Connection should be passed in");
        return this.getDataSource().getConnection();

    }

    /**
     * Releases a connection acquired by the runner for an operation.
     * Subclasses can retain connections that have a longer-lived owner.
     */
    protected void releaseConnection(Connection conn) {
        closeQuietly(conn);
    }

    /**
     * Fill the <code>PreparedStatement</code> replacement parameters with the
     * given objects.
     *
     * @param stmt   PreparedStatement to fill
     * @param params Query replacement parameters; <code>null</code> is a valid
     *               value to pass in.
     * @throws RuntimeException if a database access error occurs
     */
    @SuppressWarnings("rawtypes")
    public void fillStatement(PreparedStatement stmt, Object... params) {
        QuietAction.executeWithUncheckedEx(() -> {
            // check the parameter count, if we can
            ParameterMetaData pmd = null;
            if (!pmdKnownBroken) {
                try {
                    pmd = stmt.getParameterMetaData();
                    if (pmd == null) { // can be returned by implementations that don't support the method
                        pmdKnownBroken = true;
                    } else {
                        int stmtCount = pmd.getParameterCount();
                        int paramsCount = params == null ? 0 : params.length;

                        if (stmtCount != paramsCount) {
                            throw new SQLException("Wrong number of parameters: expected "
                                    + stmtCount + ", was given " + paramsCount);
                        }
                    }
                } catch (SQLFeatureNotSupportedException ex) {
                    pmdKnownBroken = true;
                }
                // TODO_ see DBUTILS-117: would it make sense to catch any other SQLEx types here?
            }

            // nothing to do here
            if (params == null) {
                return;
            }

            CallableStatement call = null;
            if (stmt instanceof CallableStatement) {
                call = (CallableStatement) stmt;
            }

            for (int i = 0; i < params.length; i++) {
                if (params[i] != null) {
                    if (call != null && params[i] instanceof OutParameter) {
                        ((OutParameter) params[i]).register(call, i + 1);
                    } else {
                        stmt.setObject(i + 1, params[i]);
                    }
                } else {
                    // VARCHAR works with many drivers regardless
                    // of the actual column type. Oddly, NULL and
                    // OTHER don't work with Oracle's drivers.
                    int sqlType = Types.VARCHAR;
                    if (!pmdKnownBroken) {
                        // TODO_ see DBUTILS-117: does it make sense to catch SQLEx here?
                        try {
                            /*
                             * It's not possible for pmdKnownBroken to change from
                             * true to false, (once true, always true) so pmd cannot
                             * be null here.
                             */
                            sqlType = pmd.getParameterType(i + 1);
                        } catch (SQLException e) {
                            pmdKnownBroken = true;
                        }
                    }
                    stmt.setNull(i + 1, sqlType);
                }
            }
        });
    }

    private void fillBatch(PreparedStatement stmt, Object[][] params) throws SQLException {
        for (Object[] row : params) {
            stmt.clearParameters();
            fillStatement(stmt, row);
            stmt.addBatch();
        }
    }

    /**
     * Fill the <code>PreparedStatement</code> replacement parameters with the
     * given object's bean property values.
     *
     * @param stmt       PreparedStatement to fill
     * @param bean       a JavaBean object
     * @param properties an ordered array of properties; this gives the order to insert
     *                   values in the statement
     * @throws RuntimeException if a database access error occurs
     */
    public void fillStatementWithBean(PreparedStatement stmt, Object bean,
            PropertyDescriptor[] properties) {
        Object[] params = new Object[properties.length];
        for (int i = 0; i < properties.length; i++) {
            PropertyDescriptor property = properties[i];
            Object value = null;
            Method method = property.getReadMethod();
            if (method == null) {
                throw new RuntimeException("No read method for bean property "
                        + bean.getClass() + " " + property.getName());
            }
            try {
                value = method.invoke(bean, new Object[0]);
            } catch (InvocationTargetException e) {
                throw new RuntimeException("Couldn't invoke method: " + method,
                        e);
            } catch (IllegalArgumentException e) {
                throw new RuntimeException(
                        "Couldn't invoke method with 0 arguments: " + method, e);
            } catch (IllegalAccessException e) {
                throw new RuntimeException("Couldn't invoke method: " + method,
                        e);
            }
            params[i] = value;
        }
        fillStatement(stmt, params);
    }

    /**
     * Fill the <code>PreparedStatement</code> replacement parameters with the
     * given object's bean property values.
     *
     * @param stmt          PreparedStatement to fill
     * @param bean          A JavaBean object
     * @param propertyNames An ordered array of property names (these should match the
     *                      getters/setters); this gives the order to insert values in the
     *                      statement
     * @throws RuntimeException If a database access error occurs
     */
    public void fillStatementWithBean(PreparedStatement stmt, Object bean,
            String... propertyNames) {
        PropertyDescriptor[] descriptors;
        try {
            descriptors = Introspector.getBeanInfo(bean.getClass())
                    .getPropertyDescriptors();
        } catch (IntrospectionException e) {
            throw new RuntimeException("Couldn't introspect bean "
                    + bean.getClass().toString(), e);
        }
        PropertyDescriptor[] sorted = new PropertyDescriptor[propertyNames.length];
        for (int i = 0; i < propertyNames.length; i++) {
            String propertyName = propertyNames[i];
            if (propertyName == null) {
                throw new NullPointerException("propertyName can't be null: "
                        + i);
            }
            boolean found = false;
            for (int j = 0; j < descriptors.length; j++) {
                PropertyDescriptor descriptor = descriptors[j];
                if (propertyName.equals(descriptor.getName())) {
                    sorted[i] = descriptor;
                    found = true;
                    break;
                }
            }
            if (!found) {
                throw new RuntimeException("Couldn't find bean property: "
                        + bean.getClass() + " " + propertyName);
            }
        }
        fillStatementWithBean(stmt, bean, sorted);
    }

    /**
     * Throws a new exception with a more informative error message.
     *
     * @param cause  The original exception that will be chained to the new
     *               exception when it's rethrown.
     * @param sql    The query that was executing when the exception happened.
     * @param params The query replacement parameters; <code>null</code> is a valid
     *               value to pass in.
     * @throws RuntimeException if a database access error occurs
     */
    protected void rethrow(SQLException cause, String sql, Object... params) {

        String causeMessage = cause.getMessage();
        if (causeMessage == null) {
            causeMessage = "";
        }
        StringBuffer msg = new StringBuffer(causeMessage);

        msg.append(" Query: ");
        msg.append(sql);
        msg.append(" Parameters: ");

        if (params == null) {
            msg.append("[]");
        } else {
            msg.append(Arrays.deepToString(params));
        }

        SQLException e = new SQLException(msg.toString(), cause.getSQLState(),
                cause.getErrorCode(), cause);
        e.setNextException(cause);

        throw new RuntimeException(e);
    }


    /**
     * Execute a batch of SQL INSERT, UPDATE, or DELETE queries.
     *
     * @param conn   The Connection to use to run the query.  The caller is
     *               responsible for closing this Connection.
     * @param sql    The SQL to execute.
     * @param params An array of query replacement parameters.  Each row in
     *               this array is one set of batch replacement values.
     * @return The number of rows updated per statement.
     * @throws RuntimeException if a database access error occurs
     * @since DbUtils 1.1
     */
    public int[] batch(Connection conn, String sql, Object[][] params) {
        return this.batch(conn, false, sql, params);
    }

    /**
     * Execute a batch of SQL INSERT, UPDATE, or DELETE queries.  The
     * <code>Connection</code> is retrieved from the <code>DataSource</code>
     * set in the constructor.  This <code>Connection</code> must be in
     * auto-commit mode or the update will not be saved.
     *
     * @param sql    The SQL to execute.
     * @param params An array of query replacement parameters.  Each row in
     *               this array is one set of batch replacement values.
     * @return The number of rows updated per statement.
     * @throws RuntimeException if a database access error occurs
     * @since DbUtils 1.1
     */
    public int[] batch(String sql, Object[][] params) {
        try {
            return this.batch(this.prepareConnection(), true, sql, params);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Calls update after checking the parameters to ensure nothing is null.
     *
     * @param conn      The connection to use for the batch call.
     * @param closeConn True if the connection should be closed, false otherwise.
     * @param sql       The SQL statement to execute.
     * @param params    An array of query replacement parameters.  Each row in
     *                  this array is one set of batch replacement values.
     * @return The number of rows updated in the batch.
     * @throws RuntimeException If there are database or parameter errors.
     */
    private int[] batch(Connection conn, boolean closeConn, String sql, Object[][] params) {
        PreparedStatement stmt = null;
        try {
            Objects.requireNonNull(conn, "Null connection");
            Objects.requireNonNull(sql, "Null  SQL statement");
            Objects.requireNonNull(params, "Null parameters. If parameters aren't need, pass an empty array.");

            int[] rows = null;
            try {
                stmt = this.prepareStatement(conn, sql);
                fillBatch(stmt, params);
                rows = stmt.executeBatch();
            } catch (SQLException e) {
                this.rethrow(e, sql, (Object[]) params);
            }
            return rows;
        } finally {
            closeQuietly(stmt);
            if (closeConn) releaseConnection(conn);
        }
    }


    /**
     * Execute an SQL SELECT query with replacement parameters.  The
     * caller is responsible for closing the connection.
     *
     * @param <T>    The type of object that the handler returns
     * @param conn   The connection to execute the query in.
     * @param sql    The query to execute.
     * @param rsh    The handler that converts the results into an object.
     * @param params The replacement parameters.
     * @return The object returned by the handler.
     * @throws RuntimeException if a database access error occurs
     */
    public <T> T query(Connection conn, String sql, ResultSetHandler<T> rsh, Object... params) {
        return this.<T>query(conn, false, sql, rsh, params);
    }

    /**
     * Execute an SQL SELECT query without any replacement parameters.  The
     * caller is responsible for closing the connection.
     *
     * @param <T>  The type of object that the handler returns
     * @param conn The connection to execute the query in.
     * @param sql  The query to execute.
     * @param rsh  The handler that converts the results into an object.
     * @return The object returned by the handler.
     * @throws RuntimeException if a database access error occurs
     */
    public <T> T query(Connection conn, String sql, ResultSetHandler<T> rsh) {
        return this.<T>query(conn, false, sql, rsh, (Object[]) null);
    }

    /**
     * Executes the given SELECT SQL query and returns a result object.
     * The <code>Connection</code> is retrieved from the
     * <code>DataSource</code> set in the constructor.
     *
     * @param <T>    The type of object that the handler returns
     * @param sql    The SQL statement to execute.
     * @param rsh    The handler used to create the result object from
     *               the <code>ResultSet</code>.
     * @param params Initialize the PreparedStatement's IN parameters with
     *               this array.
     * @return An object generated by the handler.
     * @throws RuntimeException if a database access error occurs
     */
    public <T> T query(String sql, ResultSetHandler<T> rsh, Object... params) {
        try {
            return this.<T>query(this.prepareConnection(), true, sql, rsh, params);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Executes the given SELECT SQL without any replacement parameters.
     * The <code>Connection</code> is retrieved from the
     * <code>DataSource</code> set in the constructor.
     *
     * @param <T> The type of object that the handler returns
     * @param sql The SQL statement to execute.
     * @param rsh The handler used to create the result object from
     *            the <code>ResultSet</code>.
     * @return An object generated by the handler.
     * @throws RuntimeException if a database access error occurs
     */
    public <T> T query(String sql, ResultSetHandler<T> rsh) {
        try {
            return this.<T>query(this.prepareConnection(), true, sql, rsh, (Object[]) null);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Calls query after checking the parameters to ensure nothing is null.
     *
     * @param conn      The connection to use for the query call.
     * @param closeConn True if the connection should be closed, false otherwise.
     * @param sql       The SQL statement to execute.
     * @param params    An array of query replacement parameters.  Each row in
     *                  this array is one set of batch replacement values.
     * @return The results of the query.
     * @throws RuntimeException If there are database or parameter errors.
     */
    private <T> T query(Connection conn, boolean closeConn, String sql,
            ResultSetHandler<T> rsh, Object... params) {

        PreparedStatement stmt = null;
        ResultSet rs = null;
        T result = null;
        try {
            Objects.requireNonNull(conn, "Null connection");
            Objects.requireNonNull(sql, "Null SQL statement");
            Objects.requireNonNull(rsh, "Null ResultSetHandler");

            try {
                stmt = this.prepareStatement(conn, sql);
                this.fillStatement(stmt, params);
                rs = stmt.executeQuery();
                result = rsh.handle(rs);
            } catch (SQLException e) {
                this.rethrow(e, sql, params);
            }
            return result;
        } finally {
            closeQuietly(rs);
            closeQuietly(stmt);
            if (closeConn) releaseConnection(conn);
        }
    }

    /**
     * Execute an SQL INSERT, UPDATE, or DELETE query without replacement
     * parameters.
     *
     * @param conn The connection to use to run the query.
     * @param sql  The SQL to execute.
     * @return The number of rows updated.
     * @throws RuntimeException if a database access error occurs
     */
    public int update(Connection conn, String sql) {
        return this.update(conn, false, sql, (Object[]) null);
    }

    /**
     * Execute an SQL INSERT, UPDATE, or DELETE query with a single replacement
     * parameter.
     *
     * @param conn  The connection to use to run the query.
     * @param sql   The SQL to execute.
     * @param param The replacement parameter.
     * @return The number of rows updated.
     * @throws RuntimeException if a database access error occurs
     */
    public int update(Connection conn, String sql, Object param) {
        return this.update(conn, false, sql, new Object[]{param});
    }

    /**
     * Execute an SQL INSERT, UPDATE, or DELETE query.
     *
     * @param conn   The connection to use to run the query.
     * @param sql    The SQL to execute.
     * @param params The query replacement parameters.
     * @return The number of rows updated.
     * @throws RuntimeException if a database access error occurs
     */
    public int update(Connection conn, String sql, Object... params) {
        return update(conn, false, sql, params);
    }

    /**
     * Executes the given INSERT, UPDATE, or DELETE SQL statement without
     * any replacement parameters. The <code>Connection</code> is retrieved
     * from the <code>DataSource</code> set in the constructor.  This
     * <code>Connection</code> must be in auto-commit mode or the update will
     * not be saved.
     *
     * @param sql The SQL statement to execute.
     * @return The number of rows updated.
     * @throws RuntimeException if a database access error occurs
     */
    public int update(String sql) {
        try {
            return this.update(this.prepareConnection(), true, sql, (Object[]) null);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Executes the given INSERT, UPDATE, or DELETE SQL statement with
     * a single replacement parameter.  The <code>Connection</code> is
     * retrieved from the <code>DataSource</code> set in the constructor.
     * This <code>Connection</code> must be in auto-commit mode or the
     * update will not be saved.
     *
     * @param sql   The SQL statement to execute.
     * @param param The replacement parameter.
     * @return The number of rows updated.
     * @throws RuntimeException if a database access error occurs
     */
    public int update(String sql, Object param) {
        try {
            return this.update(this.prepareConnection(), true, sql, new Object[]{param});
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Executes the given INSERT, UPDATE, or DELETE SQL statement.  The
     * <code>Connection</code> is retrieved from the <code>DataSource</code>
     * set in the constructor.  This <code>Connection</code> must be in
     * auto-commit mode or the update will not be saved.
     *
     * @param sql    The SQL statement to execute.
     * @param params Initializes the PreparedStatement's IN (i.e. '?')
     *               parameters.
     * @return The number of rows updated.
     * @throws RuntimeException if a database access error occurs
     */
    public int update(String sql, Object... params) {
        try {
            return this.update(this.prepareConnection(), true, sql, params);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Calls update after checking the parameters to ensure nothing is null.
     *
     * @param conn      The connection to use for the update call.
     * @param closeConn True if the connection should be closed, false otherwise.
     * @param sql       The SQL statement to execute.
     * @param params    An array of update replacement parameters.  Each row in
     *                  this array is one set of update replacement values.
     * @return The number of rows updated.
     * @throws RuntimeException If there are database or parameter errors.
     */
    private int update(Connection conn, boolean closeConn, String sql,
            Object... params) {
        PreparedStatement stmt = null;
        int rows = 0;
        try {
            Objects.requireNonNull(conn, "Null connection");
            Objects.requireNonNull(sql, "Null  SQL statement");

            try {
                stmt = this.prepareStatement(conn, sql);
                this.fillStatement(stmt, params);
                rows = stmt.executeUpdate();

            } catch (SQLException e) {
                this.rethrow(e, sql, params);
            }
            return rows;
        } finally {
            closeQuietly(stmt);
            if (closeConn) releaseConnection(conn);
        }
    }

    /**
     * Executes the given INSERT SQL without any replacement parameters.
     * The <code>Connection</code> is retrieved from the
     * <code>DataSource</code> set in the constructor.
     *
     * @param sql The SQL statement to execute.
     *            the <code>ResultSet</code> of auto-generated keys.
     * @return An object generated by the handler.
     * @throws RuntimeException if a database access error occurs
     * @since 1.6
     */
    public Long insert(String sql) {
        return QuietAction.executeWithUncheckedEx(() -> insert(this.prepareConnection(), true, sql, (Object[]) null));
    }

    /**
     * Executes the given INSERT SQL statement. The
     * <code>Connection</code> is retrieved from the <code>DataSource</code>
     * set in the constructor.  This <code>Connection</code> must be in
     * auto-commit mode or the insert will not be saved.
     *
     * @param sql    The SQL statement to execute.
     *               the <code>ResultSet</code> of auto-generated keys.
     * @param params Initializes the PreparedStatement's IN (i.e. '?')
     * @return An object generated by the handler.
     * @throws RuntimeException if a database access error occurs
     * @since 1.6
     */
    public Long insert(String sql, Object... params) {
        return QuietAction.executeWithUncheckedEx(() -> insert(this.prepareConnection(), true, sql, params));
    }

    /**
     * Execute an SQL INSERT query without replacement parameters.
     *
     * @param conn The connection to use to run the query.
     * @param sql  The SQL to execute.
     *             the <code>ResultSet</code> of auto-generated keys.
     * @return An object generated by the handler.
     * @throws RuntimeException if a database access error occurs
     * @since 1.6
     */
    public Long insert(Connection conn, String sql) {
        return insert(conn, false, sql, (Object[]) null);
    }

    /**
     * Execute an SQL INSERT query.
     *
     * @param conn   The connection to use to run the query.
     * @param sql    The SQL to execute.
     *               the <code>ResultSet</code> of auto-generated keys.
     * @param params The query replacement parameters.
     * @return An object generated by the handler.
     * @throws RuntimeException if a database access error occurs
     * @since 1.6
     */
    public Long insert(Connection conn, String sql, Object... params) {
        return insert(conn, false, sql, params);
    }

    /**
     * Executes the given INSERT SQL statement.
     *
     * @param conn      The connection to use for the query call.
     * @param closeConn True if the connection should be closed, false otherwise.
     * @param sql       The SQL statement to execute.
     *                  the <code>ResultSet</code> of auto-generated keys.
     * @param params    The query replacement parameters.
     * @return An object generated by the handler.
     * @throws RuntimeException If there are database or parameter errors.
     * @since 1.6
     */
    public Long insert(Connection conn, boolean closeConn, String sql, Object... params) {
        PreparedStatement stmt = null;
        try {
            Objects.requireNonNull(conn, "Null connection");
            Objects.requireNonNull(sql, "Null  SQL statement");

            try {
                stmt = this.prepareStatement(conn, sql, Statement.RETURN_GENERATED_KEYS);
                this.fillStatement(stmt, params);
                stmt.executeUpdate();
                try (ResultSet keys = stmt.getGeneratedKeys()) {
                    if (keys != null && keys.next()) {
                        long key = keys.getLong(1);
                        return keys.wasNull() ? null : key;
                    }
                }
            } catch (SQLException e) {
                this.rethrow(e, sql, params);
            }

            return null;
        } finally {
            closeQuietly(stmt);
            if (closeConn) releaseConnection(conn);
        }
    }


    /**
     * Executes the given batch of INSERT SQL statements. The
     * <code>Connection</code> is retrieved from the <code>DataSource</code>
     * set in the constructor.  This <code>Connection</code> must be in
     * auto-commit mode or the insert will not be saved.
     *
     * @param sql    The SQL statement to execute.
     *               the <code>ResultSet</code> of auto-generated keys.
     * @param params Initializes the PreparedStatement's IN (i.e. '?')
     * @return The result generated by the handler.
     * @throws RuntimeException if a database access error occurs
     * @since 1.6
     */
    public List<Long> insertBatch(String sql, Object[][] params) {
        try {
            return insertBatch(this.prepareConnection(), true, sql, params);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Executes the given batch of INSERT SQL statements.
     *
     * @param conn   The connection to use to run the query.
     * @param sql    The SQL to execute.
     *               the <code>ResultSet</code> of auto-generated keys.
     * @param params The query replacement parameters.
     * @return The result generated by the handler.
     * @throws RuntimeException if a database access error occurs
     * @since 1.6
     */
    public List<Long> insertBatch(Connection conn, String sql, Object[][] params) {
        return insertBatch(conn, false, sql, params);
    }

    /**
     * Executes the given batch of INSERT SQL statements.
     *
     * @param conn      The connection to use for the query call.
     * @param closeConn True if the connection should be closed, false otherwise.
     * @param sql       The SQL statement to execute.
     *                  the <code>ResultSet</code> of auto-generated keys.
     * @param params    The query replacement parameters.
     * @return The result generated by the handler.
     * @throws RuntimeException If there are database or parameter errors.
     * @since 1.6
     */
    private List<Long> insertBatch(Connection conn, boolean closeConn, String sql, Object[][] params) {


        PreparedStatement stmt = null;
        try {
            Objects.requireNonNull(conn, "Null connection");
            Objects.requireNonNull(sql, "Null  SQL statement");
            Objects.requireNonNull(params, "Null parameters. If parameters aren't need, pass an empty array.");

            List<Long> generatedKeys = new LinkedList<>();
            try {
                stmt = this.prepareStatement(conn, sql, Statement.RETURN_GENERATED_KEYS);
                fillBatch(stmt, params);
                stmt.executeBatch();
                try (ResultSet keys = stmt.getGeneratedKeys()) {
                    if (keys == null) return null;
                    while (keys.next()) {
                        long key = keys.getLong(1);
                        generatedKeys.add(keys.wasNull() ? null : key);
                    }
                }
            } catch (SQLException e) {
                this.rethrow(e, sql, (Object[]) params);
            }

            return generatedKeys;
        } finally {
            closeQuietly(stmt);
            if (closeConn) releaseConnection(conn);
        }
    }

    /**
     * Execute an SQL statement, including a stored procedure call, which does
     * not return any result sets.
     * Any parameters which are instances of {@link OutParameter} will be
     * registered as OUT parameters.
     * <p>
     * Use this method when invoking a stored procedure with OUT parameters
     * that does not return any result sets.  If you are not invoking a stored
     * procedure, or the stored procedure has no OUT parameters, consider using
     * {@link #update(Connection, String, Object...) }.
     * If the stored procedure returns result sets, use
     *
     * @param conn   The connection to use to run the query.
     * @param sql    The SQL to execute.
     * @param params The query replacement parameters.
     * @return The number of rows updated.
     * @throws RuntimeException If there are database or parameter errors.
     */
    public int execute(Connection conn, String sql, Object... params) {
        return this.execute(conn, false, sql, params);
    }

    /**
     * Execute an SQL statement, including a stored procedure call, which does
     * not return any result sets.
     * Any parameters which are instances of {@link OutParameter} will be
     * registered as OUT parameters.
     * <p>
     * Use this method when invoking a stored procedure with OUT parameters
     * that does not return any result sets.  If you are not invoking a stored
     * procedure, or the stored procedure has no OUT parameters, consider using
     * {@link #update(String, Object...) }.
     * If the stored procedure returns result sets, use
     * <p>
     * The <code>Connection</code> is retrieved from the <code>DataSource</code>
     * set in the constructor.  This <code>Connection</code> must be in
     * auto-commit mode or the update will not be saved.
     *
     * @param sql    The SQL statement to execute.
     * @param params Initializes the CallableStatement's parameters (i.e. '?').
     * @return The number of rows updated.
     * @throws RuntimeException if a database access error occurs
     */
    public int execute(String sql, Object... params) {
        try {
            return this.execute(this.prepareConnection(), true, sql, params);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Execute an SQL statement, including a stored procedure call, which
     * returns one or more result sets.
     * Any parameters which are instances of {@link OutParameter} will be
     * registered as OUT parameters.
     * <p>
     * Use this method when: a) running SQL statements that return multiple
     * result sets; b) invoking a stored procedure that return result
     * sets and OUT parameters.  Otherwise you may wish to use
     * (if there are no OUT parameters) or
     * {@link #execute(Connection, String, Object...) }
     * (if there are no result sets).
     *
     * @param <T>    The type of object that the handler returns
     * @param conn   The connection to use to run the query.
     * @param sql    The SQL to execute.
     * @param rsh    The result set handler
     * @param params The query replacement parameters.
     * @return A list of objects generated by the handler
     * @throws RuntimeException if a database access error occurs
     */
    public <T> List<T> execute(Connection conn, String sql,
            ResultSetHandler<T> rsh, Object... params) {
        return this.execute(conn, false, sql, rsh, params);
    }

    /**
     * Execute an SQL statement, including a stored procedure call, which
     * returns one or more result sets.
     * Any parameters which are instances of {@link OutParameter} will be
     * registered as OUT parameters.
     * <p>
     * Use this method when:
     * a) running SQL statements that return multiple result sets;
     * b) invoking a stored procedure that return result sets and OUT parameters.
     * otherwise you may wish to use (if there are no OUT parameters)
     * or {@link #execute(String, Object...) } (if there are no result sets).
     *
     * @param <T>    The type of object that the handler returns
     * @param sql    The SQL to execute.
     * @param rsh    The result set handler
     * @param params The query replacement parameters.
     * @return A list of objects generated by the handler
     * @throws SQLException if a database access error occurs
     */
    public <T> List<T> execute(String sql, ResultSetHandler<T> rsh, Object... params) {
        try {
            return this.execute(this.prepareConnection(), true, sql, rsh, params);

        } catch (Exception e) {
            if (e instanceof RuntimeException x) {
                throw x;
            }
            throw new RuntimeException(e);
        }
    }

    /**
     * Invokes the stored procedure via update after checking the parameters to
     * ensure nothing is null.
     *
     * @param conn      The connection to use for the update call.
     * @param closeConn True if the connection should be closed, false otherwise.
     * @param sql       The SQL statement to execute.
     * @param params    An array of update replacement parameters.  Each row in
     *                  this array is one set of update replacement values.
     * @return The number of rows updated.
     * @throws RuntimeException If there are database or parameter errors.
     */
    private int execute(Connection conn, boolean closeConn, String sql,
            Object... params) {
        CallableStatement stmt = null;
        int rows = 0;
        try {
            Objects.requireNonNull(conn, "Null connection");
            Objects.requireNonNull(sql, "\"Null SQL statement\"");

            stmt = this.prepareCall(conn, sql);
            this.fillStatement(stmt, params);
            stmt.execute();
            rows = stmt.getUpdateCount();
            this.retrieveOutParameters(stmt, params);
            return rows;
        } catch (SQLException e) {
            this.rethrow(e, sql, params);
        } catch (Exception e) {
            if (e instanceof RuntimeException x) {
                throw x;
            }
            throw new RuntimeException(e);
        } finally {
            closeQuietly(stmt);
            if (closeConn) releaseConnection(conn);
        }
        return -1;

    }

    /**
     * Invokes the stored procedure via update after checking the parameters to
     * ensure nothing is null.
     *
     * @param conn      The connection to use for the update call.
     * @param closeConn True if the connection should be closed, false otherwise.
     * @param sql       The SQL statement to execute.
     * @param rsh       The result set handler
     * @param params    An array of update replacement parameters.  Each row in
     *                  this array is one set of update replacement values.
     * @return List of all objects generated by the ResultSetHandler for all result sets handled.
     * @throws RuntimeException If there are database or parameter errors.
     */
    private <T> List<T> execute(Connection conn, boolean closeConn, String sql,
            ResultSetHandler<T> rsh, Object... params) {
        CallableStatement stmt = null;
        try {
            Objects.requireNonNull(conn, "Null connection");
            Objects.requireNonNull(sql, "Null SQL statement");
            Objects.requireNonNull(rsh, "Null ResultSetHandler");

            List<T> results = new LinkedList<T>();
            stmt = this.prepareCall(conn, sql);
            this.fillStatement(stmt, params);
            boolean hasResultSet = stmt.execute();
            while (hasResultSet || stmt.getUpdateCount() != -1) {
                if (hasResultSet) {
                    try (ResultSet rs = stmt.getResultSet()) {
                        results.add(rsh.handle(rs));
                    }
                }
                hasResultSet = stmt.getMoreResults();
            }
            this.retrieveOutParameters(stmt, params);
            return results;
        } catch (SQLException e) {
            this.rethrow(e, sql, params);
        } catch (Exception e) {
            if (e instanceof RuntimeException x) {
                throw x;
            }
            throw new RuntimeException(e);
        } finally {
            closeQuietly(stmt);
            if (closeConn) releaseConnection(conn);
        }
        return null;
    }


    /**
     * Set the value on all the {@link OutParameter} instances in the
     * <code>params</code> array using the OUT parameter values from the
     * <code>stmt</code>.
     *
     * @param stmt   the statement from which to retrieve OUT parameter values
     * @param params the parameter array for the statement invocation
     * @throws RuntimeException when the value could not be retrieved from the
     *                          statement.
     */
    @SuppressWarnings("rawtypes")
    private void retrieveOutParameters(CallableStatement stmt, Object[] params) {
        QuietAction.executeWithUncheckedEx(() -> {
            if (params != null) {
                for (int i = 0; i < params.length; i++) {
                    if (params[i] instanceof OutParameter) {
                        ((OutParameter) params[i]).setValue(stmt, i + 1);
                    }
                }
            }
        });
    }
}
