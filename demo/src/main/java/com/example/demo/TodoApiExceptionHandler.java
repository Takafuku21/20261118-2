package com.example.demo;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = TodoApiController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TodoApiExceptionHandler {
	private static final Logger logger = LoggerFactory.getLogger(TodoApiExceptionHandler.class);
	private final boolean developmentProfile;

	public TodoApiExceptionHandler(Environment environment) {
		this.developmentProfile = environment.acceptsProfiles(Profiles.of("dev"));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException exception) {
		String message = exception.getBindingResult().getFieldErrors().stream()
				.map(error -> error.getField() + ": " + error.getDefaultMessage())
				.distinct()
				.collect(Collectors.joining(", "));
		return ResponseEntity.badRequest().body(ApiResponse.failure(message));
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiResponse<Void>> handleUnreadableBody(HttpMessageNotReadableException exception) {
		logger.warn("Invalid JSON request body", exception);
		return ResponseEntity.badRequest().body(ApiResponse.failure("JSONの形式または値が不正です"));
	}

	@ExceptionHandler(TodoNotFoundException.class)
	public ResponseEntity<ApiResponse<Void>> handleNotFound(TodoNotFoundException exception) {
		logger.warn("REST API resource not found: {}", exception.getMessage());
		return ResponseEntity.status(HttpStatus.NOT_FOUND)
				.body(ApiResponse.failure(exception.getMessage()));
	}

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ApiResponse<Void>> handleBusinessException(BusinessException exception) {
		logger.warn("REST API business error: {}", exception.getMessage());
		return ResponseEntity.badRequest().body(ApiResponse.failure(exception.getMessage()));
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException exception) {
		logger.warn("REST API access denied", exception);
		return ResponseEntity.status(HttpStatus.FORBIDDEN)
				.body(ApiResponse.failure("このToDoを操作する権限がありません"));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiResponse<Map<String, String>>> handleUnexpectedException(Exception exception) {
		logger.error("Unhandled REST API exception", exception);
		if (!developmentProfile) {
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
					.body(ApiResponse.failure("予期しないエラーが発生しました"));
		}
		StringWriter writer = new StringWriter();
		exception.printStackTrace(new PrintWriter(writer));
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
				.body(new ApiResponse<>(false, "予期しないエラーが発生しました", Map.of("trace", writer.toString())));
	}
}
