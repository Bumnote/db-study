package com.laboratory.namedlock.controller;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import jakarta.annotation.PreDestroy;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class NamedLockController {

	private static final String LOCK_NAME = "coupon:7:member:42";

	private final DataSource dataSource;
	private Connection owner;

	public NamedLockController(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	@PostMapping("/api/locks/coupon")
	public synchronized ResponseEntity<String> acquire() throws SQLException {
		// 같은 세션에서 재진입하지 않도록 매번 새 연결로 시도한다.
		Connection connection = dataSource.getConnection();
		try (var statement = connection.prepareStatement("SELECT GET_LOCK(?, 0)")) {
			statement.setString(1, LOCK_NAME);
			try (var result = statement.executeQuery()) {
				result.next();
				Integer acquired = result.getObject(1, Integer.class);
				if (acquired == null) {
					throw new SQLException("GET_LOCK returned NULL");
				}
				if (acquired == 0) {
					return ResponseEntity.status(HttpStatus.CONFLICT).body("BUSY");
				}
			}

			// 응답 후에도 락이 유지되도록 획득에 성공한 세션만 보관한다.
			closeOwner();
			owner = connection;
			return ResponseEntity.ok("ACQUIRED");
		} finally {
			if (connection != owner) {
				connection.close();
			}
		}
	}

	@DeleteMapping("/api/locks/coupon")
	public synchronized ResponseEntity<String> release() throws SQLException {
		if (owner == null) {
			return ResponseEntity.status(HttpStatus.CONFLICT).body("NOT_OWNED");
		}

		// GET_LOCK에 성공한 MySQL 연결에서만 해제할 수 있다.
		try (var statement = owner.prepareStatement("SELECT RELEASE_LOCK(?)")) {
			statement.setString(1, LOCK_NAME);
			try (var result = statement.executeQuery()) {
				result.next();
				Integer released = result.getObject(1, Integer.class);
				if (!Integer.valueOf(1).equals(released)) {
					return ResponseEntity.status(HttpStatus.CONFLICT).body("NOT_OWNED");
				}
				return ResponseEntity.ok("RELEASED");
			}
		} finally {
			closeOwner();
		}
	}

	@PreDestroy
	synchronized void closeOwner() throws SQLException {
		if (owner != null) {
			Connection connection = owner;
			owner = null;
			connection.close();
		}
	}
}
