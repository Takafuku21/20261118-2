package com.example.demo;

import java.time.LocalDate;

public class TodoReminder {
	private Long todoId;
	private Long userId;
	private String username;
	private String email;
	private String title;
	private LocalDate deadline;

	public Long getTodoId() { return todoId; }
	public void setTodoId(Long todoId) { this.todoId = todoId; }
	public Long getUserId() { return userId; }
	public void setUserId(Long userId) { this.userId = userId; }
	public String getUsername() { return username; }
	public void setUsername(String username) { this.username = username; }
	public String getEmail() { return email; }
	public void setEmail(String email) { this.email = email; }
	public String getTitle() { return title; }
	public void setTitle(String title) { this.title = title; }
	public LocalDate getDeadline() { return deadline; }
	public void setDeadline(LocalDate deadline) { this.deadline = deadline; }
}
