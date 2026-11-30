package com.example.demo;

/** Published when a void-returning @Async task fails without a caller to receive the exception. */
public record AsyncTaskFailureEvent(String method, String message) {
}
