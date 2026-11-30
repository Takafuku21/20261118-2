package com.example.demo.service;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.example.demo.Todo;
import com.example.demo.mapper.TodoMapper;

@Service
public class TodoReportWorker {
	private final TodoMapper todoMapper;

	public TodoReportWorker(TodoMapper todoMapper) {
		this.todoMapper = todoMapper;
	}

	@Async("taskExecutor")
	public CompletableFuture<List<Todo>> loadTodos(Long userId) {
		return CompletableFuture.completedFuture(todoMapper.findAll(userId, "createdAt", "desc"));
	}

	@Async("taskExecutor")
	public CompletableFuture<Long> countCompleted(Long userId) {
		return CompletableFuture.completedFuture(todoMapper.findAll(userId, "createdAt", "desc").stream()
				.filter(Todo::isCompleted)
				.count());
	}
}
