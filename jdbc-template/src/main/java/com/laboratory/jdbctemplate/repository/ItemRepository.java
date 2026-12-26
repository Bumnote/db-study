package com.laboratory.jdbctemplate.repository;

import java.util.List;
import java.util.Optional;

import com.laboratory.jdbctemplate.domain.Item;

public interface ItemRepository {

	Item save(Item item);

	void update(Long itemId, ItemUpdateDto updateParam);

	Optional<Item> findById(Long id);

	List<Item> findAll(ItemSearchCond cond);

}
