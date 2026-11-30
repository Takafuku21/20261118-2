package com.example.demo;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.ModelAndView;

/** Handles exceptions raised by MVC pages. The API-specific advice takes precedence for REST requests. */
@ControllerAdvice(annotations = Controller.class)
@Order(Ordered.LOWEST_PRECEDENCE)
public class GlobalExceptionHandler {

	private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);
	private final boolean developmentProfile;

	public GlobalExceptionHandler(org.springframework.core.env.Environment environment) {
		this.developmentProfile = environment.acceptsProfiles(org.springframework.core.env.Profiles.of("dev"));
	}

	@ExceptionHandler(TodoNotFoundException.class)
	public ModelAndView handleNotFound(
			TodoNotFoundException exception, HttpServletRequest request, HttpServletResponse response) {
		logger.warn("ToDo resource not found at {}: {}", request.getRequestURI(), exception.getMessage());
		return errorPage(HttpStatus.NOT_FOUND, "お探しのToDoは見つかりませんでした。", exception, response);
	}

	@ExceptionHandler(BusinessException.class)
	public ModelAndView handleBusinessException(
			BusinessException exception, HttpServletRequest request, HttpServletResponse response) {
		logger.warn("Business error at {}: {}", request.getRequestURI(), exception.getMessage());
		return errorPage(HttpStatus.BAD_REQUEST, exception.getMessage(), exception, response);
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ModelAndView handleAccessDenied(
			AccessDeniedException exception, HttpServletRequest request, HttpServletResponse response) {
		logger.warn("Access denied at {}", request.getRequestURI());
		return errorPage(HttpStatus.FORBIDDEN, "このページを表示する権限がありません。", exception, response);
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ModelAndView handleMethodNotAllowed(
			HttpRequestMethodNotSupportedException exception,
			HttpServletRequest request,
			HttpServletResponse response) {
		logger.warn("Unsupported HTTP method {} at {}", exception.getMethod(), request.getRequestURI());
		return errorPage(HttpStatus.METHOD_NOT_ALLOWED,
				"この操作はサポートされていません。画面のボタンから操作してください。", exception, response);
	}

	@ExceptionHandler(Exception.class)
	public ModelAndView handleUnexpectedException(
			Exception exception, HttpServletRequest request, HttpServletResponse response) {
		logger.error("Unhandled MVC exception at {}", request.getRequestURI(), exception);
		return errorPage(HttpStatus.INTERNAL_SERVER_ERROR,
				"予期しないエラーが発生しました。時間をおいて再度お試しください。", exception, response);
	}

	private ModelAndView errorPage(
			HttpStatus status, String message, Exception exception, HttpServletResponse response) {
		response.setStatus(status.value());
		String viewName = "error/" + status.value();
		ModelAndView modelAndView = new ModelAndView(viewName);
		modelAndView.addObject("status", status.value());
		modelAndView.addObject("message", message);
		if (developmentProfile) {
			modelAndView.addObject("trace", stackTrace(exception));
		}
		return modelAndView;
	}

	private static String stackTrace(Exception exception) {
		java.io.StringWriter writer = new java.io.StringWriter();
		exception.printStackTrace(new java.io.PrintWriter(writer));
		return writer.toString();
	}
}
