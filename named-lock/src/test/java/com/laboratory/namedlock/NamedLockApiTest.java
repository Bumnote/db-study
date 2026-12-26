package com.laboratory.namedlock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class NamedLockApiTest {

	private static final String URL = "/api/locks/coupon";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private DataSource dataSource;

	@AfterEach
	void cleanup() throws Exception {
		mockMvc.perform(delete(URL));
	}

	@Test
	void pendingRequestAcquiresAfterRelease() throws Exception {
		mockMvc.perform(post(URL)).andExpect(status().isOk());
		Long first = ownerId();

		try (var executor = Executors.newSingleThreadExecutor()) {
			var waiting = executor.submit(() -> mockMvc.perform(post(URL).param("timeout", "10")));
			// 대기 요청이 MySQL에 도착한 뒤에만 첫 연결의 락을 해제한다.
			await().atMost(4, TimeUnit.SECONDS).untilAsserted(() ->
				assertThat(jdbc.queryForObject("""
					SELECT COUNT(*) FROM information_schema.PROCESSLIST
					WHERE STATE = 'User lock' AND INFO LIKE '%coupon:7:member:42%'
					""", Integer.class)).isEqualTo(1));

			assertLockedBy(first);
			mockMvc.perform(delete(URL)).andExpect(content().string("RELEASED"));
			waiting.get(4, TimeUnit.SECONDS)
				.andExpect(status().isOk())
				.andExpect(content().string("ACQUIRED"));
			assertThat(ownerId()).isNotNull().isNotEqualTo(first);
		}
	}

	@Test
	void timeoutLeavesOriginalOwnerInPlace() throws Exception {
		mockMvc.perform(post(URL)).andExpect(status().isOk());
		Long first = ownerId();

		mockMvc.perform(post(URL).param("timeout", "1"))
			.andExpect(status().isConflict())
			.andExpect(content().string("TIMEOUT"));
		assertLockedBy(first);
	}

	@Test
	void invalidTimeoutDoesNotAcquire() throws Exception {
		for (String timeout : new String[] {"-1", "61", "abc"}) {
			mockMvc.perform(post(URL).param("timeout", timeout)).andExpect(status().isBadRequest());
		}
		assertFree();
	}

	@Test
	void acquireRejectDuplicateAndRelease() throws Exception {
		assertFree();
		mockMvc.perform(post(URL))
			.andExpect(status().isOk())
			.andExpect(content().string("ACQUIRED"));

		Long owner = ownerId();
		assertThat(owner).isNotNull();
		assertLockedBy(owner);

		mockMvc.perform(post(URL))
			.andExpect(status().isConflict())
			.andExpect(content().string("BUSY"));
		assertThat(ownerId()).isEqualTo(owner);
		assertLockedBy(owner);

		mockMvc.perform(delete(URL))
			.andExpect(status().isOk())
			.andExpect(content().string("RELEASED"));
		assertThat(ownerId()).isNull();
		assertFree();

		mockMvc.perform(delete(URL))
			.andExpect(status().isConflict())
			.andExpect(content().string("NOT_OWNED"));

		mockMvc.perform(post(URL)).andExpect(status().isOk());
		mockMvc.perform(delete(URL)).andExpect(status().isOk());
		assertThat(ownerId()).isNull();
	}

	@Test
	void statusShowsLockHeldByAnotherSession() throws Exception {
		try (var connection = dataSource.getConnection();
			 var statement = connection.createStatement();
			 var result = statement.executeQuery("SELECT CONNECTION_ID(), GET_LOCK('coupon:7:member:42', 0)")) {
			result.next();
			assertThat(result.getInt(2)).isEqualTo(1);
			assertLockedBy(result.getLong(1));
		}
		assertFree();
	}

	private void assertFree() throws Exception {
		mockMvc.perform(get(URL))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("coupon:7:member:42"))
			.andExpect(jsonPath("$.locked").value(false))
			.andExpect(jsonPath("$.ownerConnectionId").value(nullValue()));
	}

	private void assertLockedBy(long connectionId) throws Exception {
		mockMvc.perform(get(URL))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("coupon:7:member:42"))
			.andExpect(jsonPath("$.locked").value(true))
			.andExpect(jsonPath("$.ownerConnectionId").value(connectionId));
	}

	private Long ownerId() {
		return jdbc.queryForObject("SELECT IS_USED_LOCK('coupon:7:member:42')", Long.class);
	}
}
