package com.example.demo;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TodoForm {

	@NotBlank(message = "{validation.todo.author.required}")
	@Size(max = 50, message = "{validation.todo.author.size}")
	private String author;

	@NotBlank(message = "{validation.todo.title.required}")
	@Size(max = 100, message = "{validation.todo.title.size}")
	private String title;

	@Size(max = 500, message = "{validation.todo.detail.size}")
	private String detail;

	private Priority priority = Priority.MEDIUM;
	private Long categoryId;
	private LocalDate deadline;
}
