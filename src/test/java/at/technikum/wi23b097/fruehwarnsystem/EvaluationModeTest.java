package at.technikum.wi23b097.fruehwarnsystem;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Erkennung des Evaluationsmodus beim Start (TA-11). */
class EvaluationModeTest {

    @Test
    void evaluationModeOnlyWithExplicitParameter() {
        assertThat(FruehwarnsystemApplication.evaluationRequested(new String[]{"--app.evaluation.run=true"})).isTrue();
        assertThat(FruehwarnsystemApplication.evaluationRequested(new String[]{"--server.port=8099"})).isFalse();
        assertThat(FruehwarnsystemApplication.evaluationRequested(new String[]{"--app.evaluation.run=false"}))
                .isFalse();
    }
}
