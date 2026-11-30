package com.example.demo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class TodoNotFoundException extends RuntimeException {
	public TodoNotFoundException(Long id) {
		super("ToDoが見つかりません: " + id);
	}

	public TodoNotFoundException(String message) {
		super(message);
	}
}
