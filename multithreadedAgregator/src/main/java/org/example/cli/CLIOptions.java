package org.example.cli;

import java.util.List;
import java.util.Map;

public record CLIOptions(
        List<String> apis,
        Map<String, String> queryParams,
        String format,
        String mode,
        boolean read,
        String sourceFilter
) {}