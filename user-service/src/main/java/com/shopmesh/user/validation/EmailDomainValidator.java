package com.shopmesh.user.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class EmailDomainValidator implements ConstraintValidator<ValidEmailDomain, String> {

    private static final Pattern STRICT_EMAIL = Pattern.compile(
            "^[A-Za-z0-9](?:[A-Za-z0-9._%+-]{0,62}[A-Za-z0-9])?@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*\\.[A-Za-z]{2,10}$"
    );

    private static final Map<String, String> TYPO_DOMAINS = Map.ofEntries(
            Map.entry("gmai.com", "gmail.com"),
            Map.entry("gmial.com", "gmail.com"),
            Map.entry("gamil.com", "gmail.com"),
            Map.entry("gnail.com", "gmail.com"),
            Map.entry("gmail.co", "gmail.com"),
            Map.entry("hotmal.com", "hotmail.com"),
            Map.entry("hotmial.com", "hotmail.com"),
            Map.entry("hotnail.com", "hotmail.com"),
            Map.entry("yaho.com", "yahoo.com"),
            Map.entry("yahooo.com", "yahoo.com"),
            Map.entry("outlok.com", "outlook.com"),
            Map.entry("outllok.com", "outlook.com")
    );

    private static final Set<String> DISPOSABLE_DOMAINS = Set.of(
            "mailinator.com",
            "tempmail.com",
            "10minutemail.com",
            "guerrillamail.com",
            "yopmail.com",
            "throwawaymail.com"
    );

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true; // Handled by @NotBlank
        }
        String trimmed = value.trim();
        if (trimmed.length() > 255 || !STRICT_EMAIL.matcher(trimmed).matches()) {
            return fail(context, "Invalid email address format. Use a valid mail provider (e.g. name@gmail.com, name@hotmail.com, name@outlook.com).");
        }

        String domain = trimmed.substring(trimmed.indexOf('@') + 1).toLowerCase(Locale.ROOT);
        if (TYPO_DOMAINS.containsKey(domain)) {
            return fail(context, "Email domain '" + domain + "' looks misspelled. Did you mean '" + TYPO_DOMAINS.get(domain) + "'?");
        }
        if (DISPOSABLE_DOMAINS.contains(domain)) {
            return fail(context, "Disposable email domain '" + domain + "' is not allowed. Please use Gmail, Hotmail, Outlook, or another valid email provider.");
        }
        return true;
    }

    private boolean fail(ConstraintValidatorContext context, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
        return false;
    }
}
