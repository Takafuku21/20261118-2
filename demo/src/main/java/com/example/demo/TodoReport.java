package com.example.demo;

import java.util.List;

public record TodoReport(long total, long completed, long remaining, List<String> openTitles) {
}
