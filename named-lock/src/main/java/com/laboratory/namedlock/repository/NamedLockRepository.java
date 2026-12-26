package com.laboratory.namedlock.repository;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.support.JdbcUtils;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class NamedLockRepository {

	private final DataSource dataSource;

	public Long findOwnerConnectionId(String name) {
		try (Connection conn = dataSource.getConnection()) {
			return query(conn, "SELECT IS_USED_LOCK(?)", Long.class, name);
		} catch (SQLException e) {
			throw new DataAccessResourceFailureException("Named Lock 소유 연결 조회 실패", e);
		}
	}

	public Optional<LockSession> tryAcquire(String name, int timeoutSeconds) {
		// 같은 세션의 재진입을 피하려고 매번 새 연결로 시도한다.
		Connection conn = null;
		try {
			conn = dataSource.getConnection();
			Integer result = query(conn, "SELECT GET_LOCK(?, ?)", Integer.class, name, timeoutSeconds);
			if (result == null) {
				throw new SQLException("GET_LOCK returned NULL");
			}
			if (result == 1) {
				return Optional.of(new LockSession(name, conn));
			}
			JdbcUtils.closeConnection(conn);
			return Optional.empty();
		} catch (SQLException e) {
			JdbcUtils.closeConnection(conn);
			throw new DataAccessResourceFailureException("Named Lock 획득 실패", e);
		}
	}

	public boolean release(LockSession session) {
		try {
			Integer result = query(session.conn, "SELECT RELEASE_LOCK(?)", Integer.class, session.name);
			return Integer.valueOf(1).equals(result);
		} catch (SQLException e) {
			throw new DataAccessResourceFailureException("Named Lock 해제 실패", e);
		}
	}

	private <T> T query(Connection conn, String sql, Class<T> type, Object... params) throws SQLException {
		try (var statement = conn.prepareStatement(sql)) {
			for (int i = 0; i < params.length; i++) {
				statement.setObject(i + 1, params[i]);
			}
			try (var result = statement.executeQuery()) {
				result.next();
				return result.getObject(1, type);
			}
		}
	}

	// 획득한 이름과 연결을 묶어 다른 연결로 해제할 수 없게 한다.
	public static final class LockSession implements AutoCloseable {

		private final String name;
		private final Connection conn;

		private LockSession(String name, Connection conn) {
			this.name = name;
			this.conn = conn;
		}

		@Override
		public void close() {
			JdbcUtils.closeConnection(conn);
		}
	}
}
