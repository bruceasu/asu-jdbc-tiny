/*
* Copyright 2016 the original author or authors.
*
* Licensed under the Apache License, Version 2.0 (the "License"); you may not
* use this file except in compliance with the License. You may obtain a copy of
* the License at http://www.apache.org/licenses/LICENSE-2.0 Unless required by
* applicable law or agreed to in writing, software distributed under the
* License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS
* OF ANY KIND, either express or implied. See the License for the specific
* language governing permissions and limitations under the License.
*/
package me.asu.tx;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Map;

/**
 * TinyTxConnectionManager is the implementation of ConnectionManager, get
 * connection and release connection from dataSource
 * 
 * @author Yong Zhu
 * @since 1.0.0
 */
public class TinyTxConnectionManager extends ThreadConnectionManager {

	private static class InnerTinyTxCM {// NOSONAR
		private static final TinyTxConnectionManager INSTANCE = new TinyTxConnectionManager();
	}

	/**
	 * @return A singleton instance of TinyTxConnectionManager
	 */
	public static final TinyTxConnectionManager instance() {
		return InnerTinyTxCM.INSTANCE;
	}

	@Override
	public Connection getConnection(Object dsOrHolder) throws SQLException {
		DataSource ds;
		if (dsOrHolder instanceof DataSource)
			ds = (DataSource) dsOrHolder;
		else
			ds = ((DataSourceHolder) dsOrHolder).getDataSource();
		if(ds==null)
		    return null; //if ds=null, may caused by sharding ctx have no ds, but master have
		if (isInTransaction()) {
			TxInfo tx = getThreadTxInfo();
			Map<Object, Connection> connections = tx.getConnectionCache();
			if (connections.size() > 1)
				throw new TransactionsException(
						"TinyTxConnectionManager can only support one connection in one thread");
			Connection conn = connections.get(ds);
			if (conn == null && !connections.isEmpty())
				throw new TransactionsException("Error: TinyTx do not support get multiple connections in one thread");
			if (conn == null) {
				conn = ds.getConnection(); // NOSONAR
				try {
					conn.setTransactionIsolation(tx.getTxIsolationLevel());
					conn.setAutoCommit(false);
					connections.put(ds, conn);
				} catch (SQLException | RuntimeException | Error failure) {
					try {
						conn.close();
					} catch (SQLException | RuntimeException | Error closeFailure) {
						if (failure != closeFailure) {
							failure.addSuppressed(closeFailure);
						}
					}
					throw failure;
				}
			}
			return conn;
		} else
			return ds.getConnection(); // AutoCommit mode
	}

	@Override
	public void releaseConnection(Connection conn, Object dsOwner) throws SQLException {
		TxInfo tx = getThreadTxInfo();
		if (conn != null && (tx == null || tx.getConnectionCache().values().stream().noneMatch(cached -> cached == conn))) {
			conn.close();
		}
	}

	@Override
	public TxResult commitTransaction() throws Exception {
		TxInfo tx = requireTransaction();
		try (Connection con = transactionConnection(tx)) {
			if (con != null) {
				try {
					if (con.getAutoCommit()) {
						throw new TransactionsException("Cannot commit a connection in auto-commit mode");
					}
					con.commit();
				} catch (SQLException | RuntimeException | Error commitFailure) {
					try {
						con.rollback();
					} catch (SQLException | RuntimeException | Error rollbackFailure) {
						if (commitFailure != rollbackFailure) {
							commitFailure.addSuppressed(rollbackFailure);
						}
					}
					throw commitFailure;
				}
			}
			return TxResult.txSucess();
		} finally {
			endTransaction(tx);
		}
	}

	@Override
	public TxResult rollbackTransaction() {
		TxInfo tx = requireTransaction();
		try (Connection con = transactionConnection(tx)) {
			if (con != null) {
				if (con.getAutoCommit()) {
					throw new TransactionsException("Cannot roll back a connection in auto-commit mode");
				}
				con.rollback();
			}
			return TxResult.txFail();
		} catch (SQLException e) {
			throw new TransactionsException(e);
		} finally {
			endTransaction(tx);
		}
	}

	private TxInfo requireTransaction() {
		TxInfo tx = getThreadTxInfo();
		if (tx == null) {
			throw new TransactionsException("No transaction is active on this thread");
		}
		return tx;
	}

	private Connection transactionConnection(TxInfo tx) {
		Collection<Connection> conns = tx.getConnectionCache().values();
		if (conns.size() > 1) {
			throw new TransactionsException("TinyTx supports one data source per transaction");
		}
		return conns.isEmpty() ? null : conns.iterator().next();
	}

	private void endTransaction(TxInfo tx) {
		setThreadTxInfo(null);
		tx.getConnectionCache().clear();
	}

}
