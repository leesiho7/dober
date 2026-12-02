package com.example.demo.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequiredEnvironmentCheckTest {

    @Test
    void listsEveryMissingVariableByName() {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("spring.datasource.url", "${DB_URL}")   // unresolved placeholder counts as missing
            .withProperty("spring.datasource.username", "dober")
            .withProperty("spring.datasource.password", " ");

        assertThatThrownBy(() -> RequiredEnvironmentCheck.check(environment))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("DB_URL")
            .hasMessageContaining("DB_PASSWORD")
            .hasMessageContaining("AES_SECRET_KEY")
            .hasMessageNotContaining("DB_USERNAME");
    }

    @Test
    void passesWhenAllRequiredValuesAreSet() {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/dober")
            .withProperty("spring.datasource.username", "dober")
            .withProperty("spring.datasource.password", "pw")
            .withProperty("app.crypto.secret-key", "x".repeat(32));

        assertThatCode(() -> RequiredEnvironmentCheck.check(environment)).doesNotThrowAnyException();
    }
}
