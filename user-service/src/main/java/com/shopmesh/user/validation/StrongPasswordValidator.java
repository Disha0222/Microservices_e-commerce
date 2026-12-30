package com.shopmesh.user.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.ArrayList;
import java.util.List;

public class StrongPasswordValidator implements ConstraintValidator<StrongPassword, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true; // Handled by @NotBlank
        }

        List<String> missing = new ArrayList<>();
        if (value.length() < 8 || value.length() > 72) {
            missing.add("8-72 characters");
        }
        if (value.chars().anyMatch(Character::isWhitespace)) {
            missing.add("no spaces");
        }
        if (value.chars().noneMatch(Character::isUpperCase)) {
            missing.add("1 uppercase letter (A-Z)");
        }
        if (value.chars().noneMatch(Character::isLowerCase)) {
            missing.add("1 lowercase letter (a-z)");
        }
        if (value.chars().noneMatch(Character::isDigit)) {
            missing.add("1 number (0-9)");
        }
        if (value.chars().allMatch(c -> Character.isLetterOrDigit(c) || Character.isWhitespace(c))) {
            missing.add("1 special character (e.g. @, #, $, !)");
        }

        if (missing.isEmpty()) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(
                "Password must contain: " + String.join(", ", missing) + "."
        ).addConstraintViolation();
        return false;
    }
}
