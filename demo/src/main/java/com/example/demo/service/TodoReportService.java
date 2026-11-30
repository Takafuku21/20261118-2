package com.example.demo.service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.demo.TodoReport;

@Service
public class TodoReportService {
	private final TodoReportWorker worker;
	private final long timeoutSeconds;

	public TodoReportService(
			TodoReportWorker worker,
			@Value("${app.async.report-timeout-seconds:5}") long timeoutSeconds) {
		this.worker = worker;
		this.timeoutSeconds = timeoutSeconds;
	}

	public TodoReport generate(Long userId)
			throws InterruptedException, ExecutionException, TimeoutException {
		var todosFuture = worker.loadTodos(userId);
		var completedFuture = worker.countCompleted(userId);
		CompletableFuture.allOf(todosFuture, completedFuture).get(timeoutSeconds, TimeUnit.SECONDS);

		var todos = todosFuture.get();
		long completed = completedFuture.get();
		return new TodoReport(todos.size(), completed, todos.size() - completed,
				todos.stream().filter(todo -> !todo.isCompleted()).map(com.example.demo.Todo::getTitle).toList());
	}
}
