package com.api.auth.service.token;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TokenHasherTest {

    @Test
    void deveGerarHashSha256EmHexadecimal() {
        assertThat(TokenHasher.sha256("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void deveGerarTokensAleatoriosDistintosEUrlSafe() {
        var primeiro = TokenHasher.randomToken();
        var segundo = TokenHasher.randomToken();

        assertThat(primeiro).isNotEqualTo(segundo).hasSize(43).matches("[A-Za-z0-9_-]+");
    }
}
