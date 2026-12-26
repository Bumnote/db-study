package com.laboratory.namedlock.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.laboratory.namedlock.service.NamedLockService;
import com.laboratory.namedlock.service.NamedLockService.LockStatus;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/locks/coupon")
@RequiredArgsConstructor
public class NamedLockController {

	private final NamedLockService service;

	@GetMapping
	public LockStatus status() {
		return service.status();
	}

	@PostMapping
	public ResponseEntity<String> acquire() {
		if (service.acquire()) {
			return ResponseEntity.ok("ACQUIRED");
		}
		return ResponseEntity.status(HttpStatus.CONFLICT).body("BUSY");
	}

	@DeleteMapping
	public ResponseEntity<String> release() {
		if (service.release()) {
			return ResponseEntity.ok("RELEASED");
		}
		return ResponseEntity.status(HttpStatus.CONFLICT).body("NOT_OWNED");
	}
}
