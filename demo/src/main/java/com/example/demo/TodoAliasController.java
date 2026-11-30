package com.example.demo;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class TodoAliasController {
	@GetMapping("/todos")
	public String todoListAlias() {
		return "redirect:/todo";
	}
}
