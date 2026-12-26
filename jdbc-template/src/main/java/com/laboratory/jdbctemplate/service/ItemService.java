package com.laboratory.jdbctemplate.service;

import java.util.List;
import java.util.Optional;

import com.laboratory.jdbctemplate.domain.Item;
import com.laboratory.jdbctemplate.repository.ItemSearchCond;
import com.laboratory.jdbctemplate.repository.ItemUpdateDto;

public interface ItemService {

	Item save(Item item);

	void update(Long itemId, ItemUpdateDto updateParam);

	Optional<Item> findById(Long id);

	List<Item> findItems(ItemSearchCond itemSearch);
}
