package com.grootlabs.hireme.notifier.company;

import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.testsupport.MongoTestContainer;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;

/**
 * Shows that we can read what the crawler writes to {@code companies}, with the crawler's own extra fields.
 */
@SpringBootTest
@Import(MongoTestContainer.class)
class CompanyDirectoryTest {

    @Autowired
    private CompanyDirectory directory;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void storeCompaniesAsTheCrawlerDoes() {
        mongo.dropCollection("companies");
        // The crawler's own class, with fields that we do not read.
        mongo.insert(crawlerCompany("groww.in", "Groww"), "companies");
        mongo.insert(crawlerCompany("cred.club", "CRED"), "companies");
    }

    @Test
    void listsTheCompaniesByName() {
        assertThat(directory.all())
                .containsExactly(new KnownCompany("cred.club", "CRED"), new KnownCompany("groww.in", "Groww"));
    }

    @Test
    void findsACompanyByNameOrDomainIgnoringCase() {
        assertThat(directory.find("groww")).contains(new KnownCompany("groww.in", "Groww"));
        assertThat(directory.find("CRED.club")).contains(new KnownCompany("cred.club", "CRED"));
        assertThat(directory.find("acme")).isEmpty();
    }

    private static Document crawlerCompany(String domain, String name) {
        return new Document("_id", domain)
                .append("name", name)
                .append("careersUrl", "https://" + domain + "/careers")
                .append("atsType", "GREENHOUSE")
                .append("tier", 1)
                .append("_class", "com.grootlabs.hireme.crawler.company.Company");
    }
}
