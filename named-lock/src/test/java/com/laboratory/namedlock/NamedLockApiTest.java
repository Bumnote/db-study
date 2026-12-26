package com.laboratory.namedlock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
