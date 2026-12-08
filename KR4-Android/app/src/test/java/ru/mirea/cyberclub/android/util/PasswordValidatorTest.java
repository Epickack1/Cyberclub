package ru.mirea.cyberclub.android.util;

import org.junit.Test;
import static org.junit.Assert.*;

public class PasswordValidatorTest {
    @Test public void acceptsBackendRules() {
        assertNull(PasswordValidator.validate("Sample2026","viewer@example.test"));
    }

    @Test public void rejectsAccountNameOrWhitespace() {
        assertNotNull(PasswordValidator.validate("viewer2026","viewer@example.test"));
        assertNotNull(PasswordValidator.validate("Sample 2026","viewer@example.test"));
    }
}
