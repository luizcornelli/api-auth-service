package com.api.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import liquibase.util.LiquibaseUtil;
import org.junit.jupiter.api.Test;

/** Protege a decisão de usar apenas dependências com licença open source (OSI). */
class DependenciasOpenSourceTest {

    @Test
    void deveUsarLiquibase4ComLicencaApache() {
        // a partir da 5.0 o Liquibase usa a FSL-1.1-ALv2, que não é open source no sentido OSI
        assertThat(LiquibaseUtil.getBuildVersion()).startsWith("4.");
    }
}
