package com.grootlabs.hireme.crawler.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

class CompanyFileTest {

    private static final String ACME = """
            companies:
              - name: Acme
                domain: acme.example
                careersUrl: https://acme.example/jobs
                atsType: zoho-recruit
                boardSlug: acme
                tier: 1
            """;

    @Test
    void checkedInListHasEveryCompanyWithABoardForEachKnownSystem() throws IOException {
        List<Company> companies = new CompanyFile().read(new ClassPathResource("companies.yaml"));

        // The exact number, so that a bad merge cannot drop companies unnoticed. Update it with the file.
        assertThat(companies).hasSize(233);
        assertThat(companies)
                .filteredOn(company -> company.atsType() != AtsType.UNKNOWN)
                .allSatisfy(company -> assertThat(company.boardSlug() != null || company.boardUrl() != null)
                        .as("%s needs a boardSlug or boardUrl", company.name())
                        .isTrue());
        assertThat(companies)
                .filteredOn(company -> company.atsType() == AtsType.UNKNOWN)
                .allSatisfy(company -> assertThat(company.notes())
                        .as("%s needs a note saying why it is unknown", company.name())
                        .isNotBlank());
    }

    @Test
    void readsACompany() throws IOException {
        assertThat(read(ACME))
                .containsExactly(new Company(
                        "acme.example",
                        "Acme",
                        "https://acme.example/jobs",
                        AtsType.ZOHO_RECRUIT,
                        "acme",
                        null,
                        1,
                        null));
    }

    @Test
    void rejectsARepeatedDomain() {
        String twice = ACME + ACME.substring(ACME.indexOf('\n') + 1);

        assertThatThrownBy(() -> read(twice)).hasMessageContaining("acme.example is listed twice");
    }

    @Test
    void rejectsAMisspelledField() {
        assertThatThrownBy(() -> read(ACME.replace("boardSlug", "bordSlug"))).hasStackTraceContaining("bordslug");
    }

    @Test
    void rejectsATierOutsideOneToThree() {
        assertThatThrownBy(() -> read(ACME.replace("tier: 1", "tier: 4")))
                .hasStackTraceContaining("tier must be 1, 2 or 3");
    }

    private static List<Company> read(String yaml) throws IOException {
        return new CompanyFile().read(new ByteArrayResource(yaml.getBytes(StandardCharsets.UTF_8)));
    }
}
