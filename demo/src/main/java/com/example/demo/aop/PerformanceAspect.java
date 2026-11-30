package com.example.demo.aop;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class PerformanceAspect {

	private static final Logger logger = LoggerFactory.getLogger(PerformanceAspect.class);

	@Around("execution(* com.example.demo.service..*.*(..))")
	public Object measureExecutionTime(ProceedingJoinPoint joinPoint) throws Throwable {
		long startNanos = System.nanoTime();
		try {
			return joinPoint.proceed();
		} finally {
			long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;
			logger.info("Execution time for {}: {} ms",
					joinPoint.getSignature().toShortString(), elapsedMillis);
		}
	}
}
