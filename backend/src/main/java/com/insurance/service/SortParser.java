package com.insurance.service;

import com.insurance.exception.BadRequestException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Parses "field,direction" sort parameters against a whitelist of API field names. */
@Component
public class SortParser {

    public Sort parse(String sort, Map<String, String> allowedFields, String defaultSort) {
        String value = (sort == null || sort.isBlank()) ? defaultSort : sort.trim();
        String[] parts = value.split(",");
        String field = parts[0].trim();
        String mappedField = allowedFields.get(field);
        if (mappedField == null) {
            throw new BadRequestException("Invalid sort field '" + field + "'. Allowed fields: "
                    + String.join(", ", allowedFields.keySet()));
        }
        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length > 1) {
            direction = Sort.Direction.fromOptionalString(parts[1].trim())
                    .orElseThrow(() -> new BadRequestException("Invalid sort direction '" + parts[1].trim()
                            + "'. Use asc or desc."));
        }
        return Sort.by(direction, mappedField);
    }
}
