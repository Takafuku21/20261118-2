package com.example.demo;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

import com.example.demo.service.TodoReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/todo/report")
public class TodoReportController {
	private static final Logger logger = LoggerFactory.getLogger(TodoReportController.class);
	private final TodoReportService reportService;

	public TodoReportController(TodoReportService reportService) {
		this.reportService = reportService;
	}

	@GetMapping
	public ResponseEntity<?> getReport(@AuthenticationPrincipal AuthenticatedUser user) {
		try {
			return ResponseEntity.ok(reportService.generate(user.getId()));
		} catch (TimeoutException exception) {
			return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
					.body(ApiResponse.failure("ToDo report generation timed out"));
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
					.body(ApiResponse.failure("ToDo report generation was interrupted"));
		} catch (ExecutionException exception) {
			logger.error("Failed to generate ToDo report for user {}", user.getId(), exception.getCause());
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
					.body(ApiResponse.failure("ToDo report generation failed"));
		}
	}
}
