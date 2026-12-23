package com.insurance.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Creates human readable, unique-enough reference numbers. Uniqueness is re-checked by callers. */
@Component
public class ReferenceGenerator {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter DATE_PART = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final SecureRandom random = new SecureRandom();

    public String policyNumber(int year) {
        return "POL-" + year + "-" + randomCode(6);
    }

    public String claimNumber(int year) {
        return "CLM-" + year + "-" + randomCode(6);
    }

    public String receiptReference(LocalDate date) {
        return "RCPT-" + DATE_PART.format(date) + "-" + randomCode(6);
    }

    private String randomCode(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
