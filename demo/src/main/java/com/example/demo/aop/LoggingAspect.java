package com.example.demo.aop;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.stream.IntStream;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Aspect
@Component
public class LoggingAspect {

	private static final Logger logger = LoggerFactory.getLogger(LoggingAspect.class);

	@Before("execution(* com.example.demo.service..*.*(..))")
	public void logBefore(JoinPoint joinPoint) {
		Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
		Object[] arguments = joinPoint.getArgs();
		String formattedArguments = IntStream.range(0, arguments.length)
				.mapToObj(index -> formatArgument(method, index, arguments[index]))
				.collect(java.util.stream.Collectors.joining(", ", "[", "]"));
		logger.info("Starting {} with arguments {}", joinPoint.getSignature().toShortString(), formattedArguments);
	}

	@AfterReturning(pointcut = "execution(* com.example.demo.service..*.*(..))", returning = "result")
	public void logAfterReturning(JoinPoint joinPoint, Object result) {
		logger.info("Completed {} with result {}", joinPoint.getSignature().toShortString(), formatValue(result));
	}

	@AfterThrowing(pointcut = "execution(* com.example.demo.service..*.*(..))", throwing = "exception")
	public void logAfterThrowing(JoinPoint joinPoint, Throwable exception) {
		logger.error("{} failed: {}", joinPoint.getSignature().toShortString(), exception.getMessage(), exception);
	}

	private static String formatArgument(Method method, int index, Object value) {
		String parameterName = method.getParameters()[index].getName().toLowerCase();
		if (parameterName.contains("password") || parameterName.contains("secret")
				|| parameterName.contains("token") || parameterName.contains("credential")) {
			return parameterName + "=[REDACTED]";
		}
		return parameterName + "=" + formatValue(value);
	}

	private static String formatValue(Object value) {
		if (value == null) {
			return "null";
		}
		if (value instanceof String string) {
			return '"' + string + '"';
		}
		if (value instanceof Number || value instanceof Boolean || value instanceof Enum<?>
				|| value instanceof java.time.temporal.TemporalAccessor) {
			return String.valueOf(value);
		}
		if (value instanceof MultipartFile file) {
			return "MultipartFile(size=" + file.getSize() + ")";
		}
		if (value instanceof Collection<?> collection) {
			return value.getClass().getSimpleName() + "(size=" + collection.size() + ")";
		}
		if (value.getClass().isArray()) {
			return value.getClass().getComponentType().getSimpleName() + "[](length=" + Array.getLength(value) + ")";
		}
		return "<" + value.getClass().getSimpleName() + ">";
	}
}
