package dev.deskpilot;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

import static org.assertj.core.api.Assertions.assertThatCode;

class ApplicationModulesTest {

    @Test
    void moduleBoundariesAreRespected() {
        ApplicationModules modules = ApplicationModules.of(DeskPilotApplication.class);
        assertThatCode(modules::verify).doesNotThrowAnyException();
    }
}
