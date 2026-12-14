package com.tracenest.backend.service;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class EnvironmentVariableResolver {

    private static final Pattern VARIABLE_PATTERN =
            Pattern.compile("\\{\\{([a-zA-Z][a-zA-Z0-9_.-]{0,99})\\}\\}");

    public String resolve(
            String input,
            Map<String, String> variables) {

        if (input == null || input.isEmpty()) {
            return input;
        }

        Matcher matcher = VARIABLE_PATTERN.matcher(input);
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            String variableName = matcher.group(1);

            if (variables == null
                    || !variables.containsKey(variableName)
                    || variables.get(variableName) == null) {

                throw new IllegalArgumentException(
                        "Environment variable is missing: "
                                + variableName
                );
            }

            matcher.appendReplacement(
                    result,
                    Matcher.quoteReplacement(variables.get(variableName))
            );
        }

        matcher.appendTail(result);

        return result.toString();
    }

    public Map<String, String> resolveHeaders(
            Map<String, String> headers,
            Map<String, String> variables) {

        if (headers == null || headers.isEmpty()) {
            return Map.of();
        }

        Map<String, String> resolved = new java.util.LinkedHashMap<>();

        headers.forEach((name, value) ->
                resolved.put(name, resolve(value, variables))
        );

        return resolved;
    }
}