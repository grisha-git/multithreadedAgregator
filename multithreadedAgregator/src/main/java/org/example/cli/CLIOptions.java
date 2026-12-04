package org.example.cli;

import java.util.List;
import java.util.Map;

public class CLIOptions {
    private final List<String> apis;
    private final Map<String, String> queryParams;
    private final String format;
    private final String mode;
    private final boolean read;
    private final String sourceFilter;

    public CLIOptions(List<String> apis, Map<String, String> queryParams,
                      String format, String mode, boolean read, String sourceFilter) {
        this.apis = apis;
        this.queryParams = queryParams;
        this.format = format;
        this.mode = mode;
        this.read = read;
        this.sourceFilter = sourceFilter;
    }

    public List<String> getApis() { return apis; }
    public Map<String, String> getQueryParams() { return queryParams; }
    public String getFormat() { return format; }
    public String getMode() { return mode; }
    public boolean isRead() { return read; }
    public String getSourceFilter() { return sourceFilter; }
}