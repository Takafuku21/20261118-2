package com.example.demo;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** JSON payload used to create or replace a ToDo through the REST API. */
public record TodoApiRequest(
		@NotBlank @Size(max = 100) String title,
		@Size(max = 50) String author,
		@NotNull Boolean completed,
		Priority priority,
		Long categoryId,
		LocalDate deadline) {
}
