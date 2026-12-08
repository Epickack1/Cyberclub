package ru.mirea.cyberclub.android.util;

import java.util.Locale;

/** Клиентская копия базовых правил PasswordPolicy для мгновенной обратной связи. */
public final class PasswordValidator {
    private PasswordValidator() {
    }

    /** Возвращает null, если пароль проходит проверку, иначе русский текст ошибки. */
    public static String validate(String password, String email) {
        if (password == null || password.length() < 8 || password.length() > 128) {
            return "Пароль должен содержать от 8 до 128 символов";
        }

        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean digit = password.chars().anyMatch(Character::isDigit);
        if (!letter || !digit) {
            return "Пароль должен содержать буквы и цифры";
        }
        if (password.chars().anyMatch(Character::isWhitespace)) {
            return "Пароль не должен содержать пробелов";
        }

        String localPart = email == null ? "" : email.toLowerCase(Locale.ROOT).split("@", 2)[0];
        if (localPart.length() >= 4 && password.toLowerCase(Locale.ROOT).contains(localPart)) {
            return "Пароль не должен содержать имя учётной записи";
        }

        return null;
    }
}
