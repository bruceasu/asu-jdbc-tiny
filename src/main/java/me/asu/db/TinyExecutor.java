package me.asu.db;

import me.asu.tx.ConnectionManager;
import me.asu.tx.DataSourceHolder;
import me.asu.tx.TinyTxConnectionManager;
import me.asu.tx.TxResult;
import org.apache.commons.dbutils.DbUtils;
import org.apache.commons.dbutils.QueryRunner;
import org.apache.commons.dbutils.StatementConfiguration;
import org.apache.commons.dbutils.handlers.ScalarHandler;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

public class TinyExecutor extends QueryRunner  implements DataSourceHolder  {
    protected static Integer globalNextBatchSize = 300;
    protected static Boolean globalNextAllowShowSql = false;


    /**
     * Return sql query result object in first row first column
     * @param connection DB Connection
     * @param sql sql
     * @param params sql parameters
     * @return object in first row first column
     */
    @SuppressWarnings("unchecked")
    public static <T> T qryOneObject(Connection connection, String sql, Object... params) {
        ResultSet rs = null;
        try (PreparedStatement pst = connection.prepareStatement(sql)) {
            int i = 1;
            for (Object obj : params)
                pst.setObject(i++, obj);
            rs = pst.executeQuery();
            if (rs.next())
                return (T) rs.getObject(1);
            else
                return null;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        } finally {
            DbUtils.closeQuietly(rs);
        }
    }

    /**
     * Execute a sql, return rows quantity be affected
     * @param connection DB Connection
     * @param sql sql
     * @param params sql parameters
     * @return rows quantity be affected
     */
    public static int exe(Connection connection, String sql, Object... params) {
        try (PreparedStatement pst = connection.prepareStatement(sql)) {
            int i = 1;
            for (Object obj : params)
                pst.setObject(i++, obj);
            pst.execute();
            return 1;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Return sql query result object in first row first column
     * @param dataSource DataSource
     * @param sql sql
     * @param params sql parameters
     * @return object in first row first column
     */
    @SuppressWarnings("unchecked")
    public static <T> T qryOneObject(DataSource dataSource, String sql, Object... params) {
        ResultSet rs = null;
        try (Connection con = dataSource.getConnection(); //
             PreparedStatement pst = con.prepareStatement(sql);) {
            int i = 1;
            for (Object obj : params)
                pst.setObject(i++, obj);
            rs = pst.executeQuery();// NOSONAR
            if (rs.next())
                return (T) rs.getObject(1);
            else
                return null;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        } finally {
            DbUtils.closeQuietly(rs);
        }
    }

    /**
     * Execute a sql, return rows quantity be affected
     * @param dataSource DataSource
     * @param sql sql
     * @param params sql parameters
     * @return rows quantity be affected
     */
    public static int exe(DataSource dataSource, String sql, Object... params) {
        try (Connection con = dataSource.getConnection(); //
             PreparedStatement pst = con.prepareStatement(sql);) {
            int i = 1;
            for (Object obj : params)
                pst.setObject(i++, obj);
            pst.execute();
            return 1;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }



    protected ConnectionManager connectionManager = TinyTxConnectionManager.instance();
    protected String name; // A name for current runner
    /** A ThreadLocal Connection, in prepareConnection will return this one if exist */
    public ThreadLocal<Connection> threadLocalConnection = new ThreadLocal<Connection>();

    /** A ThreadLocal TxResult instance store last transation result */
    private static ThreadLocal<TxResult> lastTxResult = new ThreadLocal<TxResult>();
    /**
     * A ThreadLocal type tag to indicate current all SQL operations should be
     * cached
     */
    private ThreadLocal<Boolean> batchEnabled = new ThreadLocal<Boolean>() {
        @Override
        protected Boolean initialValue() {
            return false;
        }
    };

    public TinyExecutor() {
    }

    public TinyExecutor(boolean pmdKnownBroken) {
        super(pmdKnownBroken);
    }

    public TinyExecutor(DataSource ds) {
        super(ds);
    }

    public TinyExecutor(StatementConfiguration stmtConfig) {
        super(stmtConfig);
    }

    public TinyExecutor(DataSource ds, boolean pmdKnownBroken) {
        super(ds, pmdKnownBroken);
    }

    public TinyExecutor(DataSource ds, StatementConfiguration stmtConfig) {
        super(ds, stmtConfig);
    }

    public TinyExecutor(DataSource ds, boolean pmdKnownBroken,
            StatementConfiguration stmtConfig) {
        super(ds, pmdKnownBroken, stmtConfig);
    }


    protected Connection prepareConnection() throws SQLException {
        Connection con=this.threadLocalConnection.get();
        if(con!=null)
            return con;
        if (connectionManager == null)
            return super.prepareConnection();
        else
            return connectionManager.getConnection(this);
    }

    @Override
    public Object getHolder() {// This is to implement DataSourceHolder interface
        return this;
    }


    // ===override execute/insert/update methods to support batch and explainSql
    // BTW, some methods in QueryRunner are private, otherwise no need override
    // so many methods

    // ==========================================================
    // DbUtils style methods, throw SQLException

    /**
     * Query for an Object, only return the first row and first column's value if
     * more than one column or more than 1 rows returned, a null object may return
     * if no result found, SQLException may be threw if some SQL operation Exception
     * happen.
     *
     * @param sql
     *            The SQL
     * @param params
     *            The parameters
     * @return An Object or null, Object type determined by SQL content
     * @throws SQLException
     */
    public <T> T queryForObject(Connection conn, String sql, Object... params) throws SQLException {
        return query(conn, sql, new ScalarHandler<T>(1), params);
    }

    /**
     * Query for a long value
     *
     * @param sql
     *            The SQL
     * @param params
     *            The parameters
     * @return A long value
     * @throws SQLException
     */
    public long queryForLongValue(Connection conn, String sql, Object... params) throws SQLException {
        return ((Number) queryForObject(conn, sql, params)).longValue();
    }

    /**
     * Query for a int value
     *
     * @param sql
     *            The SQL
     * @param params
     *            The parameters
     * @return A int value
     * @throws SQLException
     */
    public int queryForIntValue(Connection conn, String sql, Object... params) throws SQLException {
        return ((Number) queryForObject(conn, sql, params)).intValue();
    }

    /**
     * Query for an Object, only return the first row and first column's value if
     * more than one column or more than 1 rows returned, a null object may return
     * if no result found, SQLException may be threw if some SQL operation Exception
     * happen.
     *
     * @param sql
     *            The SQL
     * @param params
     *            The parameters
     * @return An Object or null, Object type determined by SQL content
     * @throws SQLException
     */
    public <T> T queryForObject(String sql, Object... params) throws SQLException {
        return query(sql, new ScalarHandler<T>(1), params);
    }

    /**
     * Query for a long value
     *
     * @param sql
     *            The SQL
     * @param params
     *            The parameters
     * @return A long value
     * @throws SQLException
     */
    public long queryForLongValue(String sql, Object... params) throws SQLException {
        return ((Number) queryForObject(sql, params)).longValue();
    }

    /**
     * Query for a int value
     *
     * @param sql
     *            The SQL
     * @param params
     *            The parameters
     * @return A int value
     * @throws SQLException
     */
    public int queryForIntValue(String sql, Object... params) throws SQLException {
        return ((Number) queryForObject(sql, params)).intValue();
    }

    /**
     * Check if a connection already be get from given dataSource and be cached as
     * it started a Transaction
     */
    public boolean isIntrans() {
        return connectionManager.isInTransaction();
    }

    /** Start a transaction */
    public void startTrans() {
        connectionManager.startTransaction();
    }

    /** Start a transaction with given connection isolation level */
    public void startTrans(int txIsolationLevel) {
        connectionManager.startTransaction(txIsolationLevel);
    }

    /** Commit the transaction */
    public TxResult commitTrans() throws Exception {
        return connectionManager.commitTransaction();
    }

    /** Roll back the transaction */
    public TxResult rollbackTrans() {
        return connectionManager.rollbackTransaction();
    }

    public boolean tryTx(Runnable txBody) {
        TxResult txResult;
        startTrans();
        try {
            txBody.run();
            lastTxResult.set(commitTrans());
            return true;
        } catch (Exception e) {
            lastTxResult.set(rollbackTrans().addCommitEx(e));
            return false;
        }
    }

    public void tx(Runnable txBody) {
        startTrans();
        try {
            txBody.run();
            lastTxResult.set(commitTrans());
        } catch (Exception e) {
            lastTxResult.set(rollbackTrans().addCommitEx(e));
            throw new RuntimeException(e);
        }
    }

    public static TxResult getLastTxResult() {
        return lastTxResult.get();
    }

}