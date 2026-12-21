package com.grootlabs.hireme.crawler.company;

import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@SpringBootTest
@Import(MongoTestContainer.class)
class CompanyLoaderTest {

    private static final Query ACME = Query.query(Criteria.where("_id").is("acme.example"));

    @Autowired
    private CompanyLoader loader;

    @Autowired
    private MongoTemplate mongo;

    @AfterEach
    void removeTestCompany() {
        mongo.remove(ACME, Company.class);
    }

    @Test
    void loadingTheFileAgainChangesNothing() throws Exception {
        List<Document> afterStartUp = mongo.findAll(Document.class, "companies");
        // CompanyFileTest checks the exact number; here it is enough that the file was loaded.
        assertThat(afterStartUp).isNotEmpty();

        loader.run(null);

        assertThat(mongo.findAll(Document.class, "companies")).containsExactlyInAnyOrderElementsOf(afterStartUp);
    }

    @Test
    void updatesAChangedCompanyAndKeepsOtherFields() {
        loader.load(List.of(acme(AtsType.UNKNOWN, 3)));
        mongo.updateFirst(ACME, Update.update("addedByAnotherFeature", "keep me"), "companies");

        loader.load(List.of(acme(AtsType.LEVER, 1)));

        assertThat(mongo.find(ACME, Company.class)).containsExactly(acme(AtsType.LEVER, 1));
        assertThat(mongo.findOne(ACME, Document.class, "companies")).containsEntry("addedByAnotherFeature", "keep me");
    }

    private static Company acme(AtsType atsType, int tier) {
        return new Company("acme.example", "Acme", "https://acme.example/jobs", atsType, "acme", null, tier, null);
    }
}
