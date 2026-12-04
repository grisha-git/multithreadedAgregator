package org.example.cli;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class CommandLineParser {
    public static CLIOptions parse(String[] args) {
        List<String> apis = new ArrayList<>();
        Map<String, String> queryParams = new LinkedHashMap<>();
        String format = "json";
        String mode = "create";
        boolean read = false;
        String sourceFilter = null;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--apis" -> {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for --apis");
                    }
                    for (String api : args[++i].split(",")) {
                        if (!api.isBlank()) {
                            apis.add(api.trim());
                        }
                    }
                }
                case "--params" -> {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for --params");
                    }
                    for (String pair : args[++i].split("&")) {
                        if (pair.isBlank()) continue;
                        String[] kv = pair.split("=", 2);
                        if (kv.length != 2 || kv[0].isBlank()) {
                            throw new IllegalArgumentException("Invalid query parameter: " + pair + " (expected key=value)");
                        }
                        queryParams.put(kv[0].trim(), kv[1].trim());
                    }
                }
                case "--format" -> {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for --format");
                    }
                    format = args[++i].trim().toLowerCase();
                    if (!format.equals("json") && !format.equals("csv")) {
                        throw new IllegalArgumentException("Invalid format: " + format + " (expected json or csv)");
                    }
                }
                case "--mode" -> {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for --mode");
                    }
                    mode = args[++i].trim().toLowerCase();
                    if (!mode.equals("create") && !mode.equals("append")) {
                        throw new IllegalArgumentException("Invalid mode: " + mode + " (expected create or append)");
                    }
                }
                case "--read" -> read = true;
                case "--source" -> {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for --source");
                    }
                    sourceFilter = args[++i].trim();
                }
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }

        if (apis.isEmpty() && !read) {
            throw new IllegalArgumentException("Specify --apis <list> to fetch data or --read to view saved data");
        }

        return new CLIOptions(apis, queryParams, format, mode, read, sourceFilter);
    }
}