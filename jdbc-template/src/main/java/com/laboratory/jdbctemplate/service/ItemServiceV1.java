package com.laboratory.jdbctemplate.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.laboratory.jdbctemplate.domain.Item;
import com.laboratory.jdbctemplate.repository.ItemRepository;
import com.laboratory.jdbctemplate.repository.ItemSearchCond;
import com.laboratory.jdbctemplate.repository.ItemUpdateDto;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ItemServiceV1 implements ItemService {

	private final ItemRepository itemRepository;

	@Override
	public Item save(Item item) {
		return itemRepository.save(item);
	}

	@Override
	public void update(Long itemId, ItemUpdateDto updateParam) {
		itemRepository.update(itemId, updateParam);
	}

	@Override
	public Optional<Item> findById(Long id) {
		return itemRepository.findById(id);
	}

	@Override
	public List<Item> findItems(ItemSearchCond cond) {
		return itemRepository.findAll(cond);
	}
}
