package com.example.demo.excel;

import java.util.List;
import com.example.demo.Todo;

public record ExcelRow(int number, List<String> values, Todo todo, List<String> errors) {
	public boolean isValid() { return errors.isEmpty(); }
}
