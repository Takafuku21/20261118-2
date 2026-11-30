package com.example.demo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class UserRegistrationForm {

	@NotBlank(message = "{validation.username.required}")
	@Size(max = 100, message = "{validation.username.size}")
	private String username;

	@NotBlank(message = "{validation.password.required}")
	@Size(min = 8, max = 72, message = "{validation.password.size}")
	private String password;

	@NotBlank(message = "{validation.confirmPassword.required}")
	private String confirmPassword;

	public String getUsername() {
		return username;
	}

	public void setUsername(String username) {
		this.username = username;
	}

	public String getPassword() {
		return password;
	}

	public void setPassword(String password) {
		this.password = password;
	}

	public String getConfirmPassword() {
		return confirmPassword;
	}

	public void setConfirmPassword(String confirmPassword) {
		this.confirmPassword = confirmPassword;
	}
}
