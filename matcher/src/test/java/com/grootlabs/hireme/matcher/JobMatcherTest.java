package com.grootlabs.hireme.matcher;

import static com.grootlabs.hireme.matcher.Jobs.job;
import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.schemas.JobEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

class JobMatcherTest {

    private static final List<String> ANY = List.of();
    private static final JobEvent JAVA_IN_PUNE =
            job("Java Developer", "Pune, India").build();

    @Test
    void noFiltersFitEveryJob() {
        assertThat(matches(ANY, ANY, ANY, JAVA_IN_PUNE)).isTrue();
        assertThat(matches(ANY, ANY, ANY, job("Java Developer").build())).isTrue();
    }

    @Test
    void oneKeywordIsEnough() {
        assertThat(matches(List.of("kotlin", "java"), ANY, ANY, JAVA_IN_PUNE)).isTrue();
        assertThat(matches(List.of("kotlin", "go"), ANY, ANY, JAVA_IN_PUNE)).isFalse();
    }

    @Test
    void javaDoesNotFitJavaScript() {
        assertThat(matches(
                        List.of("java"), ANY, ANY, job("JavaScript Developer").build()))
                .isFalse();
    }

    @Test
    void oneLocationIsEnough() {
        JobEvent twoPlaces = job("Java Developer", "Mumbai", "Remote - India").build();

        assertThat(matches(ANY, List.of("bangalore", "remote"), ANY, twoPlaces)).isTrue();
        assertThat(matches(ANY, List.of("bangalore"), ANY, twoPlaces)).isFalse();
    }

    @Test
    void aJobWithoutALocationDoesNotFitALocationFilter() {
        assertThat(matches(ANY, List.of("pune"), ANY, job("Java Developer").build()))
                .isFalse();
    }

    @Test
    void theCompanyMustBeOneOfTheChosen() {
        assertThat(matches(ANY, ANY, List.of("cred.club", "groww.in"), JAVA_IN_PUNE))
                .isTrue();
        assertThat(matches(ANY, ANY, List.of("cred.club"), JAVA_IN_PUNE)).isFalse();
    }

    @Test
    void allThreeFiltersMustFit() {
        List<String> java = List.of("java");
        List<String> pune = List.of("pune");
        List<String> groww = List.of("groww.in");

        assertThat(matches(java, pune, groww, JAVA_IN_PUNE)).isTrue();
        assertThat(matches(List.of("go"), pune, groww, JAVA_IN_PUNE)).isFalse();
        assertThat(matches(java, List.of("delhi"), groww, JAVA_IN_PUNE)).isFalse();
        assertThat(matches(java, pune, List.of("cred.club"), JAVA_IN_PUNE)).isFalse();
    }

    private static boolean matches(
            List<String> keywords, List<String> locations, List<String> companies, JobEvent job) {
        return JobMatcher.matches(new Subscription("user-1", keywords, locations, companies, true), job);
    }
}
