package io.github.dominikschlosser.walletdemos.registration;

import java.util.Arrays;
import java.util.Optional;

public enum LoginMethod {
    WALLET("wallet"),
    IDENTITY_PROVIDER("identity-provider"),
    PASSWORD_AND_TOTP("password-and-totp"),
    SKIP("skip");

    private final String formValue;

    LoginMethod(String formValue) {
        this.formValue = formValue;
    }

    public String formValue() {
        return formValue;
    }

    public static Optional<LoginMethod> ofFormValue(String formValue) {
        return Arrays.stream(values())
                .filter(method -> method.formValue.equals(formValue))
                .findFirst();
    }
}
