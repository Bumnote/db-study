package com.laboratory.jdbctemplate.config;

import javax.sql.DataSource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.laboratory.jdbctemplate.repository.ItemRepository;
import com.laboratory.jdbctemplate.repository.jdbctemplate.JdbcTemplateItemRepositoryV1;
import com.laboratory.jdbctemplate.service.ItemService;
import com.laboratory.jdbctemplate.service.ItemServiceV1;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class JdbcTemplateV1Config {

	private final DataSource dataSource;

	@Bean
	public ItemService itemService() {
		return new ItemServiceV1(itemRepository());
	}

	@Bean
	public ItemRepository itemRepository() {
		return new JdbcTemplateItemRepositoryV1(dataSource);
	}

}
